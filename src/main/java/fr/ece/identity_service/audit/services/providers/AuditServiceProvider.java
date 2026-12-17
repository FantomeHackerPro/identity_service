package fr.ece.identity_service.audit.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.entities.AuditEntry;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.audit.services.AuditDataSanitizer;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.properties.AspenAuditProperties;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.AuditResult;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implémentation du service d'audit métier garantissant l'expurgation des secrets et l'atomicité
 * succès/échec (`REQUIRED` vs `REQUIRES_NEW`).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceProvider implements AuditService {

  private final AuditEntryRepository auditEntryRepository;
  private final AuditDataSanitizer sanitizer;
  private final AspenAuditProperties auditProperties;
  private final Clock clock;
  private final MeterRegistry meterRegistry;
  private final JdbcTemplate jdbcTemplate;

  private static final long AUDIT_PURGE_LOCK_KEY = 700_006L;
  private static final int AUDIT_PURGE_BATCH = 500;

  @Override
  @Transactional(propagation = Propagation.REQUIRED)
  public void recordSuccess(AuditRecordCommand command) {
    saveEntry(command, AuditResult.SUCCESS);
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailure(AuditRecordCommand command) {
    saveEntry(command, AuditResult.FAILURE);
  }

  private void saveEntry(AuditRecordCommand command, AuditResult result) {
    if (!auditProperties.enabled() || command == null) {
      return;
    }

    String actorId =
        command.actorId() != null && !command.actorId().isBlank()
            ? sanitizer.sanitizeText(command.actorId().strip(), 150)
            : "SYSTEM";
    AuditActorType actorType =
        command.actorType() != null ? command.actorType() : AuditActorType.SYSTEM;

    AuditEntry entry =
        AuditEntry.builder()
            .actorId(actorId)
            .actorType(actorType)
            .action(sanitizer.sanitizeText(command.action(), 100))
            .targetType(sanitizer.sanitizeText(command.targetType(), 80))
            .targetId(sanitizer.sanitizeText(command.targetId(), 150))
            .result(result)
            .reason(sanitizer.sanitizeText(command.reason(), 500))
            .beforeData(sanitizer.sanitizeSnapshot(command.beforeData()))
            .afterData(sanitizer.sanitizeSnapshot(command.afterData()))
            .correlationId(sanitizer.sanitizeText(command.correlationId(), 100))
            .createdAt(Instant.now(clock))
            .build();

    auditEntryRepository.saveAndFlush(entry);
    log.debug(
        "Recorded audit action={} targetType={} targetId={} result={}",
        entry.getAction(),
        entry.getTargetType(),
        entry.getTargetId(),
        result);
  }

  /**
   * Purge planifiée des entrées d'audit ({@code ASP-ID-INC-09-015}, {@code WP-ID-069}) : {@code
   * audit_entry.created_at} plus vieux que {@code aspen.audit.retention} (défaut {@code P1095D}),
   * par lot borné sous verrou consultatif — une seule instance purge à la fois.
   */
  @Scheduled(cron = "${aspen.audit.purge-cron:0 45 3 * * *}")
  @Transactional
  public void purgeExpiredEntries() {
    if (!auditProperties.enabled()) {
      return;
    }
    Instant cutoff = Instant.now(clock).minus(auditProperties.retention());
    Boolean acquired = auditEntryRepository.tryAdvisoryXactLock(AUDIT_PURGE_LOCK_KEY);
    if (!Boolean.TRUE.equals(acquired)) {
      return;
    }
    // V21 append-only : DELETE autorisé uniquement sous ce GUC transactionnel.
    jdbcTemplate.execute("SET LOCAL aspen.audit_purge = 'on'");
    int deleted = auditEntryRepository.deleteEntriesOlderThan(cutoff, AUDIT_PURGE_BATCH);
    if (deleted > 0) {
      meterRegistry.counter("aspen.audit.purged", "table", "audit_entry").increment(deleted);
      log.info("Purged {} audit entries older than {}", deleted, cutoff);
      recordPurgeAudit(deleted, cutoff);
    }
  }

  /**
   * Trace la purge elle-même dans {@code audit_entry} ({@code ASP-ID-INC-19-040/042}, {@code
   * WP-ID-068}) : la conservation des audits est une opération sensible et doit rester auditable.
   * L'entrée est postérieure au cutoff — elle survit à la purge courante.
   */
  private void recordPurgeAudit(int deleted, Instant cutoff) {
    auditEntryRepository.saveAndFlush(
        AuditEntry.builder()
            .actorId("SYSTEM")
            .actorType(AuditActorType.SYSTEM)
            .action("AUDIT_RETENTION_PURGE")
            .targetType("AUDIT_ENTRY")
            .targetId("audit_entry")
            .result(AuditResult.SUCCESS)
            .reason("Retention purge " + auditProperties.retention())
            .afterData(Map.of("deletedCount", deleted, "cutoff", cutoff.toString()))
            .createdAt(Instant.now(clock))
            .build());
  }
}

package fr.ece.security_service.audit.services.providers;

import fr.ece.security_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.security_service.audit.entities.AuditEntry;
import fr.ece.security_service.audit.repository.AuditEntryRepository;
import fr.ece.security_service.audit.services.AuditDataSanitizer;
import fr.ece.security_service.audit.services.AuditService;
import fr.ece.security_service.configs.properties.AspenAuditProperties;
import fr.ece.security_service.enums.AuditActorType;
import fr.ece.security_service.enums.AuditResult;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
}

package fr.ece.identity_service.audit.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.entities.AuditEntry;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.AuditResult;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class AuditServiceIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private AuditService auditService;
  @Autowired private AuditServiceProvider auditServiceProvider;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;
  @Autowired private TransactionTemplate transactionTemplate;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private Flyway flyway;

  @BeforeEach
  void cleanAudit() {
    auditTestCleaner.deleteAll();
  }

  @Test
  void flywayV5AndRequiresNewFailureAuditShouldSurviveCallerRollback() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3", "4", "5");

    String targetId = UUID.randomUUID().toString();

    assertThatThrownBy(
            () ->
                transactionTemplate.executeWithoutResult(
                    status -> {
                      auditService.recordSuccess(
                          new AuditRecordCommand(
                              "admin-1",
                              AuditActorType.USER,
                              "IDENTITY_CREATE",
                              "USER_IDENTITY",
                              targetId,
                              "Should roll back",
                              null,
                              Map.of("status", "ACTIVE", "password", "never-persisted"),
                              "corr-rollback"));

                      auditService.recordFailure(
                          new AuditRecordCommand(
                              "admin-1",
                              AuditActorType.USER,
                              "IDENTITY_CREATE",
                              "USER_IDENTITY",
                              targetId,
                              "Failure must survive rollback",
                              null,
                              Map.of("errorCode", "DEPENDENCY_UNAVAILABLE", "token", "secret"),
                              "corr-rollback"));

                      throw new IllegalStateException("Simulated rollback");
                    }))
        .isInstanceOf(IllegalStateException.class);

    List<AuditEntry> entries =
        auditEntryRepository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
            "USER_IDENTITY", targetId);

    assertThat(entries).hasSize(1);
    AuditEntry surviving = entries.getFirst();
    assertThat(surviving.getResult()).isEqualTo(AuditResult.FAILURE);
    assertThat(surviving.getReason()).isEqualTo("Failure must survive rollback");
    assertThat(surviving.getAfterData()).containsEntry("errorCode", "DEPENDENCY_UNAVAILABLE");
    assertThat(surviving.getAfterData()).doesNotContainKey("token");
  }

  @Test
  void shouldPurgeAuditEntriesOlderThanConfiguredRetention() {
    // ASP-ID-INC-09-015 / WP-ID-069 : purge réelle des audit_entry > aspen.audit.retention
    // (P1095D).
    Instant now = Instant.now();
    auditEntryRepository.saveAndFlush(
        AuditEntry.builder()
            .actorId("system")
            .actorType(AuditActorType.SYSTEM)
            .action("OLD_ACTION")
            .targetType("USER_IDENTITY")
            .targetId("old-1")
            .result(AuditResult.SUCCESS)
            .createdAt(now.minus(java.time.Duration.ofDays(1200)))
            .build());
    auditEntryRepository.saveAndFlush(
        AuditEntry.builder()
            .actorId("system")
            .actorType(AuditActorType.SYSTEM)
            .action("RECENT_ACTION")
            .targetType("USER_IDENTITY")
            .targetId("recent-1")
            .result(AuditResult.SUCCESS)
            .createdAt(now)
            .build());

    auditServiceProvider.purgeExpiredEntries();

    List<AuditEntry> remaining = auditEntryRepository.findAll();
    assertThat(remaining)
        .extracting(AuditEntry::getAction)
        .containsExactlyInAnyOrder("RECENT_ACTION", "AUDIT_RETENTION_PURGE");
  }

  @Test
  void auditEntryShouldRejectUpdateAndUnflaggedDelete() {
    // ASP-ID-INC-19-033 / V21 : append-only au niveau base — UPDATE toujours interdit,
    // DELETE uniquement sous le GUC de purge de rétention.
    AuditEntry entry =
        auditEntryRepository.saveAndFlush(
            AuditEntry.builder()
                .actorId("system")
                .actorType(AuditActorType.SYSTEM)
                .action("IMMUTABLE_PROBE")
                .targetType("USER_IDENTITY")
                .targetId("probe-1")
                .result(AuditResult.SUCCESS)
                .createdAt(Instant.now())
                .build());

    assertThatThrownBy(
            () ->
                transactionTemplate.executeWithoutResult(
                    status ->
                        jdbcTemplate.update(
                            "UPDATE audit_entry SET reason = 'tampered' WHERE id = ?",
                            entry.getId())))
        .hasMessageContaining("append-only");

    assertThatThrownBy(
            () ->
                transactionTemplate.executeWithoutResult(
                    status ->
                        jdbcTemplate.update("DELETE FROM audit_entry WHERE id = ?", entry.getId())))
        .hasMessageContaining("delete forbidden");

    AuditEntry persisted = auditEntryRepository.findById(entry.getId()).orElseThrow();
    assertThat(persisted.getReason()).isNull();
  }

  @Test
  void purgeShouldLeaveAnAuditTrailEntry() {
    // ASP-ID-INC-19-040/042 / WP-ID-068 : la purge de rétention est elle-même auditée.
    Instant now = Instant.now();
    auditEntryRepository.saveAndFlush(
        AuditEntry.builder()
            .actorId("system")
            .actorType(AuditActorType.SYSTEM)
            .action("OLD_ACTION")
            .targetType("USER_IDENTITY")
            .targetId("old-2")
            .result(AuditResult.SUCCESS)
            .createdAt(now.minus(java.time.Duration.ofDays(1200)))
            .build());

    auditServiceProvider.purgeExpiredEntries();

    List<AuditEntry> markers =
        auditEntryRepository.findAll().stream()
            .filter(e -> "AUDIT_RETENTION_PURGE".equals(e.getAction()))
            .toList();
    assertThat(markers).hasSize(1);
    assertThat(markers.getFirst().getAfterData()).containsEntry("deletedCount", 1);
  }
}

package fr.ece.security_service.audit.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.security_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.security_service.audit.entities.AuditEntry;
import fr.ece.security_service.audit.repository.AuditEntryRepository;
import fr.ece.security_service.audit.services.AuditService;
import fr.ece.security_service.enums.AuditActorType;
import fr.ece.security_service.enums.AuditResult;
import fr.ece.security_service.support.AbstractPostgresIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class AuditServiceIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private AuditService auditService;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private TransactionTemplate transactionTemplate;
  @Autowired private Flyway flyway;

  @BeforeEach
  void cleanAudit() {
    auditEntryRepository.deleteAll();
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
}

package fr.ece.identity_service.account.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class AccountOperationRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private Flyway flyway;

  @BeforeEach
  void cleanTables() {
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
  }

  @Test
  void flywayV3ShouldApplyAccountTables() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3");
  }

  @Test
  void shouldEnforceUniqueOperationTypeAndIdempotencyKey() {
    Instant now = Instant.parse("2026-12-05T12:00:00Z");
    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .email("op-user@example.com")
                .username("op-user")
                .emailVerified(false)
                .firstName("Op")
                .lastName("User")
                .status(AccountStatus.PENDING_VERIFICATION)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    accountOperationRepository.saveAndFlush(
        AccountOperation.builder()
            .userId(identity.getId())
            .operationType(OperationType.CREATE_IDENTITY)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PENDING)
            .attemptCount(0)
            .idempotencyKey("idem-key-1")
            .createdAt(now)
            .updatedAt(now)
            .build());

    AccountOperation sameTypeSameKey =
        AccountOperation.builder()
            .userId(identity.getId())
            .operationType(OperationType.CREATE_IDENTITY)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PENDING)
            .attemptCount(0)
            .idempotencyKey("idem-key-1")
            .createdAt(now)
            .updatedAt(now)
            .build();

    assertThatThrownBy(() -> accountOperationRepository.saveAndFlush(sameTypeSameKey))
        .isInstanceOf(DataIntegrityViolationException.class);

    AccountOperation differentTypeSameKey =
        AccountOperation.builder()
            .userId(identity.getId())
            .operationType(OperationType.VERIFY_EMAIL_SYNC)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.COMPLETED)
            .attemptCount(1)
            .idempotencyKey("idem-key-1")
            .createdAt(now)
            .updatedAt(now)
            .completedAt(now)
            .build();

    assertThat(accountOperationRepository.saveAndFlush(differentTypeSameKey).getId()).isNotNull();
  }

  @Test
  void shouldClaimOnlyDueFailedOperationsForUpdateSkipLocked() {
    Instant now = Instant.parse("2026-12-16T12:00:00Z");
    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .email("claim-user@example.com")
                .username("claim-user")
                .emailVerified(false)
                .firstName("Claim")
                .lastName("User")
                .status(AccountStatus.PENDING_VERIFICATION)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    AccountOperation due =
        accountOperationRepository.saveAndFlush(
            op(identity.getId(), "idem-due", OperationStatus.FAILED, now.minusSeconds(30)));
    accountOperationRepository.saveAndFlush(
        op(identity.getId(), "idem-future", OperationStatus.FAILED, now.plusSeconds(300)));
    accountOperationRepository.saveAndFlush(
        op(identity.getId(), "idem-done", OperationStatus.COMPLETED, null));
    accountOperationRepository.saveAndFlush(
        op(identity.getId(), "idem-pending", OperationStatus.PENDING, null));
    accountOperationRepository.saveAndFlush(
        op(identity.getId(), "idem-final", OperationStatus.FAILED, null));

    List<AccountOperation> claimed =
        accountOperationRepository.findDueFailedOperationsForUpdateSkipLocked(now, 10);

    assertThat(claimed).extracting(AccountOperation::getId).containsExactly(due.getId());
  }

  private AccountOperation op(
      UUID userId, String key, OperationStatus status, Instant nextRetryAt) {
    Instant now = Instant.parse("2026-12-16T12:00:00Z");
    return AccountOperation.builder()
        .userId(userId)
        .operationType(OperationType.VERIFY_EMAIL_SYNC)
        .targetSystem(TargetSystem.KEYCLOAK)
        .status(status)
        .attemptCount(1)
        .idempotencyKey(key)
        .nextRetryAt(nextRetryAt)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }

  @Test
  void shouldEnforceCheckConstraintsOnAccountOperationAndLifecycleHistory() {
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    """
                    INSERT INTO account_operation
                      (id, operation_type, target_system, status, attempt_count, idempotency_key, created_at, updated_at)
                    VALUES (?, 'CREATE_IDENTITY', 'KEYCLOAK', 'PENDING', -1, 'neg-attempt', NOW(), NOW())
                    """,
                    UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    """
                    INSERT INTO account_lifecycle_history
                      (id, user_id, previous_status, new_status, changed_by, changed_at)
                    VALUES (?, ?, NULL, 'BOGUS_STATUS', 'admin', NOW())
                    """,
                    UUID.randomUUID(),
                    UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}

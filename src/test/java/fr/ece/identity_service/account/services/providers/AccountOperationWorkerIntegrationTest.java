package fr.ece.identity_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.AccountOperationService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Tests d'intégration PostgreSQL (Testcontainers) de la concurrence et des pannes du support Outbox
 * {@code account_operation} ({@code ASP-ID-INC-09-006/007/008}, {@code WP-ID-029/033}).
 */
@SpringBootTest
class AccountOperationWorkerIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private AccountOperationService accountOperationService;
  @Autowired private AccountOperationServiceProvider accountOperationServiceProvider;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;

  @BeforeEach
  void cleanTables() {
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
  }

  @Test
  void concurrentClaimsNeverDoubleProcessTheSameOperation() throws Exception {
    // ASP-ID-INC-09-007 : deux « workers » (threads) réclament le même lot FAILED échu —
    // FOR UPDATE SKIP LOCKED garantit des ensembles disjoints, union exhaustive.
    Instant now = Instant.now();
    UserIdentity identity = identity("conc-user@example.com", "conc-user", now);
    List<UUID> seeded = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      seeded.add(
          accountOperationRepository
              .saveAndFlush(dueOp(identity.getId(), "idem-conc-" + i, now.minusSeconds(30)))
              .getId());
    }

    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch gate = new CountDownLatch(1);
    try {
      Future<List<AccountOperation>> first = pool.submit(() -> claimAfterGate(gate, now, 4));
      Future<List<AccountOperation>> second = pool.submit(() -> claimAfterGate(gate, now, 4));
      gate.countDown();

      List<UUID> claimedFirst = ids(first.get(30, TimeUnit.SECONDS));
      List<UUID> claimedSecond = ids(second.get(30, TimeUnit.SECONDS));

      assertThat(claimedFirst).doesNotContainAnyElementsOf(claimedSecond);
      assertThat(
              new ArrayList<>(claimedFirst) {
                {
                  addAll(claimedSecond);
                }
              })
          .containsExactlyInAnyOrderElementsOf(seeded);
      for (UUID id : seeded) {
        assertThat(accountOperationRepository.findById(id).orElseThrow().getStatus())
            .isEqualTo(OperationStatus.PROCESSING);
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void staleProcessingOperationIsRecoveredThenReclaimed() {
    // ASP-ID-INC-09-008 : opération abandonnée en PROCESSING au-delà de la lease → FAILED
    // rejouable → reclaimable par le prochain passage du worker.
    Instant now = Instant.now();
    UserIdentity identity = identity("stale-user@example.com", "stale-user", now);
    AccountOperation abandoned =
        accountOperationRepository.saveAndFlush(
            AccountOperation.builder()
                .userId(identity.getId())
                .operationType(OperationType.REVOKE_SESSIONS)
                .targetSystem(TargetSystem.KEYCLOAK)
                .status(OperationStatus.PROCESSING)
                .attemptCount(1)
                .idempotencyKey("idem-stale-it")
                .createdAt(now.minusSeconds(3600))
                .updatedAt(now.minusSeconds(3600))
                .build());

    int recovered = accountOperationServiceProvider.recoverStaleProcessingOperations(now);

    assertThat(recovered).isEqualTo(1);
    AccountOperation afterRecovery =
        accountOperationRepository.findById(abandoned.getId()).orElseThrow();
    assertThat(afterRecovery.getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(afterRecovery.getLastErrorCode()).isEqualTo("LEASE_EXPIRED");
    Instant dueAt = afterRecovery.getNextRetryAt();
    assertThat(dueAt).isNotNull();

    List<AccountOperation> reclaimed = accountOperationService.claimDueOperations(dueAt, 10);

    assertThat(reclaimed).extracting(AccountOperation::getId).contains(abandoned.getId());
    assertThat(reclaimed.getFirst().getAttemptCount()).isEqualTo(2);
  }

  private List<AccountOperation> claimAfterGate(CountDownLatch gate, Instant now, int limit)
      throws InterruptedException {
    gate.await();
    return accountOperationService.claimDueOperations(now, limit);
  }

  private static List<UUID> ids(List<AccountOperation> ops) {
    return ops.stream().map(AccountOperation::getId).toList();
  }

  private AccountOperation dueOp(UUID userId, String key, Instant nextRetryAt) {
    Instant now = Instant.parse("2026-12-16T12:00:00Z");
    return AccountOperation.builder()
        .userId(userId)
        .operationType(OperationType.VERIFY_EMAIL_SYNC)
        .targetSystem(TargetSystem.KEYCLOAK)
        .status(OperationStatus.FAILED)
        .attemptCount(1)
        .idempotencyKey(key)
        .nextRetryAt(nextRetryAt)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }

  private UserIdentity identity(String email, String username, Instant now) {
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .email(email)
            .username(username)
            .emailVerified(false)
            .firstName("Conc")
            .lastName("User")
            .status(AccountStatus.PENDING_VERIFICATION)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
  }
}

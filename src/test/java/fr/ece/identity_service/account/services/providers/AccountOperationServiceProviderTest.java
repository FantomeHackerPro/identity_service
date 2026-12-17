package fr.ece.identity_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.mapper.AccountOperationMapper;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.ActivationService;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class AccountOperationServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T11:00:00Z");

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private ActivationService activationService;
  @Mock private AccountOperationRepository accountOperationRepository;
  @Mock private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Mock private AuditService auditService;

  private AccountOperationServiceProvider provider;
  private TransactionTemplate txTemplate;

  @BeforeEach
  void setUp() {
    txTemplate =
        new TransactionTemplate(
            new PlatformTransactionManager() {
              @Override
              public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
              }

              @Override
              public void commit(TransactionStatus status) {}

              @Override
              public void rollback(TransactionStatus status) {}
            });

    provider =
        new AccountOperationServiceProvider(
            userIdentityService,
            keycloakAdminService,
            activationService,
            accountOperationRepository,
            accountLifecycleHistoryRepository,
            Mappers.getMapper(AccountOperationMapper.class),
            auditService,
            txTemplate,
            new AspenOperationsProperties(
                new AspenOperationsProperties.RetryProperties(3, 1000L, 2.0d), null),
            new AspenAccountProperties(
                "PENDING_VERIFICATION",
                true,
                Duration.ofDays(30),
                Duration.ofHours(12),
                Duration.ofMinutes(5),
                null),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  private AccountOperationServiceProvider providerWithWorker(
      AspenOperationsProperties.WorkerProperties worker) {
    return new AccountOperationServiceProvider(
        userIdentityService,
        keycloakAdminService,
        activationService,
        accountOperationRepository,
        accountLifecycleHistoryRepository,
        Mappers.getMapper(AccountOperationMapper.class),
        auditService,
        txTemplate,
        new AspenOperationsProperties(
            new AspenOperationsProperties.RetryProperties(3, 1000L, 2.0d), null, worker),
        new AspenAccountProperties(
            "PENDING_VERIFICATION",
            true,
            Duration.ofDays(30),
            Duration.ofHours(12),
            Duration.ofMinutes(5),
            null),
        Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldRecoverWhenStep3LocalPersistenceFailsWithoutCreatingDuplicateInKeycloak() {
    UUID identityId = UUID.randomUUID();
    UUID opId = UUID.randomUUID();

    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("alice@example.com", "alice", "Alice", "Doe", null, null);
    UserIdentityResponse pendingResponse =
        new UserIdentityResponse(
            identityId,
            "alice@example.com",
            "alice",
            null,
            false,
            "Alice",
            "Doe",
            null,
            null,
            AccountStatus.PENDING_VERIFICATION,
            AccountType.STANDARD,
            FIXED_NOW,
            FIXED_NOW,
            null,
            null,
            null);

    AccountOperation storedOp =
        AccountOperation.builder()
            .id(opId)
            .userId(identityId)
            .operationType(OperationType.CREATE_IDENTITY)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PENDING)
            .attemptCount(0)
            .idempotencyKey("idem-recover")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    UserIdentityAccountView unlinkedView =
        new UserIdentityAccountView(
            identityId,
            null,
            "alice@example.com",
            "alice",
            null,
            null,
            false,
            "Alice",
            "Doe",
            null,
            AccountStatus.PENDING_VERIFICATION,
            AccountType.STANDARD,
            FIXED_NOW,
            FIXED_NOW,
            null);

    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.CREATE_IDENTITY, "idem-recover"))
        .thenReturn(Optional.empty());
    when(userIdentityService.create(request)).thenReturn(pendingResponse);
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation arg = inv.getArgument(0);
              if (arg.getId() == null) {
                arg.setId(opId);
              }
              storedOp.setStatus(arg.getStatus());
              storedOp.setAttemptCount(arg.getAttemptCount());
              storedOp.setNextRetryAt(arg.getNextRetryAt());
              storedOp.setLastErrorCode(arg.getLastErrorCode());
              storedOp.setLastErrorMessage(arg.getLastErrorMessage());
              return storedOp;
            });
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(storedOp));
    when(accountOperationRepository.findByIdForUpdateSkipLocked(opId))
        .thenReturn(Optional.of(storedOp));
    when(userIdentityService.getAccountViewById(identityId)).thenReturn(unlinkedView);

    // 1st attempt: Keycloak creates user, Step 3 local DB fails
    when(keycloakAdminService.findByAspenIdentityId(identityId)).thenReturn(Optional.empty());
    when(keycloakAdminService.createUser(any(KeycloakCreateUserRequest.class)))
        .thenReturn("kc-user-77");
    when(userIdentityService.linkKeycloakUserId(identityId, "kc-user-77"))
        .thenThrow(new QueryTimeoutException("DB lock timeout"))
        .thenReturn(pendingResponse);

    assertThatThrownBy(
            () ->
                provider.createIdentityAndLinkKeycloak(
                    request, "idem-recover", "admin-1", "trace-1"))
        .isInstanceOf(QueryTimeoutException.class);

    assertThat(storedOp.getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(storedOp.getLastErrorCode()).isEqualTo("LOCAL_PERSISTENCE_ERROR");
    assertThat(storedOp.getNextRetryAt()).isNotNull();

    // 2nd attempt via retryCreateIdentityOperation: Keycloak finds existing user by aspenIdentityId
    when(keycloakAdminService.findByAspenIdentityId(identityId))
        .thenReturn(
            Optional.of(
                new KeycloakUserRepresentation(
                    "kc-user-77",
                    "alice@example.com",
                    "alice@example.com",
                    false,
                    true,
                    "Alice",
                    "Doe",
                    Map.of("aspenIdentityId", List.of(identityId.toString())))));

    UserIdentityResponse recovered = provider.retryCreateIdentityOperation(opId);

    assertThat(recovered.id()).isEqualTo(identityId);
    assertThat(recovered.operationId()).isEqualTo(opId);
    assertThat(storedOp.getStatus()).isEqualTo(OperationStatus.COMPLETED);
    // createUser called only once (no duplicate!)
    verify(keycloakAdminService).createUser(any());
    verify(keycloakAdminService, never()).setUserEnabled(any(), any(Boolean.class));
  }

  @Test
  void shouldNotCallKeycloakWhenLocalTransactionFails() {
    // ASP-ID-INC-09-003 : aucun appel distant si la transaction locale (identité + historique +
    // intention Outbox) échoue — l'opération n'est même pas marquée PROCESSING.
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("bob@example.com", "bob", "Bob", "Lee", null, null);
    when(userIdentityService.create(request)).thenThrow(new QueryTimeoutException("tx failed"));

    assertThatThrownBy(
            () ->
                provider.createIdentityAndLinkKeycloak(
                    request, "idem-notx", "admin-1", "trace-notx"))
        .isInstanceOf(QueryTimeoutException.class);

    verify(accountOperationRepository, never()).saveAndFlush(any());
    verify(keycloakAdminService, never()).findByAspenIdentityId(any());
    verify(keycloakAdminService, never()).createUser(any());
    verify(keycloakAdminService, never()).executeActionsEmail(any(), any(), anyLong());
  }

  @Test
  void shouldRejectPrivilegedAccountTypeBeforeCreatingOperationOrKeycloakUser() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest(
            "evil@example.com", "eve", "Eve", "Admin", null, AccountType.ADMIN);

    assertThatThrownBy(
            () ->
                provider.createIdentityAndLinkKeycloak(
                    request, "idem-priv", "caller-1", "trace-priv"))
        .isInstanceOf(fr.ece.identity_service.configs.exception.ApiException.class)
        .satisfies(
            ex ->
                assertThat(
                        ((fr.ece.identity_service.configs.exception.ApiException) ex)
                            .getErrorCode())
                    .isEqualTo(
                        fr.ece.identity_service.configs.exception.ErrorCode.PERMISSION_DENIED));

    verify(userIdentityService, never()).create(any());
    verify(accountOperationRepository, never()).saveAndFlush(any());
    verify(keycloakAdminService, never()).createUser(any());
    verify(auditService).recordFailure(any());
  }

  @Test
  void shouldApplyExponentialBackoffWithinJitterBounds() {
    // RetryProperties(3, 1000ms, 2.0, jitter 0.2) : base = 1000 * 2^(attempt-1).
    for (int i = 0; i < 50; i++) {
      assertThat(provider.computeBackoffDelayMs(1)).isBetween(800L, 1200L);
      assertThat(provider.computeBackoffDelayMs(2)).isBetween(1600L, 2400L);
      assertThat(provider.computeBackoffDelayMs(3)).isBetween(3200L, 4800L);
    }
  }

  @Test
  void shouldClaimDueFailedOperationsAsProcessing() {
    Instant now = Instant.now();
    AccountOperation due =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .operationType(OperationType.REVOKE_SESSIONS)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.FAILED)
            .attemptCount(1)
            .idempotencyKey("idem-claim-1")
            .nextRetryAt(now.minusSeconds(5))
            .createdAt(now)
            .updatedAt(now)
            .build();
    when(accountOperationRepository.findDueFailedOperationsForUpdateSkipLocked(any(), eq(10)))
        .thenReturn(List.of(due));
    when(accountOperationRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

    List<AccountOperation> claimed = provider.claimDueOperations(now, 10);

    assertThat(claimed).containsExactly(due);
    assertThat(due.getStatus()).isEqualTo(OperationStatus.PROCESSING);
    assertThat(due.getAttemptCount()).isEqualTo(2);
    assertThat(due.getNextRetryAt()).isNull();
    verify(accountOperationRepository).saveAll(any());
  }

  @Test
  void shouldReturnExistingCompletedOperationWithoutResubmitting() {
    // ASP-ID-INC-09-011 : rejeu sur (type, idempotency_key) COMPLETED → id existant, aucun
    // nouvel insert, aucune nouvelle exécution distante possible.
    UUID existingId = UUID.randomUUID();
    AccountOperation existing =
        AccountOperation.builder()
            .id(existingId)
            .userId(UUID.randomUUID())
            .operationType(OperationType.FILE_UPLOAD_INIT)
            .targetSystem(TargetSystem.OBJECT_STORAGE)
            .status(OperationStatus.COMPLETED)
            .attemptCount(1)
            .idempotencyKey("idem-done")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked(
            OperationType.FILE_UPLOAD_INIT.name(), "idem-done"))
        .thenReturn(Optional.of(existing));

    UUID result =
        provider.startExternalOperation(
            existing.getUserId(),
            OperationType.FILE_UPLOAD_INIT,
            TargetSystem.OBJECT_STORAGE,
            "idem-done",
            "hash-1",
            "corr-1");

    assertThat(result).isEqualTo(existingId);
    verify(accountOperationRepository, never()).save(any());
  }

  @Test
  void shouldRejectConcurrentProcessingOperation() {
    // ASP-ID-INC-09-011 : une opération déjà PROCESSING sur la même clé ne peut pas être
    // réclamée une seconde fois (pas de double exécution distante).
    AccountOperation processing =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .operationType(OperationType.FILE_DELETE)
            .targetSystem(TargetSystem.OBJECT_STORAGE)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("idem-busy")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked(
            OperationType.FILE_DELETE.name(), "idem-busy"))
        .thenReturn(Optional.of(processing));

    assertThatThrownBy(
            () ->
                provider.startExternalOperation(
                    processing.getUserId(),
                    OperationType.FILE_DELETE,
                    TargetSystem.OBJECT_STORAGE,
                    "idem-busy",
                    "hash-2",
                    "corr-2"))
        .isInstanceOf(fr.ece.identity_service.configs.exception.ApiException.class)
        .satisfies(
            ex ->
                assertThat(
                        ((fr.ece.identity_service.configs.exception.ApiException) ex)
                            .getErrorCode())
                    .isEqualTo(
                        fr.ece.identity_service.configs.exception.ErrorCode
                            .INVALID_STATE_TRANSITION));

    verify(accountOperationRepository, never()).save(any());
  }

  @Test
  void shouldReclaimFailedOperationForRetry() {
    // ASP-ID-INC-09-011 : une opération FAILED est réclamée en PROCESSING avec attempt_count+1.
    AccountOperation failed =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .operationType(OperationType.FILE_UPLOAD_INIT)
            .targetSystem(TargetSystem.OBJECT_STORAGE)
            .status(OperationStatus.FAILED)
            .attemptCount(2)
            .idempotencyKey("idem-retry")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked(
            OperationType.FILE_UPLOAD_INIT.name(), "idem-retry"))
        .thenReturn(Optional.of(failed));
    when(accountOperationRepository.save(any(AccountOperation.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    UUID result =
        provider.startExternalOperation(
            failed.getUserId(),
            OperationType.FILE_UPLOAD_INIT,
            TargetSystem.OBJECT_STORAGE,
            "idem-retry",
            "hash-3",
            "corr-3");

    assertThat(result).isEqualTo(failed.getId());
    assertThat(failed.getStatus()).isEqualTo(OperationStatus.PROCESSING);
    assertThat(failed.getAttemptCount()).isEqualTo(3);
  }

  @Test
  void shouldResolveConcurrentInsertRaceOnUniqueConstraint() {
    // ASP-ID-INC-09-011 : insert concurrent perdu sur uq_account_operation_type_idempotency →
    // relecture et application de la règle de déduplication sur la ligne gagnante.
    UUID winnerId = UUID.randomUUID();
    AccountOperation winner =
        AccountOperation.builder()
            .id(winnerId)
            .userId(UUID.randomUUID())
            .operationType(OperationType.FILE_UPLOAD_INIT)
            .targetSystem(TargetSystem.OBJECT_STORAGE)
            .status(OperationStatus.COMPLETED)
            .attemptCount(1)
            .idempotencyKey("idem-race")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked(
            any(), any()))
        .thenReturn(Optional.empty());
    when(accountOperationRepository.save(any(AccountOperation.class)))
        .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.FILE_UPLOAD_INIT, "idem-race"))
        .thenReturn(Optional.of(winner));

    UUID result =
        provider.startExternalOperation(
            winner.getUserId(),
            OperationType.FILE_UPLOAD_INIT,
            TargetSystem.OBJECT_STORAGE,
            "idem-race",
            "hash-4",
            "corr-4");

    assertThat(result).isEqualTo(winnerId);
  }

  @Test
  void shouldCapClaimBatchSize() {
    when(accountOperationRepository.findDueFailedOperationsForUpdateSkipLocked(any(), eq(100)))
        .thenReturn(List.of());
    when(accountOperationRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

    provider.claimDueOperations(Instant.now(), 500);

    verify(accountOperationRepository).findDueFailedOperationsForUpdateSkipLocked(any(), eq(100));
  }

  @Test
  void shouldRecoverAbandonedProcessingOperationsAsRetryable() {
    // ASP-ID-INC-09-008 / WP-ID-029 : une opération restée PROCESSING au-delà de la lease
    // (worker mort) est récupérée en FAILED avec backoff borné.
    AccountOperation stale =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .operationType(OperationType.REVOKE_SESSIONS)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("idem-stale-1")
            .updatedAt(FIXED_NOW.minusSeconds(600))
            .createdAt(FIXED_NOW.minusSeconds(600))
            .build();
    when(accountOperationRepository.findStaleProcessingOperationsForUpdateSkipLocked(
            any(), eq(100)))
        .thenReturn(List.of(stale));
    when(accountOperationRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

    int recovered = provider.recoverStaleProcessingOperations(FIXED_NOW);

    assertThat(recovered).isEqualTo(1);
    assertThat(stale.getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(stale.getLastErrorCode()).isEqualTo("LEASE_EXPIRED");
    assertThat(stale.getNextRetryAt()).isNotNull();
  }

  @Test
  void shouldNotScheduleRetryWhenStaleAttemptsAreExhausted() {
    // ASP-ID-INC-09-008 : au-delà de max-attempts, la récupération laisse un FAILED définitif.
    AccountOperation stale =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .operationType(OperationType.REVOKE_SESSIONS)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(3)
            .idempotencyKey("idem-stale-2")
            .updatedAt(FIXED_NOW.minusSeconds(600))
            .createdAt(FIXED_NOW.minusSeconds(600))
            .build();
    when(accountOperationRepository.findStaleProcessingOperationsForUpdateSkipLocked(
            any(), eq(100)))
        .thenReturn(List.of(stale));
    when(accountOperationRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

    provider.recoverStaleProcessingOperations(FIXED_NOW);

    assertThat(stale.getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(stale.getNextRetryAt()).isNull();
  }

  @Test
  void shouldDrainDueOperationsThroughWorker() {
    // ASP-ID-INC-09-006/007 / WP-ID-029 : le worker planifié réclame le lot FAILED échu
    // (SKIP LOCKED) et dispatche par type — ici REVOKE_SESSIONS → revokeSessions Keycloak.
    AccountOperation due =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(UUID.randomUUID())
            .operationType(OperationType.REVOKE_SESSIONS)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.FAILED)
            .attemptCount(1)
            .idempotencyKey("idem-worker-1")
            .nextRetryAt(FIXED_NOW.minusSeconds(5))
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    when(accountOperationRepository.findStaleProcessingOperationsForUpdateSkipLocked(
            any(), anyInt()))
        .thenReturn(List.of());
    when(accountOperationRepository.findDueFailedOperationsForUpdateSkipLocked(any(), eq(20)))
        .thenReturn(List.of(due));
    when(accountOperationRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
    when(accountOperationRepository.findById(due.getId())).thenReturn(Optional.of(due));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(userIdentityService.getAccountViewById(due.getUserId()))
        .thenReturn(
            new UserIdentityAccountView(
                due.getUserId(),
                "kc-worker",
                "worker@example.com",
                "worker",
                null,
                null,
                true,
                "Worker",
                "User",
                null,
                AccountStatus.ACTIVE,
                AccountType.STANDARD,
                FIXED_NOW,
                FIXED_NOW,
                null));

    provider.processDueOperations();

    assertThat(due.getStatus()).isEqualTo(OperationStatus.COMPLETED);
    verify(keycloakAdminService).revokeSessions("kc-worker");
  }

  @Test
  void shouldIsolateFailingOperationInWorkerBatch() {
    // ASP-ID-INC-09-006 : un échec unitaire n'interrompt pas le lot — l'opération suivante
    // est tout de même traitée.
    UUID failingUser = UUID.randomUUID();
    UUID okUser = UUID.randomUUID();
    AccountOperation failing =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(failingUser)
            .operationType(OperationType.REVOKE_SESSIONS)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.FAILED)
            .attemptCount(1)
            .idempotencyKey("idem-worker-fail")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    AccountOperation ok =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(okUser)
            .operationType(OperationType.REVOKE_SESSIONS)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.FAILED)
            .attemptCount(1)
            .idempotencyKey("idem-worker-ok")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();
    when(accountOperationRepository.findStaleProcessingOperationsForUpdateSkipLocked(
            any(), anyInt()))
        .thenReturn(List.of());
    when(accountOperationRepository.findDueFailedOperationsForUpdateSkipLocked(any(), eq(20)))
        .thenReturn(List.of(failing, ok));
    when(accountOperationRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
    when(accountOperationRepository.findById(ok.getId())).thenReturn(Optional.of(ok));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(userIdentityService.getAccountViewById(failingUser))
        .thenThrow(
            new fr.ece.identity_service.configs.exception.ApiException(
                fr.ece.identity_service.configs.exception.ErrorCode.RESOURCE_NOT_FOUND,
                "Identity not found"));
    when(userIdentityService.getAccountViewById(okUser))
        .thenReturn(
            new UserIdentityAccountView(
                okUser,
                "kc-ok",
                "ok@example.com",
                "ok",
                null,
                null,
                true,
                "Ok",
                "User",
                null,
                AccountStatus.ACTIVE,
                AccountType.STANDARD,
                FIXED_NOW,
                FIXED_NOW,
                null));

    provider.processDueOperations();

    assertThat(ok.getStatus()).isEqualTo(OperationStatus.COMPLETED);
    verify(keycloakAdminService).revokeSessions("kc-ok");
  }

  @Test
  void shouldSkipWorkerWhenDisabled() {
    // aspen.operations.worker.enabled=false : aucun claim, aucune exécution.
    AccountOperationServiceProvider disabledProvider =
        providerWithWorker(
            new AspenOperationsProperties.WorkerProperties(
                false, Duration.ofSeconds(15), 20, Duration.ofMinutes(5)));

    disabledProvider.processDueOperations();

    verify(accountOperationRepository, never())
        .findDueFailedOperationsForUpdateSkipLocked(any(), anyInt());
    verify(accountOperationRepository, never())
        .findStaleProcessingOperationsForUpdateSkipLocked(any(), anyInt());
    verify(keycloakAdminService, never()).revokeSessions(any());
  }

  @Test
  void shouldPurgeTerminalOperationsOlderThanRetention() {
    // ASP-ID-INC-09-015 / WP-ID-069 : purge bornée des COMPLETED/CANCELLED > P180D sous verrou.
    when(accountOperationRepository.tryAdvisoryXactLock(anyLong())).thenReturn(true);
    when(accountOperationRepository.deleteTerminalOperationsOlderThan(any(), anyInt()))
        .thenReturn(7);

    provider.purgeExpiredOperations();

    verify(accountOperationRepository)
        .deleteTerminalOperationsOlderThan(
            eq(FIXED_NOW.minus(java.time.Duration.ofDays(180))), anyInt());
  }

  @Test
  void shouldSkipPurgeWhenAdvisoryLockNotAcquired() {
    when(accountOperationRepository.tryAdvisoryXactLock(anyLong())).thenReturn(false);

    provider.purgeExpiredOperations();

    verify(accountOperationRepository, never()).deleteTerminalOperationsOlderThan(any(), anyInt());
  }
}

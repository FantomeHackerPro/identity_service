package fr.ece.identity_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.identity.dtos.request.UserIdentityEmailChangeRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class EmailChangeServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-15T18:30:00Z");
  private static final String SUBJECT = "kc-sub-user-1";
  private static final UUID IDENTITY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private AccountOperationRepository accountOperationRepository;
  @Mock private AuditService auditService;

  private EmailChangeServiceProvider provider;

  @BeforeEach
  void setUp() {
    TransactionTemplate txTemplate =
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
        new EmailChangeServiceProvider(
            userIdentityService,
            keycloakAdminService,
            accountOperationRepository,
            auditService,
            txTemplate,
            new AspenOperationsProperties(
                new AspenOperationsProperties.RetryProperties(3, 1000L, 2.0d), null),
            new SimpleMeterRegistry(),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldInitiateAndReplayCompletedEmailChangeWithoutCallingKeycloakTwice() {
    UUID opId = UUID.randomUUID();
    UserIdentityAccountView activeView = accountView("old@example.com", null);
    UserIdentityResponse markedResponse =
        identityResponse("old@example.com", "new@example.com", true, null);

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT)).thenReturn(activeView);
    when(userIdentityService.existsByNormalizedEmail("new@example.com")).thenReturn(false);

    AccountOperation storedOp =
        AccountOperation.builder()
            .id(opId)
            .userId(IDENTITY_ID)
            .operationType(OperationType.CHANGE_EMAIL)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":email-key-1")
            .requestHash(sha256(IDENTITY_ID + "|CHANGE_EMAIL|new@example.com"))
            .build();

    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.CHANGE_EMAIL, "user:" + IDENTITY_ID + ":email-key-1"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(storedOp));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation op = inv.getArgument(0);
              if (op.getId() == null) {
                op.setId(opId);
              }
              return op;
            });
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(storedOp));
    when(userIdentityService.markPendingEmail(IDENTITY_ID, "new@example.com"))
        .thenReturn(markedResponse);
    when(userIdentityService.getByKeycloakSubject(SUBJECT))
        .thenReturn(identityResponse("old@example.com", "new@example.com", true, null));

    UserIdentityResponse first =
        provider.initiateEmailChange(
            SUBJECT,
            new UserIdentityEmailChangeRequest(" New@Example.COM "),
            "email-key-1",
            "corr-1");
    assertThat(first.operationId()).isEqualTo(opId);
    assertThat(first.pendingEmail()).isEqualTo("new@example.com");

    storedOp.setStatus(OperationStatus.COMPLETED);
    UserIdentityResponse replay =
        provider.initiateEmailChange(
            SUBJECT,
            new UserIdentityEmailChangeRequest("new@example.com"),
            "email-key-1",
            "corr-2");
    assertThat(replay.operationId()).isEqualTo(opId);
    assertThat(replay.pendingEmail()).isEqualTo("new@example.com");

    verify(keycloakAdminService, times(1)).initiateEmailChange(SUBJECT, "new@example.com");
    verify(userIdentityService, times(1)).markPendingEmail(IDENTITY_ID, "new@example.com");
  }

  @Test
  void shouldRejectInitiateReplayWithDifferentEmailForSameIdempotencyKey() {
    UserIdentityAccountView activeView = accountView("old@example.com", "new@example.com");
    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT)).thenReturn(activeView);

    AccountOperation existingOp =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(IDENTITY_ID)
            .operationType(OperationType.CHANGE_EMAIL)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.COMPLETED)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":email-key-conflict")
            .requestHash(sha256(IDENTITY_ID + "|CHANGE_EMAIL|new@example.com"))
            .build();
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.CHANGE_EMAIL, "user:" + IDENTITY_ID + ":email-key-conflict"))
        .thenReturn(Optional.of(existingOp));

    assertThatThrownBy(
            () ->
                provider.initiateEmailChange(
                    SUBJECT,
                    new UserIdentityEmailChangeRequest("other@example.com"),
                    "email-key-conflict",
                    "corr-3"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    verify(keycloakAdminService, never()).initiateEmailChange(any(), any());
  }

  @Test
  void shouldRejectConcurrentInitiateWhenOperationIsAlreadyProcessing() {
    UserIdentityAccountView activeView = accountView("old@example.com", null);
    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT)).thenReturn(activeView);

    AccountOperation processingOp =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(IDENTITY_ID)
            .operationType(OperationType.CHANGE_EMAIL)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":email-key-busy")
            .requestHash(sha256(IDENTITY_ID + "|CHANGE_EMAIL|new@example.com"))
            .build();
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.CHANGE_EMAIL, "user:" + IDENTITY_ID + ":email-key-busy"))
        .thenReturn(Optional.of(processingOp));

    assertThatThrownBy(
            () ->
                provider.initiateEmailChange(
                    SUBJECT,
                    new UserIdentityEmailChangeRequest("new@example.com"),
                    "email-key-busy",
                    "corr-4"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    verify(keycloakAdminService, never()).initiateEmailChange(any(), any());
  }

  @Test
  void shouldAllowRetryWithSameIdempotencyKeyAfterTransientKeycloakFailure() {
    UUID opId = UUID.randomUUID();
    UserIdentityAccountView activeView = accountView("old@example.com", null);
    UserIdentityResponse markedResponse =
        identityResponse("old@example.com", "new@example.com", true, null);

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT)).thenReturn(activeView);
    when(userIdentityService.existsByNormalizedEmail("new@example.com")).thenReturn(false);

    AccountOperation operation =
        AccountOperation.builder()
            .id(opId)
            .userId(IDENTITY_ID)
            .operationType(OperationType.CHANGE_EMAIL)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":retry-key-1")
            .requestHash(sha256(IDENTITY_ID + "|CHANGE_EMAIL|new@example.com"))
            .build();

    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.CHANGE_EMAIL, "user:" + IDENTITY_ID + ":retry-key-1"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(operation))
        .thenReturn(Optional.of(operation));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation op = inv.getArgument(0);
              if (op.getId() == null) {
                op.setId(opId);
              }
              return op;
            });
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(operation));
    doThrow(
            new KeycloakOperationException(
                true, ErrorCode.DEPENDENCY_UNAVAILABLE, "KC_503", "Keycloak unavailable"))
        .doNothing()
        .when(keycloakAdminService)
        .initiateEmailChange(SUBJECT, "new@example.com");
    when(userIdentityService.markPendingEmail(IDENTITY_ID, "new@example.com"))
        .thenReturn(markedResponse);

    assertThatThrownBy(
            () ->
                provider.initiateEmailChange(
                    SUBJECT,
                    new UserIdentityEmailChangeRequest("new@example.com"),
                    "retry-key-1",
                    "corr-fail"))
        .isInstanceOf(KeycloakOperationException.class);
    assertThat(operation.getStatus()).isEqualTo(OperationStatus.FAILED);

    UserIdentityResponse retried =
        provider.initiateEmailChange(
            SUBJECT,
            new UserIdentityEmailChangeRequest("new@example.com"),
            "retry-key-1",
            "corr-retry");
    assertThat(retried.operationId()).isEqualTo(opId);
    assertThat(operation.getAttemptCount()).isEqualTo(2);
    assertThat(operation.getStatus()).isEqualTo(OperationStatus.COMPLETED);
  }

  @Test
  void shouldSkipDuplicateInitiateWithoutKeyWhenPendingEmailAlreadyMatches() {
    UserIdentityAccountView pendingView = accountView("old@example.com", "new@example.com");
    UserIdentityResponse existingResp =
        identityResponse("old@example.com", "new@example.com", true, null);

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT))
        .thenReturn(pendingView);
    when(userIdentityService.getByKeycloakSubject(SUBJECT)).thenReturn(existingResp);

    UserIdentityResponse result =
        provider.initiateEmailChange(
            SUBJECT, new UserIdentityEmailChangeRequest("NEW@EXAMPLE.COM"), null, "corr-dup");
    assertThat(result.pendingEmail()).isEqualTo("new@example.com");
    verify(keycloakAdminService, never()).initiateEmailChange(any(), any());
    verify(accountOperationRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldConfirmAndReplayCompletedConfirmationEvenAfterPendingEmailWasCleared() {
    UUID opId = UUID.randomUUID();
    UserIdentityAccountView withPending = accountView("old@example.com", "new@example.com");
    UserIdentityAccountView afterCleared = accountView("new@example.com", null);
    UserIdentityResponse applied = identityResponse("new@example.com", null, true, null);

    AccountOperation storedOp =
        AccountOperation.builder()
            .id(opId)
            .userId(IDENTITY_ID)
            .operationType(OperationType.VERIFY_EMAIL_SYNC)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":confirm-key-1")
            .requestHash(sha256(IDENTITY_ID + "|VERIFY_EMAIL_SYNC"))
            .build();

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT))
        .thenReturn(withPending)
        .thenReturn(afterCleared);
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.VERIFY_EMAIL_SYNC, "user:" + IDENTITY_ID + ":confirm-key-1"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(storedOp));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation op = inv.getArgument(0);
              if (op.getId() == null) {
                op.setId(opId);
              }
              return op;
            });
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(storedOp));
    when(keycloakAdminService.findById(SUBJECT))
        .thenReturn(
            Optional.of(
                new KeycloakUserRepresentation(
                    SUBJECT, "user1", "new@example.com", true, true, "Alice", "Doe", Map.of())));
    when(userIdentityService.applyVerifiedEmailChange(IDENTITY_ID, "new@example.com"))
        .thenReturn(applied);
    when(userIdentityService.getByKeycloakSubject(SUBJECT)).thenReturn(applied);

    UserIdentityResponse confirmed =
        provider.confirmEmailChange(SUBJECT, "confirm-key-1", "corr-c1");
    assertThat(confirmed.email()).isEqualTo("new@example.com");
    assertThat(confirmed.operationId()).isEqualTo(opId);

    storedOp.setStatus(OperationStatus.COMPLETED);
    UserIdentityResponse replayed =
        provider.confirmEmailChange(SUBJECT, "confirm-key-1", "corr-c2");
    assertThat(replayed.email()).isEqualTo("new@example.com");
    assertThat(replayed.operationId()).isEqualTo(opId);

    verify(keycloakAdminService, times(1)).findById(SUBJECT);
    verify(userIdentityService, times(1)).applyVerifiedEmailChange(IDENTITY_ID, "new@example.com");
    verify(keycloakAdminService, times(1)).revokeSessions(SUBJECT);
  }

  @Test
  void shouldRejectConfirmWhenPendingEmailChangeIsExpired() {
    UserIdentityAccountView expiredView =
        accountView("old@example.com", "new@example.com", FIXED_NOW.minus(Duration.ofMinutes(1)));

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT))
        .thenReturn(expiredView);

    assertThatThrownBy(() -> provider.confirmEmailChange(SUBJECT, null, "corr-expired"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    verify(userIdentityService).clearPendingEmailChange(IDENTITY_ID);
    verify(keycloakAdminService, never()).findById(any());
    verify(accountOperationRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldAllowNewInitiateWhenPendingEmailChangeIsExpired() {
    UUID opId = UUID.randomUUID();
    UserIdentityAccountView expiredView =
        accountView("old@example.com", "new@example.com", FIXED_NOW.minus(Duration.ofMinutes(1)));
    UserIdentityResponse markedResponse =
        identityResponse("old@example.com", "new@example.com", true, null);

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT))
        .thenReturn(expiredView);
    when(userIdentityService.existsByNormalizedEmail("new@example.com")).thenReturn(false);
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation op = inv.getArgument(0);
              if (op.getId() == null) {
                op.setId(opId);
              }
              return op;
            });
    AccountOperation claimedOp =
        AccountOperation.builder()
            .id(opId)
            .userId(IDENTITY_ID)
            .operationType(OperationType.CHANGE_EMAIL)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .build();
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(claimedOp));
    when(userIdentityService.markPendingEmail(IDENTITY_ID, "new@example.com"))
        .thenReturn(markedResponse);

    UserIdentityResponse result =
        provider.initiateEmailChange(
            SUBJECT,
            new UserIdentityEmailChangeRequest("new@example.com"),
            null,
            "corr-expired-retry");

    assertThat(result.pendingEmail()).isEqualTo("new@example.com");
    assertThat(result.operationId()).isEqualTo(opId);
    verify(keycloakAdminService, times(1)).initiateEmailChange(SUBJECT, "new@example.com");
    verify(userIdentityService, times(1)).markPendingEmail(IDENTITY_ID, "new@example.com");
  }

  @Test
  void shouldConfirmEmailChangeEvenWhenSessionRevocationFails() {
    UUID opId = UUID.randomUUID();
    UserIdentityAccountView withPending = accountView("old@example.com", "new@example.com");
    UserIdentityAccountView afterCleared = accountView("new@example.com", null);
    UserIdentityResponse applied = identityResponse("new@example.com", null, true, null);

    AccountOperation storedOp =
        AccountOperation.builder()
            .id(opId)
            .userId(IDENTITY_ID)
            .operationType(OperationType.VERIFY_EMAIL_SYNC)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PROCESSING)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":confirm-revoke-fail")
            .requestHash(sha256(IDENTITY_ID + "|VERIFY_EMAIL_SYNC"))
            .build();

    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT))
        .thenReturn(withPending)
        .thenReturn(afterCleared);
    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.VERIFY_EMAIL_SYNC, "user:" + IDENTITY_ID + ":confirm-revoke-fail"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(storedOp));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation op = inv.getArgument(0);
              if (op.getId() == null) {
                op.setId(opId);
              }
              return op;
            });
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(storedOp));
    when(keycloakAdminService.findById(SUBJECT))
        .thenReturn(
            Optional.of(
                new KeycloakUserRepresentation(
                    SUBJECT, "user1", "new@example.com", true, true, "Alice", "Doe", Map.of())));
    when(userIdentityService.applyVerifiedEmailChange(IDENTITY_ID, "new@example.com"))
        .thenReturn(applied);
    doThrow(new RuntimeException("keycloak down"))
        .when(keycloakAdminService)
        .revokeSessions(SUBJECT);

    UserIdentityResponse confirmed =
        provider.confirmEmailChange(SUBJECT, "confirm-revoke-fail", "corr-revoke-fail");

    assertThat(confirmed.email()).isEqualTo("new@example.com");
    verify(keycloakAdminService, times(1)).revokeSessions(SUBJECT);
  }

  @Test
  void shouldRejectOversizedIdempotencyKeyAndHandleConcurrentInsertConflict() {
    UserIdentityAccountView activeView = accountView("old@example.com", "new@example.com");
    when(userIdentityService.getActiveAccountViewByKeycloakSubject(SUBJECT)).thenReturn(activeView);

    String oversizedKey = "k".repeat(151);
    assertThatThrownBy(() -> provider.confirmEmailChange(SUBJECT, oversizedKey, "corr-long"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));

    AccountOperation racedCompleted =
        AccountOperation.builder()
            .id(UUID.randomUUID())
            .userId(IDENTITY_ID)
            .operationType(OperationType.VERIFY_EMAIL_SYNC)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.COMPLETED)
            .attemptCount(1)
            .idempotencyKey("user:" + IDENTITY_ID + ":race-key")
            .requestHash(sha256(IDENTITY_ID + "|VERIFY_EMAIL_SYNC"))
            .build();
    UserIdentityResponse currentResp = identityResponse("new@example.com", null, true, null);

    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            eq(OperationType.VERIFY_EMAIL_SYNC), eq("user:" + IDENTITY_ID + ":race-key")))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(racedCompleted));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenThrow(new DataIntegrityViolationException("duplicate key"));
    when(userIdentityService.getByKeycloakSubject(SUBJECT)).thenReturn(currentResp);

    UserIdentityResponse raceRecovered =
        provider.confirmEmailChange(SUBJECT, "race-key", "corr-race");
    assertThat(raceRecovered.operationId()).isEqualTo(racedCompleted.getId());

    ArgumentCaptor<AccountOperation> captor = ArgumentCaptor.forClass(AccountOperation.class);
    verify(accountOperationRepository).saveAndFlush(captor.capture());
    assertThat(captor.getValue().getRequestHash())
        .isEqualTo(sha256(IDENTITY_ID + "|VERIFY_EMAIL_SYNC"));
  }

  private static UserIdentityAccountView accountView(String email, String pendingEmail) {
    return accountView(
        email, pendingEmail, pendingEmail == null ? null : FIXED_NOW.plus(Duration.ofHours(1)));
  }

  private static UserIdentityAccountView accountView(
      String email, String pendingEmail, Instant pendingEmailExpiresAt) {
    return new UserIdentityAccountView(
        IDENTITY_ID,
        SUBJECT,
        email,
        "alice",
        pendingEmail,
        pendingEmailExpiresAt,
        true,
        "Alice",
        "Doe",
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        null);
  }

  private static UserIdentityResponse identityResponse(
      String email, String pendingEmail, boolean emailVerified, UUID operationId) {
    return new UserIdentityResponse(
        IDENTITY_ID,
        email,
        "alice",
        pendingEmail,
        emailVerified,
        "Alice",
        "Doe",
        null,
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        operationId,
        null,
        null);
  }

  private static String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }
}

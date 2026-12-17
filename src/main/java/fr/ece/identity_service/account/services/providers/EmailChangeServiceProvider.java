package fr.ece.identity_service.account.services.providers;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.EmailChangeService;
import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.idempotency.IdempotencySupport;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.enums.AuditActorType;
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
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestration en 3 étapes du changement d'email : déclenche le workflow Keycloak hors transaction
 * SQL, garantit l'idempotence via {@code Idempotency-Key} / {@code requestHash} et conserve l'email
 * actif en base jusqu'à vérification confirmée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailChangeServiceProvider implements EmailChangeService {

  private static final int MAX_ERROR_MESSAGE_LENGTH = 500;

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final AccountOperationRepository accountOperationRepository;
  private final AuditService auditService;
  private final TransactionTemplate transactionTemplate;
  private final AspenOperationsProperties operationsProperties;
  private final MeterRegistry meterRegistry;
  private final Clock clock;

  @Override
  public UserIdentityResponse initiateEmailChange(
      String keycloakSubject,
      UserIdentityEmailChangeRequest request,
      String idempotencyKeyHeader,
      String correlationId) {
    String normalizedNewEmail = request.newEmail().strip().toLowerCase(Locale.ROOT);
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);

    ResolvedIdempotency idempotency =
        resolveIdempotency(
            idempotencyKeyHeader,
            identity.id(),
            "change-email",
            identity.id() + "|CHANGE_EMAIL|" + normalizedNewEmail);

    if (idempotency.explicit()) {
      Optional<UserIdentityResponse> replayed =
          findReplayForInitiate(
              keycloakSubject, identity.id(), idempotency.storageKey(), idempotency.requestHash());
      if (replayed.isPresent()) {
        return replayed.get();
      }
    }

    if (normalizedNewEmail.equals(identity.email())) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "New email must be different from current active email");
    }
    if (!idempotency.explicit()
        && normalizedNewEmail.equals(identity.pendingEmail())
        && !isPendingEmailExpired(identity)) {
      log.info(
          "Email change already pending for identityId={}, skipping duplicate call", identity.id());
      return userIdentityService.getByKeycloakSubject(keycloakSubject);
    }
    if (userIdentityService.existsByNormalizedEmail(normalizedNewEmail)) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists");
    }

    ClaimOutcome claimOutcome =
        claimOrCreateOperation(
            identity.id(),
            OperationType.CHANGE_EMAIL,
            idempotency,
            correlationId,
            () -> userIdentityService.getByKeycloakSubject(keycloakSubject));
    if (claimOutcome.replayedResponse() != null) {
      return claimOutcome.replayedResponse();
    }
    AccountOperation operation = claimOutcome.operation();

    try {
      keycloakAdminService.initiateEmailChange(identity.keycloakUserId(), normalizedNewEmail);
    } catch (KeycloakOperationException ex) {
      markOperationFailedSafely(
          operation.getId(), ex.getSafeCode(), ex.getMessage(), ex.isTransientError());
      auditService.recordFailure(
          new AuditRecordCommand(
              keycloakSubject,
              AuditActorType.USER,
              "EMAIL_CHANGE_INITIATE",
              "USER_IDENTITY",
              identity.id().toString(),
              ex.getMessage(),
              Map.of("email", identity.email()),
              Map.of("pendingEmail", normalizedNewEmail, "errorCode", ex.getSafeCode()),
              correlationId));
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "initiate", "outcome", "failure")
          .increment();
      throw ex;
    }

    try {
      UserIdentityResponse updated =
          transactionTemplate.execute(
              status -> {
                UserIdentityResponse resp =
                    userIdentityService.markPendingEmail(identity.id(), normalizedNewEmail);
                AccountOperation op =
                    accountOperationRepository.findById(operation.getId()).orElseThrow();
                Instant now = Instant.now(clock);
                op.setStatus(OperationStatus.COMPLETED);
                op.setLastErrorCode(null);
                op.setLastErrorMessage(null);
                op.setNextRetryAt(null);
                op.setCompletedAt(now);
                op.setUpdatedAt(now);
                accountOperationRepository.saveAndFlush(op);
                auditService.recordSuccess(
                    new AuditRecordCommand(
                        keycloakSubject,
                        AuditActorType.USER,
                        "EMAIL_CHANGE_INITIATE",
                        "USER_IDENTITY",
                        identity.id().toString(),
                        "Initiated email change via Keycloak",
                        Map.of("email", identity.email()),
                        Map.of("email", identity.email(), "pendingEmail", normalizedNewEmail),
                        correlationId));
                return resp.withOperationId(op.getId());
              });
      if (updated == null) {
        throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to finalize email change");
      }
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "initiate", "outcome", "success")
          .increment();
      log.info("Initiated email change via Keycloak for identityId={}", identity.id());
      return updated;
    } catch (RuntimeException ex) {
      markOperationFailedSafely(
          operation.getId(), "LOCAL_PERSISTENCE_ERROR", ex.getMessage(), true);
      throw ex;
    }
  }

  @Override
  public UserIdentityResponse confirmEmailChange(
      String keycloakSubject, String idempotencyKeyHeader, String correlationId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);

    ResolvedIdempotency idempotency =
        resolveIdempotency(
            idempotencyKeyHeader,
            identity.id(),
            "confirm-email-change",
            identity.id() + "|VERIFY_EMAIL_SYNC");

    if (idempotency.explicit()) {
      Optional<UserIdentityResponse> replayed =
          findReplayForConfirm(
              keycloakSubject, identity.id(), idempotency.storageKey(), idempotency.requestHash());
      if (replayed.isPresent()) {
        return replayed.get();
      }
    }

    if (identity.pendingEmail() == null || identity.pendingEmail().isBlank()) {
      throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION, "No pending email change found");
    }
    if (isPendingEmailExpired(identity)) {
      userIdentityService.clearPendingEmailChange(identity.id());
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Pending email change has expired");
    }

    ClaimOutcome claimOutcome =
        claimOrCreateOperation(
            identity.id(),
            OperationType.VERIFY_EMAIL_SYNC,
            idempotency,
            correlationId,
            () -> userIdentityService.getByKeycloakSubject(keycloakSubject));
    if (claimOutcome.replayedResponse() != null) {
      return claimOutcome.replayedResponse();
    }
    AccountOperation operation = claimOutcome.operation();

    KeycloakUserRepresentation kcUser;
    try {
      kcUser =
          keycloakAdminService
              .findById(identity.keycloakUserId())
              .orElseThrow(
                  () ->
                      new ApiException(
                          ErrorCode.DEPENDENCY_UNAVAILABLE, "Linked Keycloak user was not found"));
    } catch (KeycloakOperationException ex) {
      markOperationFailedSafely(
          operation.getId(), ex.getSafeCode(), ex.getMessage(), ex.isTransientError());
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "confirm", "outcome", "failure")
          .increment();
      throw ex;
    } catch (ApiException ex) {
      markOperationFailedSafely(operation.getId(), ex.getErrorCode().name(), ex.getMessage(), true);
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "confirm", "outcome", "failure")
          .increment();
      throw ex;
    }

    if (!kcUser.isEmailVerified()
        || kcUser.email() == null
        || !identity.pendingEmail().equalsIgnoreCase(kcUser.email().strip())) {
      markOperationFailedSafely(
          operation.getId(),
          "EMAIL_NOT_VERIFIED",
          "New email is not verified in Keycloak yet",
          false);
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "confirm", "outcome", "failure")
          .increment();
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "New email is not verified in Keycloak yet");
    }

    try {
      UserIdentityResponse updated =
          transactionTemplate.execute(
              status -> {
                UserIdentityResponse applied =
                    userIdentityService.applyVerifiedEmailChange(
                        identity.id(), identity.pendingEmail());
                AccountOperation op =
                    accountOperationRepository.findById(operation.getId()).orElseThrow();
                Instant now = Instant.now(clock);
                op.setStatus(OperationStatus.COMPLETED);
                op.setLastErrorCode(null);
                op.setLastErrorMessage(null);
                op.setNextRetryAt(null);
                op.setCompletedAt(now);
                op.setUpdatedAt(now);
                accountOperationRepository.saveAndFlush(op);
                auditService.recordSuccess(
                    new AuditRecordCommand(
                        keycloakSubject,
                        AuditActorType.USER,
                        "EMAIL_CHANGE_CONFIRM",
                        "USER_IDENTITY",
                        identity.id().toString(),
                        "Confirmed verified email change",
                        Map.of("email", identity.email()),
                        Map.of("email", applied.email(), "emailVerified", true),
                        correlationId));
                return applied.withOperationId(op.getId());
              });
      if (updated == null) {
        throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to confirm email change");
      }
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "confirm", "outcome", "success")
          .increment();
      revokeSessionsAfterEmailChange(identity.keycloakUserId());
      return updated;
    } catch (RuntimeException ex) {
      markOperationFailedSafely(
          operation.getId(), "LOCAL_PERSISTENCE_ERROR", ex.getMessage(), true);
      throw ex;
    }
  }

  /**
   * Réévalue les sessions après un changement d'email confirmé ({@code ASP-ID-INC-13-016}, {@code
   * DEC-IMPL-44}) : logout Keycloak global, best-effort hors transaction — un échec de révocation
   * ne doit pas faire échouer la confirmation déjà commitée.
   */
  private void revokeSessionsAfterEmailChange(String keycloakUserId) {
    try {
      keycloakAdminService.revokeSessions(keycloakUserId);
    } catch (RuntimeException ex) {
      log.warn("Could not revoke Keycloak sessions after email change: {}", ex.getMessage());
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "confirm", "outcome", "revoke_failed")
          .increment();
    }
  }

  private boolean isPendingEmailExpired(UserIdentityAccountView identity) {
    Instant expiresAt = identity.pendingEmailExpiresAt();
    return expiresAt == null || !expiresAt.isAfter(Instant.now(clock));
  }

  private Optional<UserIdentityResponse> findReplayForInitiate(
      String keycloakSubject, UUID identityId, String storageKey, String requestHash) {
    return resolveExistingOperationReplay(
        OperationType.CHANGE_EMAIL,
        storageKey,
        identityId,
        requestHash,
        () -> userIdentityService.getByKeycloakSubject(keycloakSubject));
  }

  private Optional<UserIdentityResponse> findReplayForConfirm(
      String keycloakSubject, UUID identityId, String storageKey, String requestHash) {
    return resolveExistingOperationReplay(
        OperationType.VERIFY_EMAIL_SYNC,
        storageKey,
        identityId,
        requestHash,
        () -> userIdentityService.getByKeycloakSubject(keycloakSubject));
  }

  private Optional<UserIdentityResponse> resolveExistingOperationReplay(
      OperationType operationType,
      String storageKey,
      UUID identityId,
      String requestHash,
      java.util.function.Supplier<UserIdentityResponse> responseSupplier) {
    Optional<AccountOperation> existingOpt =
        accountOperationRepository.findByOperationTypeAndIdempotencyKey(operationType, storageKey);
    if (existingOpt.isEmpty()) {
      return Optional.empty();
    }
    AccountOperation existing = existingOpt.get();
    validateOwnershipAndHash(existing, identityId, requestHash);
    if (existing.getStatus() == OperationStatus.COMPLETED) {
      return Optional.of(responseSupplier.get().withOperationId(existing.getId()));
    }
    if (existing.getStatus() == OperationStatus.PROCESSING) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Email change operation already in progress");
    }
    return Optional.empty();
  }

  private ClaimOutcome claimOrCreateOperation(
      UUID identityId,
      OperationType operationType,
      ResolvedIdempotency idempotency,
      String correlationId,
      java.util.function.Supplier<UserIdentityResponse> responseSupplier) {
    try {
      AccountOperation claimed =
          transactionTemplate.execute(
              status -> {
                Instant now = Instant.now(clock);
                if (idempotency.explicit()) {
                  Optional<AccountOperation> existingOpt =
                      accountOperationRepository.findByOperationTypeAndIdempotencyKey(
                          operationType, idempotency.storageKey());
                  if (existingOpt.isPresent()) {
                    AccountOperation existing = existingOpt.get();
                    validateOwnershipAndHash(existing, identityId, idempotency.requestHash());
                    if (existing.getStatus() == OperationStatus.COMPLETED) {
                      return existing;
                    }
                    if (existing.getStatus() == OperationStatus.PROCESSING) {
                      throw new ApiException(
                          ErrorCode.INVALID_STATE_TRANSITION,
                          "Email change operation already in progress");
                    }
                    existing.setStatus(OperationStatus.PROCESSING);
                    existing.setAttemptCount(existing.getAttemptCount() + 1);
                    existing.setCorrelationId(correlationId);
                    existing.setUpdatedAt(now);
                    existing.setLastErrorCode(null);
                    existing.setLastErrorMessage(null);
                    existing.setNextRetryAt(null);
                    return accountOperationRepository.saveAndFlush(existing);
                  }
                }
                return accountOperationRepository.saveAndFlush(
                    AccountOperation.builder()
                        .userId(identityId)
                        .operationType(operationType)
                        .targetSystem(TargetSystem.KEYCLOAK)
                        .status(OperationStatus.PROCESSING)
                        .attemptCount(1)
                        .idempotencyKey(idempotency.storageKey())
                        .requestHash(idempotency.requestHash())
                        .correlationId(correlationId)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
              });
      if (claimed == null) {
        throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to create email change operation");
      }
      if (idempotency.explicit() && claimed.getStatus() == OperationStatus.COMPLETED) {
        return new ClaimOutcome(null, responseSupplier.get().withOperationId(claimed.getId()));
      }
      return new ClaimOutcome(claimed, null);
    } catch (DataIntegrityViolationException ex) {
      if (!idempotency.explicit()) {
        throw ex;
      }
      Optional<UserIdentityResponse> replay =
          resolveExistingOperationReplay(
              operationType,
              idempotency.storageKey(),
              identityId,
              idempotency.requestHash(),
              responseSupplier);
      if (replay.isPresent()) {
        return new ClaimOutcome(null, replay.get());
      }
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Concurrent email change operation already in progress",
          ex);
    }
  }

  private void validateOwnershipAndHash(
      AccountOperation existing, UUID identityId, String expectedRequestHash) {
    if (!identityId.equals(existing.getUserId())) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Idempotency-Key belongs to another user");
    }
    if (!Objects.equals(expectedRequestHash, existing.getRequestHash())) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Idempotency-Key already used with a different payload");
    }
  }

  private ResolvedIdempotency resolveIdempotency(
      String idempotencyKeyHeader, UUID identityId, String autoPrefix, String canonicalPayload) {
    String requestHash = sha256Hex(canonicalPayload);
    if (idempotencyKeyHeader == null || idempotencyKeyHeader.isBlank()) {
      return new ResolvedIdempotency(
          false, autoPrefix + ":" + identityId + ":" + UUID.randomUUID(), requestHash);
    }
    String cleanKey = idempotencyKeyHeader.strip();
    if (cleanKey.length() > IdempotencySupport.MAX_IDEMPOTENCY_KEY_LENGTH) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "Idempotency-Key must not exceed "
              + IdempotencySupport.MAX_IDEMPOTENCY_KEY_LENGTH
              + " characters");
    }
    String scopedKey = "user:" + identityId + ":" + cleanKey;
    if (scopedKey.length() > IdempotencySupport.MAX_IDEMPOTENCY_KEY_LENGTH) {
      scopedKey = "uh:" + sha256Hex(identityId + "|" + cleanKey);
    }
    return new ResolvedIdempotency(true, scopedKey, requestHash);
  }

  private static String sha256Hex(String value) {
    return IdempotencySupport.sha256Hex(value);
  }

  private void markOperationFailedSafely(
      UUID operationId, String errorCode, String errorMessage, boolean transientError) {
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            AccountOperation op = accountOperationRepository.findById(operationId).orElse(null);
            if (op == null) {
              return;
            }
            Instant now = Instant.now(clock);
            op.setStatus(OperationStatus.FAILED);
            op.setUpdatedAt(now);
            op.setLastErrorCode(truncate(errorCode, 100));
            op.setLastErrorMessage(truncate(errorMessage, MAX_ERROR_MESSAGE_LENGTH));
            op.setNextRetryAt(
                transientError
                    ? now.plusMillis(operationsProperties.retry().initialInterval())
                    : null);
            accountOperationRepository.saveAndFlush(op);
          });
    } catch (RuntimeException ignored) {
      log.warn("Could not record FAILED status for email change operationId={}", operationId);
    }
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }

  private record ResolvedIdempotency(boolean explicit, String storageKey, String requestHash) {}

  private record ClaimOutcome(AccountOperation operation, UserIdentityResponse replayedResponse) {}
}

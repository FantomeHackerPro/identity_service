package fr.ece.identity_service.account.services.providers;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.EmailChangeService;
import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestration en 3 étapes du changement d'email (`DEC-OPEN-05`) : déclenche le workflow Keycloak
 * hors transaction SQL et conserve l'email actif en base jusqu'à vérification confirmée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailChangeServiceProvider implements EmailChangeService {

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
      String keycloakSubject, UserIdentityEmailChangeRequest request, String correlationId) {
    String normalizedNewEmail = request.newEmail().strip().toLowerCase(Locale.ROOT);

    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    if (normalizedNewEmail.equals(identity.email())) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "New email must be different from current active email");
    }
    if (userIdentityService.existsByNormalizedEmail(normalizedNewEmail)) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists");
    }

    AccountOperation operation =
        transactionTemplate.execute(
            status -> {
              Instant now = Instant.now(clock);
              return accountOperationRepository.saveAndFlush(
                  AccountOperation.builder()
                      .userId(identity.id())
                      .operationType(OperationType.CHANGE_EMAIL)
                      .targetSystem(TargetSystem.KEYCLOAK)
                      .status(OperationStatus.PROCESSING)
                      .attemptCount(1)
                      .idempotencyKey("change-email:" + identity.id() + ":" + UUID.randomUUID())
                      .correlationId(correlationId)
                      .createdAt(now)
                      .updatedAt(now)
                      .build());
            });

    if (operation == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to create email change operation");
    }

    try {
      keycloakAdminService.initiateEmailChange(identity.keycloakUserId(), normalizedNewEmail);
    } catch (KeycloakOperationException ex) {
      markOperationFailed(operation.getId(), ex);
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

    UserIdentityResponse updated =
        transactionTemplate.execute(
            status -> {
              UserIdentityResponse resp =
                  userIdentityService.markPendingEmail(identity.id(), normalizedNewEmail);
              AccountOperation op =
                  accountOperationRepository.findById(operation.getId()).orElseThrow();
              Instant now = Instant.now(clock);
              op.setStatus(OperationStatus.COMPLETED);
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
  }

  @Override
  public UserIdentityResponse confirmEmailChange(String keycloakSubject, String correlationId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    if (identity.pendingEmail() == null || identity.pendingEmail().isBlank()) {
      throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION, "No pending email change found");
    }

    KeycloakUserRepresentation kcUser =
        keycloakAdminService
            .findById(identity.keycloakUserId())
            .orElseThrow(
                () ->
                    new ApiException(
                        ErrorCode.DEPENDENCY_UNAVAILABLE, "Linked Keycloak user was not found"));

    if (!kcUser.isEmailVerified()
        || kcUser.email() == null
        || !identity.pendingEmail().equalsIgnoreCase(kcUser.email().strip())) {
      meterRegistry
          .counter("aspen.identity.email.changes", "stage", "confirm", "outcome", "failure")
          .increment();
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "New email is not verified in Keycloak yet");
    }

    UserIdentityResponse updated =
        transactionTemplate.execute(
            status -> {
              UserIdentityResponse applied =
                  userIdentityService.applyVerifiedEmailChange(
                      identity.id(), identity.pendingEmail());
              Instant now = Instant.now(clock);
              AccountOperation op =
                  accountOperationRepository.saveAndFlush(
                      AccountOperation.builder()
                          .userId(identity.id())
                          .operationType(OperationType.VERIFY_EMAIL_SYNC)
                          .targetSystem(TargetSystem.KEYCLOAK)
                          .status(OperationStatus.COMPLETED)
                          .attemptCount(1)
                          .idempotencyKey(
                              "confirm-email-change:" + identity.id() + ":" + UUID.randomUUID())
                          .correlationId(correlationId)
                          .createdAt(now)
                          .updatedAt(now)
                          .completedAt(now)
                          .build());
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
    return updated;
  }

  private void markOperationFailed(UUID operationId, KeycloakOperationException ex) {
    transactionTemplate.executeWithoutResult(
        status -> {
          AccountOperation op = accountOperationRepository.findById(operationId).orElse(null);
          if (op == null) {
            return;
          }
          Instant now = Instant.now(clock);
          op.setStatus(OperationStatus.FAILED);
          op.setUpdatedAt(now);
          op.setLastErrorCode(ex.getSafeCode());
          op.setLastErrorMessage(
              ex.getMessage() != null && ex.getMessage().length() > 500
                  ? ex.getMessage().substring(0, 500)
                  : ex.getMessage());
          op.setNextRetryAt(
              ex.isTransientError()
                  ? now.plusMillis(operationsProperties.retry().initialInterval())
                  : null);
          accountOperationRepository.saveAndFlush(op);
        });
  }
}

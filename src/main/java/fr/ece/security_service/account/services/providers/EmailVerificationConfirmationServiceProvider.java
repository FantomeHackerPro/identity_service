package fr.ece.security_service.account.services.providers;

import fr.ece.security_service.account.entities.AccountLifecycleHistory;
import fr.ece.security_service.account.entities.AccountOperation;
import fr.ece.security_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.security_service.account.repository.AccountOperationRepository;
import fr.ece.security_service.account.services.EmailVerificationConfirmationService;
import fr.ece.security_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.security_service.audit.services.AuditService;
import fr.ece.security_service.configs.exception.ApiException;
import fr.ece.security_service.configs.exception.ErrorCode;
import fr.ece.security_service.enums.AccountStatus;
import fr.ece.security_service.enums.AuditActorType;
import fr.ece.security_service.enums.OperationStatus;
import fr.ece.security_service.enums.OperationType;
import fr.ece.security_service.enums.TargetSystem;
import fr.ece.security_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.security_service.identity.services.UserIdentityService;
import fr.ece.security_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.security_service.keycloak.services.KeycloakAdminService;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Confirmation contrôlée à la demande (`DEC-OPEN-01`) : interroge Keycloak hors transaction SQL et
 * active l'identité ASPEN uniquement si {@code emailVerified == true}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationConfirmationServiceProvider
    implements EmailVerificationConfirmationService {

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  private final AccountOperationRepository accountOperationRepository;
  private final AuditService auditService;
  private final TransactionTemplate transactionTemplate;
  private final MeterRegistry meterRegistry;
  private final Clock clock;

  @Override
  public UserIdentityResponse confirmEmailVerification(
      UUID identityId, String actorSubject, String correlationId) {
    UserIdentityAccountView identity = userIdentityService.getAccountViewById(identityId);

    if (identity.status() == AccountStatus.ACTIVE && identity.emailVerified()) {
      return userIdentityService.getById(identityId);
    }
    if (identity.status() != AccountStatus.PENDING_VERIFICATION) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Cannot confirm email verification from status " + identity.status());
    }
    if (identity.keycloakUserId() == null || identity.keycloakUserId().isBlank()) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Identity is not linked to Keycloak");
    }

    KeycloakUserRepresentation keycloakUser =
        keycloakAdminService
            .findById(identity.keycloakUserId())
            .orElseThrow(
                () ->
                    new ApiException(
                        ErrorCode.DEPENDENCY_UNAVAILABLE, "Linked Keycloak user was not found"));

    if (!keycloakUser.isEmailVerified()) {
      meterRegistry
          .counter(
              "aspen.identity.lifecycle.transitions",
              "target_status",
              AccountStatus.ACTIVE.name(),
              "outcome",
              "failure")
          .increment();
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Email is not verified in Keycloak yet");
    }

    String actor = actorSubject != null && !actorSubject.isBlank() ? actorSubject : "SYSTEM";
    UserIdentityResponse activated =
        transactionTemplate.execute(
            status -> {
              Instant now = Instant.now(clock);
              UserIdentityResponse updated =
                  userIdentityService.activateAfterEmailVerification(identityId);
              accountLifecycleHistoryRepository.save(
                  AccountLifecycleHistory.builder()
                      .userId(identityId)
                      .previousStatus(AccountStatus.PENDING_VERIFICATION)
                      .newStatus(AccountStatus.ACTIVE)
                      .reason("Keycloak email verified")
                      .changedBy(actor)
                      .changedAt(now)
                      .correlationId(correlationId)
                      .build());
              accountOperationRepository.save(
                  AccountOperation.builder()
                      .userId(identityId)
                      .operationType(OperationType.VERIFY_EMAIL_SYNC)
                      .targetSystem(TargetSystem.KEYCLOAK)
                      .status(OperationStatus.COMPLETED)
                      .attemptCount(1)
                      .idempotencyKey("verify-email:" + identityId + ":" + UUID.randomUUID())
                      .correlationId(correlationId)
                      .createdAt(now)
                      .updatedAt(now)
                      .completedAt(now)
                      .build());
              auditService.recordSuccess(
                  new AuditRecordCommand(
                      actor,
                      AuditActorType.USER,
                      "EMAIL_VERIFICATION_CONFIRM",
                      "USER_IDENTITY",
                      identityId.toString(),
                      "Keycloak email verified",
                      Map.of(
                          "status",
                          AccountStatus.PENDING_VERIFICATION.name(),
                          "emailVerified",
                          false),
                      Map.of("status", AccountStatus.ACTIVE.name(), "emailVerified", true),
                      correlationId));
              return updated;
            });

    if (activated == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to activate identity");
    }
    meterRegistry
        .counter(
            "aspen.identity.lifecycle.transitions",
            "target_status",
            AccountStatus.ACTIVE.name(),
            "outcome",
            "success")
        .increment();
    log.info("Confirmed email verification and activated identityId={}", identityId);
    return activated;
  }
}

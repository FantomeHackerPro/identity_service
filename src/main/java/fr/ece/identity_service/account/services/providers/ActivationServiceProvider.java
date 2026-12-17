package fr.ece.identity_service.account.services.providers;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.ActivationService;
import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Renvoi sécurisé du lien d'activation d'un compte encore {@code PENDING_VERIFICATION} ({@code
 * ASP-ID-INC-07-013}). L'appel Keycloak est réalisé hors transaction SQL, l'état local étant
 * persisté dans une transaction courte distincte, conformément au modèle en 3 étapes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ActivationServiceProvider implements ActivationService {

  private static final List<String> ACTIVATION_ACTIONS = List.of("VERIFY_EMAIL", "UPDATE_PASSWORD");

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final AccountOperationRepository accountOperationRepository;
  private final AuditService auditService;
  private final TransactionTemplate transactionTemplate;
  private final AspenAccountProperties accountProperties;
  private final MeterRegistry meterRegistry;
  private final Clock clock;

  @Override
  public UserIdentityResponse resendActivation(
      UUID identityId, String actorSubject, String correlationId) {
    String actor = actorSubject != null && !actorSubject.isBlank() ? actorSubject : "SYSTEM";
    UserIdentityAccountView identity = userIdentityService.getAccountViewById(identityId);

    if (identity.status() != AccountStatus.PENDING_VERIFICATION) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Cannot resend activation from status " + identity.status());
    }
    if (identity.keycloakUserId() == null || identity.keycloakUserId().isBlank()) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Identity is not linked to Keycloak");
    }

    Instant now = Instant.now(clock);
    Duration cooldown = accountProperties.activationResendCooldown();
    Instant lastSent =
        cooldown == null || cooldown.isZero() || cooldown.isNegative()
            ? null
            : userIdentityService.getActivationLastSentAt(identityId).orElse(null);
    if (lastSent != null && now.isBefore(lastSent.plus(cooldown))) {
      meterRegistry
          .counter("aspen.identity.activation.resends", "outcome", "rate_limited")
          .increment();
      throw new ApiException(
          ErrorCode.RATE_LIMIT_EXCEEDED, "Activation link was sent too recently");
    }

    long lifespanSeconds = accountProperties.activationLinkValidity().toSeconds();
    try {
      keycloakAdminService.executeActionsEmail(
          identity.keycloakUserId(), ACTIVATION_ACTIONS, lifespanSeconds);
    } catch (KeycloakOperationException ex) {
      meterRegistry.counter("aspen.identity.activation.resends", "outcome", "failure").increment();
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              "ACTIVATION_RESEND",
              "USER_IDENTITY",
              identityId.toString(),
              ex.getMessage(),
              null,
              Map.of("errorCode", ex.getSafeCode()),
              correlationId));
      throw ex;
    }

    UserIdentityResponse updated =
        transactionTemplate.execute(
            status -> {
              UserIdentityResponse marked = userIdentityService.markActivationSent(identityId);
              AccountOperation op =
                  accountOperationRepository.save(
                      AccountOperation.builder()
                          .userId(identityId)
                          .operationType(OperationType.RESEND_ACTIVATION)
                          .targetSystem(TargetSystem.KEYCLOAK)
                          .targetStatus(AccountStatus.PENDING_VERIFICATION)
                          .status(OperationStatus.COMPLETED)
                          .attemptCount(1)
                          .idempotencyKey(
                              "resend-activation:" + identityId + ":" + UUID.randomUUID())
                          .correlationId(correlationId)
                          .createdAt(now)
                          .updatedAt(now)
                          .completedAt(now)
                          .build());
              auditService.recordSuccess(
                  new AuditRecordCommand(
                      actor,
                      AuditActorType.USER,
                      "ACTIVATION_RESEND",
                      "USER_IDENTITY",
                      identityId.toString(),
                      "Activation link resent",
                      Map.of("status", AccountStatus.PENDING_VERIFICATION.name()),
                      Map.of(
                          "status", AccountStatus.PENDING_VERIFICATION.name(),
                          "activationLastSentAt", now.toString(),
                          "validitySeconds", lifespanSeconds),
                      correlationId));
              return marked.withOperationId(op.getId());
            });

    if (updated == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to resend activation link");
    }
    meterRegistry.counter("aspen.identity.activation.resends", "outcome", "success").increment();
    log.info("Resent activation link for identityId={}", identityId);
    return updated;
  }
}

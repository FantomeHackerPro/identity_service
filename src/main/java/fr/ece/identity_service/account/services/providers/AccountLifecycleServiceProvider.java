package fr.ece.identity_service.account.services.providers;

import fr.ece.identity_service.account.entities.AccountLifecycleHistory;
import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.AccountLifecycleService;
import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.idempotency.IdempotencySupport;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.security.SessionLifecycleHook;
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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Implémentation de la machine à états du cycle de vie, sans appel réseau dans une transaction SQL.
 */
@Slf4j
@Service
public class AccountLifecycleServiceProvider implements AccountLifecycleService {

  private static final int MAX_REASON_LENGTH = 500;
  private static final int MAX_ERROR_MESSAGE_LENGTH = 500;

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final AccountOperationRepository accountOperationRepository;
  private final AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  private final AuditService auditService;
  private final TransactionTemplate transactionTemplate;
  private final AspenAccountProperties accountProperties;
  private final AspenOperationsProperties operationsProperties;
  private final MeterRegistry meterRegistry;
  private final ObjectProvider<SessionLifecycleHook> sessionLifecycleHookProvider;
  private final Clock clock;

  @Autowired
  public AccountLifecycleServiceProvider(
      UserIdentityService userIdentityService,
      KeycloakAdminService keycloakAdminService,
      AccountOperationRepository accountOperationRepository,
      AccountLifecycleHistoryRepository accountLifecycleHistoryRepository,
      AuditService auditService,
      TransactionTemplate transactionTemplate,
      AspenAccountProperties accountProperties,
      AspenOperationsProperties operationsProperties,
      MeterRegistry meterRegistry,
      ObjectProvider<SessionLifecycleHook> sessionLifecycleHookProvider,
      Clock clock) {
    this.userIdentityService = userIdentityService;
    this.keycloakAdminService = keycloakAdminService;
    this.accountOperationRepository = accountOperationRepository;
    this.accountLifecycleHistoryRepository = accountLifecycleHistoryRepository;
    this.auditService = auditService;
    this.transactionTemplate = transactionTemplate;
    this.accountProperties = accountProperties;
    this.operationsProperties = operationsProperties;
    this.meterRegistry = meterRegistry;
    this.sessionLifecycleHookProvider = sessionLifecycleHookProvider;
    this.clock = clock;
  }

  AccountLifecycleServiceProvider(
      UserIdentityService userIdentityService,
      KeycloakAdminService keycloakAdminService,
      AccountOperationRepository accountOperationRepository,
      AccountLifecycleHistoryRepository accountLifecycleHistoryRepository,
      AuditService auditService,
      TransactionTemplate transactionTemplate,
      AspenAccountProperties accountProperties,
      AspenOperationsProperties operationsProperties,
      Clock clock) {
    this(
        userIdentityService,
        keycloakAdminService,
        accountOperationRepository,
        accountLifecycleHistoryRepository,
        auditService,
        transactionTemplate,
        accountProperties,
        operationsProperties,
        new SimpleMeterRegistry(),
        null,
        clock);
  }

  @Override
  public UserIdentityResponse suspend(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId) {
    if (reason == null || reason.isBlank()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Suspension reason is required");
    }
    return executeTransition(
        identityId,
        AccountStatus.SUSPENDED,
        OperationType.DISABLE_KEYCLOAK,
        reason.strip(),
        idempotencyKeyHeader,
        actorSubject,
        correlationId);
  }

  @Override
  public UserIdentityResponse reactivate(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId) {
    String cleanReason =
        reason != null && !reason.isBlank() ? reason.strip() : "Administrative reactivation";
    return executeTransition(
        identityId,
        AccountStatus.ACTIVE,
        OperationType.ENABLE_KEYCLOAK,
        cleanReason,
        idempotencyKeyHeader,
        actorSubject,
        correlationId);
  }

  @Override
  public UserIdentityResponse disable(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId) {
    String cleanReason =
        reason != null && !reason.isBlank() ? reason.strip() : "Administrative disablement";
    return executeTransition(
        identityId,
        AccountStatus.DISABLED,
        OperationType.DISABLE_KEYCLOAK,
        cleanReason,
        idempotencyKeyHeader,
        actorSubject,
        correlationId);
  }

  @Override
  public UserIdentityResponse softDelete(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId) {
    String cleanReason =
        reason != null && !reason.isBlank() ? reason.strip() : "Administrative soft delete";
    return executeTransition(
        identityId,
        AccountStatus.DELETED,
        OperationType.DISABLE_KEYCLOAK,
        cleanReason,
        idempotencyKeyHeader,
        actorSubject,
        correlationId);
  }

  private UserIdentityResponse executeTransition(
      UUID identityId,
      AccountStatus targetStatus,
      OperationType operationType,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId) {
    String cleanReason = truncate(reason, MAX_REASON_LENGTH);
    String actor = actorSubject != null && !actorSubject.isBlank() ? actorSubject : "SYSTEM";
    String cleanKey = resolveIdempotencyKey(idempotencyKeyHeader);
    String requestHash = computeRequestHash(identityId, targetStatus, cleanReason);

    if (idempotencyKeyHeader != null && !idempotencyKeyHeader.isBlank()) {
      Optional<AccountOperation> existingOpt =
          accountOperationRepository.findByOperationTypeAndIdempotencyKey(operationType, cleanKey);
      if (existingOpt.isPresent()) {
        AccountOperation existing = existingOpt.get();
        if (existing.getRequestHash() != null && !existing.getRequestHash().equals(requestHash)) {
          throw new ApiException(
              ErrorCode.INVALID_STATE_TRANSITION,
              "Idempotency-Key already used with a different request payload");
        }
        if (existing.getStatus() == OperationStatus.COMPLETED) {
          return userIdentityService.getById(identityId).withOperationId(existing.getId());
        }
        if (existing.getStatus() == OperationStatus.PROCESSING) {
          throw new ApiException(
              ErrorCode.INVALID_STATE_TRANSITION, "Lifecycle operation is already in progress");
        }
      }
    }

    UserIdentityAccountView current = userIdentityService.getAccountViewById(identityId);
    Instant now = Instant.now(clock);
    validateTransition(current, targetStatus, now);

    AccountOperation operation =
        transactionTemplate.execute(
            status ->
                accountOperationRepository.saveAndFlush(
                    AccountOperation.builder()
                        .userId(identityId)
                        .operationType(operationType)
                        .targetSystem(TargetSystem.KEYCLOAK)
                        .targetStatus(targetStatus)
                        .status(OperationStatus.PROCESSING)
                        .attemptCount(1)
                        .idempotencyKey(cleanKey)
                        .requestHash(requestHash)
                        .correlationId(correlationId)
                        .createdAt(now)
                        .updatedAt(now)
                        .build()));

    if (operation == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to create lifecycle operation");
    }

    Instant deletedAtValue = targetStatus == AccountStatus.DELETED ? Instant.now(clock) : null;

    // Security-First (ASP-ID-INC-12-010, WP-ID-032) : pour toute transition restrictive
    // (non-ACTIVE), la restriction durable locale — statut du compte + historique — est
    // persistée AVANT les révocations distantes. Si l'appel Keycloak échoue ensuite, le
    // compte reste bloqué côté Identity (ActiveAccountChecker) et l'opération FAILED reste
    // rejouable ; la réactivation n'a pas de révocation et conserve l'ordre historique.
    final UserIdentityResponse preTransitioned;
    if (targetStatus == AccountStatus.ACTIVE) {
      preTransitioned = null;
    } else {
      preTransitioned =
          transactionTemplate.execute(
              status -> {
                Instant txNow = Instant.now(clock);
                UserIdentityResponse transitioned =
                    userIdentityService.applyLifecycleTransition(
                        identityId, targetStatus, deletedAtValue);
                accountLifecycleHistoryRepository.save(
                    AccountLifecycleHistory.builder()
                        .userId(identityId)
                        .previousStatus(current.status())
                        .newStatus(targetStatus)
                        .reason(cleanReason)
                        .changedBy(actor)
                        .changedAt(txNow)
                        .correlationId(correlationId)
                        .build());
                return transitioned;
              });
    }

    if (current.keycloakUserId() != null && !current.keycloakUserId().isBlank()) {
      try {
        if (targetStatus == AccountStatus.ACTIVE) {
          keycloakAdminService.setUserEnabled(current.keycloakUserId(), true);
        } else {
          keycloakAdminService.setUserEnabled(current.keycloakUserId(), false);
          keycloakAdminService.revokeSessions(current.keycloakUserId());
          notifySessionLifecycleHook(identityId, actor, true, correlationId, cleanReason);
        }
      } catch (KeycloakOperationException ex) {
        if (targetStatus != AccountStatus.ACTIVE) {
          notifySessionLifecycleHook(identityId, actor, false, correlationId, cleanReason);
        }
        markOperationFailed(operation.getId(), ex);
        auditService.recordFailure(
            new AuditRecordCommand(
                actor,
                AuditActorType.USER,
                auditActionFor(targetStatus),
                "USER_IDENTITY",
                identityId.toString(),
                cleanReason,
                Map.of("status", current.status().name()),
                Map.of("targetStatus", targetStatus.name(), "errorCode", ex.getSafeCode()),
                correlationId));
        meterRegistry
            .counter(
                "aspen.identity.lifecycle.transitions",
                "target_status",
                targetStatus.name(),
                "outcome",
                "failure")
            .increment();
        throw ex;
      }
    }

    UserIdentityResponse updated =
        transactionTemplate.execute(
            status -> {
              UserIdentityResponse transitioned =
                  preTransitioned != null
                      ? preTransitioned
                      : userIdentityService.applyLifecycleTransition(
                          identityId, targetStatus, deletedAtValue);
              if (preTransitioned == null) {
                Instant txNow = Instant.now(clock);
                accountLifecycleHistoryRepository.save(
                    AccountLifecycleHistory.builder()
                        .userId(identityId)
                        .previousStatus(current.status())
                        .newStatus(targetStatus)
                        .reason(cleanReason)
                        .changedBy(actor)
                        .changedAt(txNow)
                        .correlationId(correlationId)
                        .build());
              }
              Instant txNow = Instant.now(clock);
              AccountOperation op =
                  accountOperationRepository.findById(operation.getId()).orElseThrow();
              op.setStatus(OperationStatus.COMPLETED);
              op.setCompletedAt(txNow);
              op.setUpdatedAt(txNow);
              op.setNextRetryAt(null);
              op.setLastErrorCode(null);
              op.setLastErrorMessage(null);
              accountOperationRepository.saveAndFlush(op);
              auditService.recordSuccess(
                  new AuditRecordCommand(
                      actor,
                      AuditActorType.USER,
                      auditActionFor(targetStatus),
                      "USER_IDENTITY",
                      identityId.toString(),
                      cleanReason,
                      Map.of("status", current.status().name()),
                      Map.of("status", targetStatus.name()),
                      correlationId));
              return transitioned.withOperationId(op.getId());
            });

    if (updated == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to finalize lifecycle transition");
    }
    meterRegistry
        .counter(
            "aspen.identity.lifecycle.transitions",
            "target_status",
            targetStatus.name(),
            "outcome",
            "success")
        .increment();
    log.info(
        "Lifecycle transition identityId={} {} -> {} by actor={}",
        identityId,
        current.status(),
        targetStatus,
        actor);
    return updated;
  }

  void validateTransition(
      UserIdentityAccountView current, AccountStatus targetStatus, Instant now) {
    AccountStatus source = current.status();
    if (source == AccountStatus.ANONYMIZED) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Anonymized accounts cannot change status");
    }
    if (source == targetStatus) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Account is already in status " + targetStatus);
    }

    boolean allowed =
        switch (targetStatus) {
          case SUSPENDED -> source == AccountStatus.ACTIVE;
          case DISABLED ->
              source == AccountStatus.PENDING_VERIFICATION
                  || source == AccountStatus.ACTIVE
                  || source == AccountStatus.SUSPENDED;
          case DELETED ->
              source == AccountStatus.PENDING_VERIFICATION
                  || source == AccountStatus.ACTIVE
                  || source == AccountStatus.SUSPENDED
                  || source == AccountStatus.DISABLED;
          case ACTIVE -> {
            if (source == AccountStatus.DELETED && current.deletedAt() != null) {
              Instant graceLimit =
                  current.deletedAt().plus(accountProperties.deletionGracePeriod());
              if (now.isAfter(graceLimit)) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION, "Deletion grace period has expired");
              }
              yield true;
            }
            yield source == AccountStatus.SUSPENDED || source == AccountStatus.DISABLED;
          }
          case PENDING_VERIFICATION, ANONYMIZED -> false;
        };

    if (!allowed) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Invalid state transition from " + source + " to " + targetStatus);
    }
  }

  private void notifySessionLifecycleHook(
      UUID identityId, String actor, boolean success, String correlationId, String reason) {
    if (sessionLifecycleHookProvider == null) {
      return;
    }
    SessionLifecycleHook hook = sessionLifecycleHookProvider.getIfAvailable();
    if (hook != null) {
      try {
        hook.onGlobalSessionsRevoked(identityId, actor, success, correlationId, reason);
      } catch (RuntimeException ignored) {
        log.warn("SessionLifecycleHook failed for identityId={}", identityId);
      }
    }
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
          op.setLastErrorCode(truncate(ex.getSafeCode(), 100));
          op.setLastErrorMessage(truncate(ex.getMessage(), MAX_ERROR_MESSAGE_LENGTH));
          op.setNextRetryAt(
              ex.isTransientError()
                  ? now.plusMillis(operationsProperties.retry().initialInterval())
                  : null);
          accountOperationRepository.saveAndFlush(op);
        });
  }

  private static String resolveIdempotencyKey(String headerValue) {
    return IdempotencySupport.resolveKeyOrAuto(headerValue);
  }

  private static String computeRequestHash(
      UUID identityId, AccountStatus targetStatus, String reason) {
    String canonical =
        identityId + "|" + targetStatus.name() + "|" + (reason != null ? reason : "");
    return IdempotencySupport.sha256Hex(canonical);
  }

  private static String auditActionFor(AccountStatus targetStatus) {
    return switch (targetStatus) {
      case SUSPENDED -> "ACCOUNT_SUSPEND";
      case ACTIVE -> "ACCOUNT_REACTIVATE";
      case DISABLED -> "ACCOUNT_DISABLE";
      case DELETED -> "ACCOUNT_SOFT_DELETE";
      default -> "ACCOUNT_TRANSITION";
    };
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }
}

package fr.ece.identity_service.account.services.providers;

import fr.ece.identity_service.account.dtos.response.AccountOperationResponse;
import fr.ece.identity_service.account.entities.AccountLifecycleHistory;
import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.mapper.AccountOperationMapper;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.account.services.AccountOperationService;
import fr.ece.identity_service.account.services.ActivationService;
import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.idempotency.IdempotencySupport;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.AuditActorType;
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
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Orchestrateur du cycle de création, consultation et reprise verrouillée des opérations. */
@Slf4j
@Service
public class AccountOperationServiceProvider implements AccountOperationService {

  private static final int MAX_ERROR_MESSAGE_LENGTH = 500;
  private static final int DEFAULT_PAGE_SIZE = 20;
  static final int MAX_PAGE_SIZE = 100;
  private static final Set<String> ALLOWED_SORT_FIELDS =
      Set.of("createdAt", "updatedAt", "status", "operationType", "attemptCount");
  private static final List<String> ACTIVATION_ACTIONS = List.of("VERIFY_EMAIL", "UPDATE_PASSWORD");

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final ActivationService activationService;
  private final AccountOperationRepository accountOperationRepository;
  private final AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  private final AccountOperationMapper accountOperationMapper;
  private final AuditService auditService;
  private final TransactionTemplate transactionTemplate;
  private final AspenOperationsProperties operationsProperties;
  private final AspenAccountProperties accountProperties;
  private final MeterRegistry meterRegistry;
  private final Clock clock;
  private final java.util.concurrent.atomic.AtomicLong operationsBacklog =
      new java.util.concurrent.atomic.AtomicLong();

  @Autowired
  public AccountOperationServiceProvider(
      UserIdentityService userIdentityService,
      KeycloakAdminService keycloakAdminService,
      ActivationService activationService,
      AccountOperationRepository accountOperationRepository,
      AccountLifecycleHistoryRepository accountLifecycleHistoryRepository,
      AccountOperationMapper accountOperationMapper,
      AuditService auditService,
      TransactionTemplate transactionTemplate,
      AspenOperationsProperties operationsProperties,
      AspenAccountProperties accountProperties,
      MeterRegistry meterRegistry,
      Clock clock) {
    this.userIdentityService = userIdentityService;
    this.keycloakAdminService = keycloakAdminService;
    this.activationService = activationService;
    this.accountOperationRepository = accountOperationRepository;
    this.accountLifecycleHistoryRepository = accountLifecycleHistoryRepository;
    this.accountOperationMapper = accountOperationMapper;
    this.auditService = auditService;
    this.transactionTemplate = transactionTemplate;
    this.operationsProperties = operationsProperties;
    this.accountProperties = accountProperties;
    this.meterRegistry = meterRegistry;
    this.clock = clock;
    // ASP-ID-INC-09-016 / WP-ID-070 : jauge de backlog Outbox réelle.
    meterRegistry.gauge("aspen.operations.backlog", operationsBacklog);
  }

  AccountOperationServiceProvider(
      UserIdentityService userIdentityService,
      KeycloakAdminService keycloakAdminService,
      ActivationService activationService,
      AccountOperationRepository accountOperationRepository,
      AccountLifecycleHistoryRepository accountLifecycleHistoryRepository,
      AccountOperationMapper accountOperationMapper,
      AuditService auditService,
      TransactionTemplate transactionTemplate,
      AspenOperationsProperties operationsProperties,
      AspenAccountProperties accountProperties,
      Clock clock) {
    this(
        userIdentityService,
        keycloakAdminService,
        activationService,
        accountOperationRepository,
        accountLifecycleHistoryRepository,
        accountOperationMapper,
        auditService,
        transactionTemplate,
        operationsProperties,
        accountProperties,
        new SimpleMeterRegistry(),
        clock);
  }

  @Override
  public UserIdentityResponse createIdentityAndLinkKeycloak(
      UserIdentityCreateRequest request,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId) {
    String actor = actorSubject != null && !actorSubject.isBlank() ? actorSubject : "SYSTEM";
    if (request.accountType() != null && request.accountType() != AccountType.STANDARD) {
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              "IDENTITY_CREATE",
              "USER_IDENTITY",
              "unknown",
              "Privileged accountType cannot be supplied during identity creation",
              null,
              Map.of(
                  "email",
                  request.email().strip().toLowerCase(Locale.ROOT),
                  "accountType",
                  request.accountType().name()),
              correlationId));
      meterRegistry.counter("aspen.identity.creations", "outcome", "failure").increment();
      throw new ApiException(
          ErrorCode.PERMISSION_DENIED,
          "Privileged accountType cannot be supplied during identity creation");
    }

    String cleanKey = resolveIdempotencyKey(idempotencyKeyHeader);
    String requestHash = computeRequestHash(request);

    if (idempotencyKeyHeader != null && !idempotencyKeyHeader.isBlank()) {
      Optional<AccountOperation> existingOpt =
          accountOperationRepository.findByOperationTypeAndIdempotencyKey(
              OperationType.CREATE_IDENTITY, cleanKey);
      if (existingOpt.isPresent()) {
        return handleIdempotentReplay(existingOpt.get(), requestHash, actor, correlationId);
      }
    }

    // ASP-ID-INC-07-015 : une invitation visant un email déjà rattaché à une identité encore
    // PENDING_VERIFICATION ne crée pas de doublon — le lien d'activation est renvoyé à l'identité
    // existante (réauthentification requise côté Keycloak, cf. RG-ID-INC-07-011).
    String normalizedEmail = request.email().strip().toLowerCase(Locale.ROOT);
    Optional<UserIdentityAccountView> pendingExisting =
        userIdentityService.findAccountViewByNormalizedEmail(normalizedEmail);
    if (pendingExisting.isPresent()
        && pendingExisting.get().status() == AccountStatus.PENDING_VERIFICATION) {
      return activationService.resendActivation(pendingExisting.get().id(), actor, correlationId);
    }

    AccountOperation createdOp;
    try {
      createdOp =
          transactionTemplate.execute(
              status -> {
                Instant now = Instant.now(clock);
                UserIdentityResponse created = userIdentityService.create(request);
                accountLifecycleHistoryRepository.save(
                    AccountLifecycleHistory.builder()
                        .userId(created.id())
                        .previousStatus(null)
                        .newStatus(AccountStatus.PENDING_VERIFICATION)
                        .reason("Identity created")
                        .changedBy(actor)
                        .changedAt(now)
                        .correlationId(correlationId)
                        .build());
                return accountOperationRepository.saveAndFlush(
                    AccountOperation.builder()
                        .userId(created.id())
                        .operationType(OperationType.CREATE_IDENTITY)
                        .targetSystem(TargetSystem.KEYCLOAK)
                        .targetStatus(AccountStatus.PENDING_VERIFICATION)
                        .status(OperationStatus.PENDING)
                        .attemptCount(0)
                        .idempotencyKey(cleanKey)
                        .requestHash(requestHash)
                        .correlationId(correlationId)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
              });
    } catch (DataIntegrityViolationException ex) {
      Optional<AccountOperation> concurrent =
          accountOperationRepository.findByOperationTypeAndIdempotencyKey(
              OperationType.CREATE_IDENTITY, cleanKey);
      if (concurrent.isPresent()) {
        return handleIdempotentReplay(concurrent.get(), requestHash, actor, correlationId);
      }
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              "IDENTITY_CREATE",
              "USER_IDENTITY",
              "unknown",
              "Email already exists",
              null,
              Map.of("email", request.email().strip().toLowerCase(Locale.ROOT)),
              correlationId));
      meterRegistry.counter("aspen.identity.creations", "outcome", "failure").increment();
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists", ex);
    } catch (ApiException ex) {
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              "IDENTITY_CREATE",
              "USER_IDENTITY",
              "unknown",
              ex.getMessage(),
              null,
              Map.of("email", request.email().strip().toLowerCase(Locale.ROOT)),
              correlationId));
      meterRegistry.counter("aspen.identity.creations", "outcome", "failure").increment();
      throw ex;
    }

    if (createdOp == null) {
      throw new ApiException(
          ErrorCode.INTERNAL_ERROR, "Failed to initialize identity creation operation");
    }

    return executeKeycloakLinkStep(
        createdOp.getId(), createdOp.getUserId(), actor, correlationId, "IDENTITY_CREATE");
  }

  @Override
  public UserIdentityResponse retryCreateIdentityOperation(UUID operationId) {
    ClaimedOperation claimed =
        claimRetryOperation(operationId, Set.of(OperationType.CREATE_IDENTITY));
    return executeKeycloakLinkStep(
        claimed.operationId(),
        claimed.userId(),
        "SYSTEM",
        claimed.correlationId(),
        "OPERATION_RETRY");
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<AccountOperationResponse> searchOperations(
      OperationStatus status,
      OperationType operationType,
      Instant from,
      Instant to,
      int page,
      int size,
      String sortParam) {
    int safePage = Math.max(0, page);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    Sort sort = parseSort(sortParam);

    Specification<AccountOperation> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (operationType != null) {
            predicates.add(cb.equal(root.get("operationType"), operationType));
          }
          if (from != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
          }
          if (to != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Page<AccountOperationResponse> result =
        accountOperationRepository
            .findAll(spec, PageRequest.of(safePage, safeSize, sort))
            .map(accountOperationMapper::toResponse);
    return PageResponse.from(result);
  }

  @Override
  public AccountOperationResponse retryOperation(
      UUID operationId, String actorSubject, String correlationId) {
    String actor = actorSubject != null && !actorSubject.isBlank() ? actorSubject : "SYSTEM";
    ClaimedOperation claimed =
        claimRetryOperation(
            operationId,
            Set.of(
                OperationType.CREATE_IDENTITY,
                OperationType.DISABLE_KEYCLOAK,
                OperationType.ENABLE_KEYCLOAK,
                OperationType.REVOKE_SESSIONS));

    try {
      dispatchClaimedOperation(claimed, actor, correlationId);
      meterRegistry
          .counter(
              "aspen.account.operations.retries",
              "operation_type",
              claimed.operationType().name(),
              "outcome",
              "success")
          .increment();
    } catch (RuntimeException ex) {
      meterRegistry
          .counter(
              "aspen.account.operations.retries",
              "operation_type",
              claimed.operationType().name(),
              "outcome",
              "failure")
          .increment();
      throw ex;
    }

    AccountOperation updated =
        accountOperationRepository
            .findById(operationId)
            .orElseThrow(
                () ->
                    new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Account operation not found"));
    return accountOperationMapper.toResponse(updated);
  }

  private ClaimedOperation claimRetryOperation(
      UUID operationId, Set<OperationType> supportedTypes) {
    ClaimedOperation claimed =
        transactionTemplate.execute(
            status -> {
              Optional<AccountOperation> lockedOpt =
                  accountOperationRepository.findByIdForUpdateSkipLocked(operationId);
              if (lockedOpt.isEmpty()) {
                if (accountOperationRepository.existsById(operationId)) {
                  throw new ApiException(
                      ErrorCode.INVALID_STATE_TRANSITION,
                      "Account operation is currently locked or in progress");
                }
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Account operation not found");
              }

              AccountOperation operation = lockedOpt.get();
              if (!supportedTypes.contains(operation.getOperationType())) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Unsupported retry operation type: " + operation.getOperationType());
              }
              if (operation.getStatus() != OperationStatus.FAILED
                  || operation.getNextRetryAt() == null) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION, "Account operation is not retryable");
              }
              if (operation.getAttemptCount() >= operationsProperties.retry().maxAttempts()) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Maximum retry attempts reached for operation");
              }

              operation.setStatus(OperationStatus.PROCESSING);
              operation.setAttemptCount(operation.getAttemptCount() + 1);
              operation.setUpdatedAt(Instant.now(clock));
              accountOperationRepository.saveAndFlush(operation);
              return new ClaimedOperation(
                  operation.getId(),
                  operation.getUserId(),
                  operation.getOperationType(),
                  operation.getTargetStatus(),
                  operation.getAttemptCount(),
                  operation.getCorrelationId());
            });

    if (claimed == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to claim operation for retry");
    }
    return claimed;
  }

  /** Dispatch mutualisé retry manuel / worker Outbox par type d'opération. */
  private void dispatchClaimedOperation(
      ClaimedOperation claimed, String actor, String correlationId) {
    if (claimed.operationType() == OperationType.CREATE_IDENTITY) {
      executeKeycloakLinkStep(
          claimed.operationId(), claimed.userId(), actor, correlationId, "OPERATION_RETRY");
    } else {
      executeLifecycleOperationRetry(claimed, actor, correlationId);
    }
  }

  private void executeLifecycleOperationRetry(
      ClaimedOperation claimed, String actor, String correlationId) {
    UserIdentityAccountView identity = userIdentityService.getAccountViewById(claimed.userId());
    if (identity.keycloakUserId() != null && !identity.keycloakUserId().isBlank()) {
      try {
        if (claimed.operationType() == OperationType.ENABLE_KEYCLOAK) {
          keycloakAdminService.setUserEnabled(identity.keycloakUserId(), true);
        } else if (claimed.operationType() == OperationType.DISABLE_KEYCLOAK) {
          keycloakAdminService.setUserEnabled(identity.keycloakUserId(), false);
          keycloakAdminService.revokeSessions(identity.keycloakUserId());
        } else if (claimed.operationType() == OperationType.REVOKE_SESSIONS) {
          keycloakAdminService.revokeSessions(identity.keycloakUserId());
        }
      } catch (KeycloakOperationException ex) {
        markOperationFailed(
            claimed.operationId(),
            claimed.attemptCount(),
            ex.isTransientError(),
            ex.getSafeCode(),
            ex.getMessage());
        auditService.recordFailure(
            new AuditRecordCommand(
                actor,
                AuditActorType.USER,
                "OPERATION_RETRY",
                "ACCOUNT_OPERATION",
                claimed.operationId().toString(),
                ex.getMessage(),
                null,
                Map.of(
                    "operationType", claimed.operationType().name(), "errorCode", ex.getSafeCode()),
                correlationId));
        throw ex;
      }
    }

    transactionTemplate.executeWithoutResult(
        status -> {
          Instant now = Instant.now(clock);
          if (claimed.targetStatus() != null && claimed.targetStatus() != identity.status()) {
            Instant deletedAt = claimed.targetStatus() == AccountStatus.DELETED ? now : null;
            userIdentityService.applyLifecycleTransition(
                claimed.userId(), claimed.targetStatus(), deletedAt);
            accountLifecycleHistoryRepository.save(
                AccountLifecycleHistory.builder()
                    .userId(claimed.userId())
                    .previousStatus(identity.status())
                    .newStatus(claimed.targetStatus())
                    .reason("Operation retry completed")
                    .changedBy(actor)
                    .changedAt(now)
                    .correlationId(correlationId)
                    .build());
          }
          AccountOperation op =
              accountOperationRepository.findById(claimed.operationId()).orElseThrow();
          op.setStatus(OperationStatus.COMPLETED);
          op.setCompletedAt(now);
          op.setUpdatedAt(now);
          op.setNextRetryAt(null);
          op.setLastErrorCode(null);
          op.setLastErrorMessage(null);
          accountOperationRepository.saveAndFlush(op);

          auditService.recordSuccess(
              new AuditRecordCommand(
                  actor,
                  AuditActorType.USER,
                  "OPERATION_RETRY",
                  "ACCOUNT_OPERATION",
                  claimed.operationId().toString(),
                  "Operation retried successfully",
                  Map.of("status", OperationStatus.FAILED.name()),
                  Map.of(
                      "status",
                      OperationStatus.COMPLETED.name(),
                      "operationType",
                      claimed.operationType().name(),
                      "attemptCount",
                      claimed.attemptCount()),
                  correlationId));
        });
  }

  private UserIdentityResponse handleIdempotentReplay(
      AccountOperation existing, String requestHash, String actor, String correlationId) {
    if (existing.getRequestHash() != null && !existing.getRequestHash().equals(requestHash)) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Idempotency-Key already used with a different request payload");
    }
    if (existing.getStatus() == OperationStatus.COMPLETED) {
      return userIdentityService.getById(existing.getUserId()).withOperationId(existing.getId());
    }
    if (existing.getStatus() == OperationStatus.PROCESSING) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Identity creation operation is in progress");
    }
    if (existing.getStatus() == OperationStatus.CANCELLED
        || (existing.getStatus() == OperationStatus.FAILED && existing.getNextRetryAt() == null)) {
      if ("EMAIL_ALREADY_EXISTS".equals(existing.getLastErrorCode())) {
        throw new ApiException(
            ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists in identity provider");
      }
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Identity creation operation cannot be replayed");
    }

    if (existing.getAttemptCount() >= operationsProperties.retry().maxAttempts()) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Maximum retry attempts reached for operation");
    }

    return executeKeycloakLinkStep(
        existing.getId(), existing.getUserId(), actor, correlationId, "IDENTITY_CREATE");
  }

  private UserIdentityResponse executeKeycloakLinkStep(
      UUID operationId, UUID identityId, String actor, String correlationId, String auditAction) {
    AccountOperation processingOp =
        transactionTemplate.execute(
            status -> {
              AccountOperation op =
                  accountOperationRepository
                      .findById(operationId)
                      .orElseThrow(
                          () ->
                              new ApiException(
                                  ErrorCode.RESOURCE_NOT_FOUND, "Account operation not found"));
              if ("OPERATION_RETRY".equals(auditAction)
                  && op.getStatus() == OperationStatus.PROCESSING) {
                return op;
              }
              op.setStatus(OperationStatus.PROCESSING);
              op.setAttemptCount(op.getAttemptCount() + 1);
              op.setUpdatedAt(Instant.now(clock));
              return accountOperationRepository.saveAndFlush(op);
            });

    if (processingOp == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to update operation state");
    }

    UserIdentityAccountView identity = userIdentityService.getAccountViewById(identityId);
    if (identity.keycloakUserId() != null && !identity.keycloakUserId().isBlank()) {
      return completeOperationInShortTx(
          operationId, identityId, identity.keycloakUserId(), actor, correlationId, auditAction);
    }

    String resolvedKeycloakUserId;
    try {
      resolvedKeycloakUserId = resolveOrCreateKeycloakUser(identity);
      keycloakAdminService.executeActionsEmail(
          resolvedKeycloakUserId,
          ACTIVATION_ACTIONS,
          accountProperties.activationLinkValidity().toSeconds());
    } catch (KeycloakOperationException ex) {
      markOperationFailed(
          operationId,
          processingOp.getAttemptCount(),
          ex.isTransientError(),
          ex.getSafeCode(),
          ex.getMessage());
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              auditAction,
              "USER_IDENTITY",
              identityId.toString(),
              ex.getMessage(),
              null,
              Map.of("errorCode", ex.getSafeCode()),
              correlationId));
      if ("IDENTITY_CREATE".equals(auditAction)) {
        meterRegistry.counter("aspen.identity.creations", "outcome", "failure").increment();
      }
      throw ex;
    } catch (ApiException ex) {
      markOperationFailed(
          operationId,
          processingOp.getAttemptCount(),
          false,
          ex.getErrorCode().name(),
          ex.getMessage());
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              auditAction,
              "USER_IDENTITY",
              identityId.toString(),
              ex.getMessage(),
              null,
              Map.of("errorCode", ex.getErrorCode().name()),
              correlationId));
      if ("IDENTITY_CREATE".equals(auditAction)) {
        meterRegistry.counter("aspen.identity.creations", "outcome", "failure").increment();
      }
      throw ex;
    }

    try {
      return completeOperationInShortTx(
          operationId, identityId, resolvedKeycloakUserId, actor, correlationId, auditAction);
    } catch (RuntimeException ex) {
      log.error(
          "Local persistence failed after Keycloak provisioning for operationId={} identityId={}",
          operationId,
          identityId,
          ex);
      markOperationFailedSafely(
          operationId,
          processingOp.getAttemptCount(),
          true,
          "LOCAL_PERSISTENCE_ERROR",
          "Failed to persist Keycloak link locally");
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              AuditActorType.USER,
              auditAction,
              "USER_IDENTITY",
              identityId.toString(),
              "Failed to persist Keycloak link locally",
              null,
              Map.of("errorCode", "LOCAL_PERSISTENCE_ERROR"),
              correlationId));
      throw ex;
    }
  }

  private String resolveOrCreateKeycloakUser(UserIdentityAccountView identity) {
    Optional<KeycloakUserRepresentation> existingByAspenId =
        keycloakAdminService.findByAspenIdentityId(identity.id());
    if (existingByAspenId.isPresent()) {
      return existingByAspenId.get().id();
    }

    try {
      return keycloakAdminService.createUser(
          new KeycloakCreateUserRequest(
              identity.id(),
              identity.username(),
              identity.email(),
              identity.firstName(),
              identity.lastName()));
    } catch (KeycloakOperationException conflictEx) {
      if (conflictEx.getErrorCode() != ErrorCode.EMAIL_ALREADY_EXISTS) {
        throw conflictEx;
      }
      Optional<KeycloakUserRepresentation> byEmail =
          keycloakAdminService.findByEmail(identity.email());
      if (byEmail.isPresent()
          && byEmail.get().aspenIdentityId().map(identity.id().toString()::equals).orElse(false)) {
        return byEmail.get().id();
      }
      throw new ApiException(
          ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists in identity provider", conflictEx);
    }
  }

  private UserIdentityResponse completeOperationInShortTx(
      UUID operationId,
      UUID identityId,
      String keycloakUserId,
      String actor,
      String correlationId,
      String auditAction) {
    UserIdentityResponse response =
        transactionTemplate.execute(
            status -> {
              UserIdentityResponse linked =
                  userIdentityService.linkKeycloakUserId(identityId, keycloakUserId);
              AccountOperation op =
                  accountOperationRepository
                      .findById(operationId)
                      .orElseThrow(
                          () ->
                              new ApiException(
                                  ErrorCode.RESOURCE_NOT_FOUND, "Account operation not found"));
              Instant now = Instant.now(clock);
              op.setStatus(OperationStatus.COMPLETED);
              op.setCompletedAt(now);
              op.setUpdatedAt(now);
              op.setNextRetryAt(null);
              op.setLastErrorCode(null);
              op.setLastErrorMessage(null);
              accountOperationRepository.saveAndFlush(op);

              auditService.recordSuccess(
                  new AuditRecordCommand(
                      actor,
                      AuditActorType.USER,
                      auditAction,
                      "USER_IDENTITY",
                      identityId.toString(),
                      "Identity created and linked to Keycloak",
                      null,
                      Map.of(
                          "id",
                          linked.id().toString(),
                          "email",
                          linked.email(),
                          "status",
                          linked.status().name(),
                          "accountType",
                          linked.accountType().name()),
                      correlationId));
              return linked.withOperationId(op.getId());
            });
    if (response == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to finalize account operation");
    }
    if ("IDENTITY_CREATE".equals(auditAction)) {
      meterRegistry.counter("aspen.identity.creations", "outcome", "success").increment();
    }
    return response;
  }

  private void markOperationFailed(
      UUID operationId,
      int attemptCount,
      boolean retryable,
      String errorCode,
      String errorMessage) {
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
          op.setNextRetryAt(retryable ? computeNextRetryAt(now, attemptCount) : null);
          accountOperationRepository.saveAndFlush(op);
        });
  }

  private void markOperationFailedSafely(
      UUID operationId,
      int attemptCount,
      boolean retryable,
      String errorCode,
      String errorMessage) {
    try {
      markOperationFailed(operationId, attemptCount, retryable, errorCode, errorMessage);
    } catch (RuntimeException ignored) {
      log.warn("Could not record FAILED status for operationId={}", operationId);
    }
  }

  private Instant computeNextRetryAt(Instant now, int attemptCount) {
    if (attemptCount >= operationsProperties.retry().maxAttempts()) {
      return null;
    }
    return now.plusMillis(Math.max(100L, computeBackoffDelayMs(attemptCount)));
  }

  /**
   * Backoff exponentiel borné avec jitter aléatoire ({@code ASP-ID-INC-09-009}) : {@code
   * initialInterval * multiplier^(attempt-1) * (1 ± jitterRatio)}. Extracted package-private pour
   * les tests.
   */
  long computeBackoffDelayMs(int attemptCount) {
    AspenOperationsProperties.RetryProperties retry = operationsProperties.retry();
    double factor = Math.pow(retry.multiplier(), Math.max(0, attemptCount - 1));
    double baseDelay = retry.initialInterval() * factor;
    double jitter = (ThreadLocalRandom.current().nextDouble() * 2.0 - 1.0) * retry.jitterRatio();
    return Math.round(baseDelay * (1.0 + jitter));
  }

  @Override
  public UUID startExternalOperation(
      UUID userId,
      OperationType operationType,
      TargetSystem targetSystem,
      String idempotencyKey,
      String requestHash,
      String correlationId) {
    String cleanKey = resolveIdempotencyKey(idempotencyKey);
    Instant now = Instant.now(clock);
    try {
      return transactionTemplate.execute(
          status -> {
            // Déduplication sous verrou (ASP-ID-INC-09-011) : un démarrage concurrent sur la
            // même (operation_type, idempotency_key) ne peut ni doubler l'exécution distante
            // ni être réclamé deux fois.
            Optional<AccountOperation> existingOpt =
                accountOperationRepository.findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked(
                    operationType.name(), cleanKey);
            if (existingOpt.isPresent()) {
              AccountOperation existing = existingOpt.get();
              if (existing.getStatus() == OperationStatus.COMPLETED) {
                return existing.getId();
              }
              if (existing.getStatus() == OperationStatus.PROCESSING) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION, "Operation is already being processed");
              }
              if (existing.getStatus() == OperationStatus.CANCELLED) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION, "Operation was cancelled");
              }
              existing.setStatus(OperationStatus.PROCESSING);
              existing.setAttemptCount(existing.getAttemptCount() + 1);
              existing.setUpdatedAt(now);
              existing.setCorrelationId(correlationId);
              return accountOperationRepository.save(existing).getId();
            }
            AccountOperation created =
                accountOperationRepository.save(
                    AccountOperation.builder()
                        .userId(userId)
                        .operationType(operationType)
                        .targetSystem(targetSystem)
                        .status(OperationStatus.PROCESSING)
                        .attemptCount(1)
                        .idempotencyKey(cleanKey)
                        .requestHash(requestHash)
                        .correlationId(correlationId)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
            return created.getId();
          });
    } catch (DataIntegrityViolationException race) {
      // Insert concurrent perdu sur uq_account_operation_type_idempotency : relire et rejouer
      // la règle de déduplication sur la ligne gagnante.
      return transactionTemplate.execute(
          status -> {
            AccountOperation existing =
                accountOperationRepository
                    .findByOperationTypeAndIdempotencyKey(operationType, cleanKey)
                    .orElseThrow(
                        () ->
                            new ApiException(
                                ErrorCode.INTERNAL_ERROR,
                                "Failed to resolve concurrent operation"));
            if (existing.getStatus() == OperationStatus.COMPLETED) {
              return existing.getId();
            }
            if (existing.getStatus() == OperationStatus.PROCESSING) {
              throw new ApiException(
                  ErrorCode.INVALID_STATE_TRANSITION, "Operation is already being processed");
            }
            existing.setStatus(OperationStatus.PROCESSING);
            existing.setAttemptCount(existing.getAttemptCount() + 1);
            existing.setUpdatedAt(Instant.now(clock));
            existing.setCorrelationId(correlationId);
            return accountOperationRepository.save(existing).getId();
          });
    }
  }

  @Override
  public void completeExternalOperation(UUID operationId) {
    if (operationId == null) {
      return;
    }
    Instant now = Instant.now(clock);
    transactionTemplate.executeWithoutResult(
        status ->
            accountOperationRepository
                .findById(operationId)
                .ifPresent(
                    op -> {
                      op.setStatus(OperationStatus.COMPLETED);
                      op.setLastErrorCode(null);
                      op.setLastErrorMessage(null);
                      op.setNextRetryAt(null);
                      op.setCompletedAt(now);
                      op.setUpdatedAt(now);
                      accountOperationRepository.save(op);
                    }));
  }

  @Override
  public void failExternalOperation(
      UUID operationId, String errorCode, String errorMessage, boolean retryable) {
    if (operationId == null) {
      return;
    }
    Instant now = Instant.now(clock);
    transactionTemplate.executeWithoutResult(
        status ->
            accountOperationRepository
                .findById(operationId)
                .ifPresent(
                    op -> {
                      op.setStatus(OperationStatus.FAILED);
                      op.setLastErrorCode(truncate(errorCode, 100));
                      op.setLastErrorMessage(truncate(errorMessage, MAX_ERROR_MESSAGE_LENGTH));
                      op.setNextRetryAt(
                          retryable ? computeNextRetryAt(now, op.getAttemptCount()) : null);
                      op.setUpdatedAt(now);
                      accountOperationRepository.save(op);
                    }));
  }

  private static final int MAX_CLAIM_BATCH_SIZE = 100;

  @Override
  public List<AccountOperation> claimDueOperations(Instant now, int limit) {
    int safeLimit = limit <= 0 ? 1 : Math.min(limit, MAX_CLAIM_BATCH_SIZE);
    Instant effectiveNow = now != null ? now : Instant.now(clock);
    return transactionTemplate.execute(
        status -> {
          List<AccountOperation> due =
              accountOperationRepository.findDueFailedOperationsForUpdateSkipLocked(
                  effectiveNow, safeLimit);
          for (AccountOperation op : due) {
            op.setStatus(OperationStatus.PROCESSING);
            op.setAttemptCount(op.getAttemptCount() + 1);
            op.setUpdatedAt(effectiveNow);
            op.setNextRetryAt(null);
          }
          return accountOperationRepository.saveAll(due);
        });
  }

  /**
   * Worker Outbox planifié ({@code ASP-ID-INC-09-006/007/008}, {@code WP-ID-029}) : récupère les
   * opérations {@code PROCESSING} abandonnées au-delà de la lease puis draine le lot d'opérations
   * {@code FAILED} échues. Chaque opération est exécutée isolément — un échec unitaire est
   * journalisé sans interrompre le lot.
   */
  @Scheduled(fixedDelayString = "${aspen.operations.worker.fixed-delay:PT15S}")
  public void processDueOperations() {
    AspenOperationsProperties.WorkerProperties worker = operationsProperties.worker();
    if (worker == null || !worker.enabled()) {
      return;
    }
    Instant now = Instant.now(clock);
    try {
      operationsBacklog.set(accountOperationRepository.countDueFailedOperations(now));
    } catch (RuntimeException ex) {
      log.warn("Failed to measure account operations backlog", ex);
    }
    try {
      int recovered = recoverStaleProcessingOperations(now);
      if (recovered > 0) {
        log.warn("Recovered {} abandoned PROCESSING account operations", recovered);
      }
    } catch (RuntimeException ex) {
      log.error("Stale PROCESSING recovery failed", ex);
    }
    List<AccountOperation> due;
    try {
      due = claimDueOperations(now, worker.batchSize());
    } catch (RuntimeException ex) {
      log.error("Failed to claim due account operations", ex);
      return;
    }
    for (AccountOperation op : due) {
      try {
        dispatchClaimedOperation(
            toClaimed(op),
            "SYSTEM",
            op.getCorrelationId() != null ? op.getCorrelationId() : "worker");
        meterRegistry
            .counter(
                "aspen.account.operations.worker",
                "operation_type",
                op.getOperationType().name(),
                "outcome",
                "success")
            .increment();
      } catch (RuntimeException ex) {
        meterRegistry
            .counter(
                "aspen.account.operations.worker",
                "operation_type",
                op.getOperationType().name(),
                "outcome",
                "failure")
            .increment();
        log.warn(
            "Worker failed to process account operation id={} type={}",
            op.getId(),
            op.getOperationType(),
            ex);
      }
    }
  }

  /**
   * Récupère les opérations bloquées en {@code PROCESSING} depuis plus que la lease configurée :
   * retour en {@code FAILED} avec backoff borné (ou échec définitif si les tentatives sont
   * épuisées) — point d'entrée de la « récupération des opérations abandonnées » ({@code
   * ASP-ID-INC-09-008}).
   */
  int recoverStaleProcessingOperations(Instant now) {
    Instant staleBefore = now.minus(operationsProperties.worker().staleProcessingTimeout());
    return transactionTemplate.execute(
        status -> {
          List<AccountOperation> stale =
              accountOperationRepository.findStaleProcessingOperationsForUpdateSkipLocked(
                  staleBefore, MAX_CLAIM_BATCH_SIZE);
          for (AccountOperation op : stale) {
            boolean retryable = op.getAttemptCount() < operationsProperties.retry().maxAttempts();
            op.setStatus(OperationStatus.FAILED);
            op.setNextRetryAt(
                retryable
                    ? now.plusMillis(Math.max(100L, computeBackoffDelayMs(op.getAttemptCount())))
                    : null);
            op.setLastErrorCode("LEASE_EXPIRED");
            op.setLastErrorMessage(
                "Operation abandoned in PROCESSING beyond worker lease; recovered for retry");
            op.setUpdatedAt(now);
          }
          return accountOperationRepository.saveAll(stale).size();
        });
  }

  private static final long OPERATION_PURGE_LOCK_KEY = 700_005L;

  /**
   * Purge planifiée des opérations Outbox terminales ({@code ASP-ID-INC-09-015}, {@code WP-ID-069})
   * : {@code COMPLETED}/{@code CANCELLED} plus vieilles que {@code
   * aspen.operations.retention.completed-retention} (défaut {@code P180D}), par lot borné sous
   * verrou consultatif — les {@code FAILED}/{@code PENDING}/{@code PROCESSING} sont conservées.
   */
  @Scheduled(cron = "${aspen.operations.retention.purge-cron:0 30 3 * * *}")
  public void purgeExpiredOperations() {
    AspenOperationsProperties.RetentionProperties retention = operationsProperties.retention();
    Instant cutoff = Instant.now(clock).minus(retention.completedRetention());
    Integer deleted =
        transactionTemplate.execute(
            status -> {
              Boolean acquired =
                  accountOperationRepository.tryAdvisoryXactLock(OPERATION_PURGE_LOCK_KEY);
              if (!Boolean.TRUE.equals(acquired)) {
                return 0;
              }
              return accountOperationRepository.deleteTerminalOperationsOlderThan(
                  cutoff, retention.purgeBatchSize());
            });
    if (deleted != null && deleted > 0) {
      meterRegistry
          .counter("aspen.operations.purged", "table", "account_operation")
          .increment(deleted);
      log.info("Purged {} terminal account operations older than {}", deleted, cutoff);
    }
  }

  private static ClaimedOperation toClaimed(AccountOperation op) {
    return new ClaimedOperation(
        op.getId(),
        op.getUserId(),
        op.getOperationType(),
        op.getTargetStatus(),
        op.getAttemptCount(),
        op.getCorrelationId());
  }

  private Sort parseSort(String sortParam) {
    if (sortParam == null || sortParam.isBlank()) {
      return Sort.by(Sort.Direction.DESC, "createdAt");
    }
    String[] parts = sortParam.split(",");
    String field = parts[0].strip();
    if (!ALLOWED_SORT_FIELDS.contains(field)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported sort field: " + field);
    }
    Sort.Direction direction = Sort.Direction.DESC;
    if (parts.length > 1 && !parts[1].isBlank()) {
      String rawDir = parts[1].strip().toUpperCase(Locale.ROOT);
      if ("ASC".equals(rawDir)) {
        direction = Sort.Direction.ASC;
      } else if ("DESC".equals(rawDir)) {
        direction = Sort.Direction.DESC;
      } else {
        throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported sort direction");
      }
    }
    return Sort.by(direction, field);
  }

  private static String resolveIdempotencyKey(String headerValue) {
    return IdempotencySupport.resolveKeyOrAuto(headerValue);
  }

  private static String computeRequestHash(UserIdentityCreateRequest request) {
    String canonical =
        String.join(
            "|",
            request.email().strip().toLowerCase(Locale.ROOT),
            (request.username() == null ? "" : request.username().strip().toLowerCase(Locale.ROOT)),
            request.firstName().strip(),
            request.lastName().strip(),
            request.phoneNumber() == null ? "" : request.phoneNumber().strip(),
            (request.accountType() != null ? request.accountType() : AccountType.STANDARD).name());
    return IdempotencySupport.sha256Hex(canonical);
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }

  private record ClaimedOperation(
      UUID operationId,
      UUID userId,
      OperationType operationType,
      AccountStatus targetStatus,
      int attemptCount,
      String correlationId) {}
}

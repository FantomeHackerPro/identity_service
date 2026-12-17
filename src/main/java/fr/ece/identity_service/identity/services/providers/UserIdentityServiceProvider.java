package fr.ece.identity_service.identity.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.identity.ContactNormalizer;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.configs.properties.AspenUsernameProperties;
import fr.ece.identity_service.configs.security.ActiveAccountChecker;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.KeycloakSyncStatus;
import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.mapper.UserIdentityMapper;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Implémentation métier du module {@code identity}. */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserIdentityServiceProvider implements UserIdentityService, ActiveAccountChecker {

  static final int DEFAULT_PAGE_SIZE = 20;
  static final int MAX_PAGE_SIZE = 100;
  private static final Set<String> ALLOWED_SORT_FIELDS =
      Set.of("createdAt", "updatedAt", "email", "status", "firstName", "lastName");

  private final UserIdentityRepository userIdentityRepository;
  private final UserIdentityMapper userIdentityMapper;
  private final AuditService auditService;
  private final Clock clock;
  private final AspenUsernameProperties usernameProperties;
  private final KeycloakAdminService keycloakAdminService;
  private final TransactionTemplate transactionTemplate;
  private final MeterRegistry meterRegistry;
  private final AspenAccountProperties accountProperties;

  @Override
  @Transactional
  public UserIdentityResponse create(UserIdentityCreateRequest request) {
    if (request.accountType() != null && request.accountType() != AccountType.STANDARD) {
      throw new ApiException(
          ErrorCode.PERMISSION_DENIED,
          "Privileged accountType cannot be supplied during identity creation");
    }
    String normalizedEmail = ContactNormalizer.normalizeEmail(request.email());
    if (userIdentityRepository.existsByEmail(normalizedEmail)) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists");
    }

    String username = resolveUsername(request.username(), normalizedEmail);

    Instant now = Instant.now(clock);
    UserIdentity entity = userIdentityMapper.toEntity(request);
    entity.setEmail(normalizedEmail);
    entity.setUsername(username);
    entity.setEmailVerified(false);
    entity.setFirstName(ContactNormalizer.normalizePersonName(request.firstName()));
    entity.setLastName(ContactNormalizer.normalizePersonName(request.lastName()));
    entity.setPhoneNumber(ContactNormalizer.normalizePhone(request.phoneNumber()));
    entity.setStatus(AccountStatus.PENDING_VERIFICATION);
    entity.setAccountType(AccountType.STANDARD);
    entity.setCreatedAt(now);
    entity.setUpdatedAt(now);

    try {
      UserIdentity saved = userIdentityRepository.saveAndFlush(entity);
      log.info("Created local identityId={} status={}", saved.getId(), saved.getStatus());
      return userIdentityMapper.toResponse(saved);
    } catch (DataIntegrityViolationException ex) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists", ex);
    }
  }

  @Override
  @Transactional(readOnly = true)
  public UserIdentityResponse getByKeycloakSubject(String keycloakUserId) {
    return userIdentityMapper.toResponse(findActiveBySubjectOrThrow(keycloakUserId));
  }

  /**
   * Modification du profil self-service en 3 phases ({@code AGENTS §5}, {@code ASP-ID-INC-08-008})
   * : (1) transaction courte — application locale + passage {@code PENDING} si les noms répliqués
   * changent ; (2) appel Keycloak hors transaction ; (3) transaction courte — statut final {@code
   * SYNCED}/{@code FAILED} consultable ({@code ASP-ID-INC-08-013}). Un échec Keycloak ne fait pas
   * échouer la modification locale (source d'autorité {@code IDENTITY_DB}) : l'état {@code FAILED}
   * reste consultable et sera repris par la réconciliation {@code INC-11}.
   */
  @Override
  public UserIdentityResponse updateProfileByKeycloakSubject(
      String keycloakUserId, UserIdentityUpdateRequest request) {
    ProfileUpdateOutcome outcome =
        transactionTemplate.execute(status -> applyProfileUpdate(keycloakUserId, request));
    if (outcome == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Profile update produced no outcome");
    }
    if (!outcome.namesReplicationPending()) {
      return outcome.response();
    }
    return replicateProfileToKeycloak(outcome);
  }

  private ProfileUpdateOutcome applyProfileUpdate(
      String keycloakUserId, UserIdentityUpdateRequest request) {
    UserIdentity identity = findActiveBySubjectOrThrow(keycloakUserId);
    boolean changed = false;
    boolean namesChanged = false;

    if (request.firstName() != null) {
      String normalized = ContactNormalizer.normalizePersonName(request.firstName());
      if (!normalized.equals(identity.getFirstName())) {
        identity.setFirstName(normalized);
        changed = true;
        namesChanged = true;
      }
    }
    if (request.lastName() != null) {
      String normalized = ContactNormalizer.normalizePersonName(request.lastName());
      if (!normalized.equals(identity.getLastName())) {
        identity.setLastName(normalized);
        changed = true;
        namesChanged = true;
      }
    }
    if (request.phoneNumber() != null) {
      String normalized = ContactNormalizer.normalizePhone(request.phoneNumber());
      if (!Objects.equals(normalized, identity.getPhoneNumber())) {
        identity.setPhoneNumber(normalized);
        changed = true;
      }
    }
    if (request.displayName() != null) {
      String normalized = ContactNormalizer.normalizePersonName(request.displayName());
      String target = normalized.isEmpty() ? null : normalized;
      if (!Objects.equals(target, identity.getDisplayName())) {
        identity.setDisplayName(target);
        changed = true;
      }
    }

    if (namesChanged && identity.getKeycloakUserId() != null) {
      identity.setKeycloakSyncStatus(KeycloakSyncStatus.PENDING);
    }

    UserIdentityResponse response;
    if (changed) {
      identity.setUpdatedAt(Instant.now(clock));
      identity = userIdentityRepository.saveAndFlush(identity);
      auditService.recordSuccess(
          new AuditRecordCommand(
              keycloakUserId,
              AuditActorType.USER,
              "PROFILE_UPDATE",
              "USER_IDENTITY",
              identity.getId().toString(),
              "Updated user profile",
              null,
              Map.of("firstName", identity.getFirstName(), "lastName", identity.getLastName()),
              null));
      log.info("Updated profile for identityId={}", identity.getId());
    }
    response = userIdentityMapper.toResponse(identity);
    return new ProfileUpdateOutcome(
        identity.getId(),
        identity.getKeycloakUserId(),
        identity.getFirstName(),
        identity.getLastName(),
        namesChanged && identity.getKeycloakUserId() != null,
        response);
  }

  private UserIdentityResponse replicateProfileToKeycloak(ProfileUpdateOutcome outcome) {
    boolean syncSucceeded;
    try {
      keycloakAdminService.updateUserProfile(
          outcome.keycloakUserId(), outcome.firstName(), outcome.lastName());
      syncSucceeded = true;
    } catch (RuntimeException ex) {
      syncSucceeded = false;
      log.warn(
          "Keycloak profile replication failed for identityId={} (status will be FAILED)",
          outcome.identityId());
    }
    final boolean synced = syncSucceeded;
    meterRegistry
        .counter("aspen.identity.profile.syncs", "outcome", synced ? "synced" : "failed")
        .increment();
    UserIdentity updated =
        transactionTemplate.execute(
            status -> recordProfileSyncOutcome(outcome.identityId(), synced));
    return userIdentityMapper.toResponse(updated);
  }

  private UserIdentity recordProfileSyncOutcome(UUID identityId, boolean synced) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    identity.setKeycloakSyncStatus(synced ? KeycloakSyncStatus.SYNCED : KeycloakSyncStatus.FAILED);
    if (synced) {
      identity.setKeycloakProfileSyncedAt(Instant.now(clock));
    }
    identity.setUpdatedAt(Instant.now(clock));
    return userIdentityRepository.saveAndFlush(identity);
  }

  private record ProfileUpdateOutcome(
      UUID identityId,
      String keycloakUserId,
      String firstName,
      String lastName,
      boolean namesReplicationPending,
      UserIdentityResponse response) {}

  @Override
  @Transactional(readOnly = true)
  public UserIdentityResponse getById(UUID identityId) {
    return userIdentityMapper.toResponse(findIdentityOrThrow(identityId));
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<UserIdentityResponse> searchIdentities(
      AccountStatus status,
      AccountType accountType,
      String emailQuery,
      int page,
      int size,
      String sortParam) {
    int safePage = Math.max(0, page);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    Sort sort = parseSort(sortParam);

    Specification<UserIdentity> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
          }
          if (accountType != null) {
            predicates.add(cb.equal(root.get("accountType"), accountType));
          }
          if (emailQuery != null && !emailQuery.isBlank()) {
            String escaped = escapeLike(ContactNormalizer.normalizeEmail(emailQuery));
            predicates.add(cb.like(root.get("email"), "%" + escaped + "%", '\\'));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Page<UserIdentityResponse> result =
        userIdentityRepository
            .findAll(spec, PageRequest.of(safePage, safeSize, sort))
            .map(userIdentityMapper::toResponse);
    return PageResponse.from(result);
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<UserIdentityResponse> searchDirectoryIdentities(
      String nameQuery,
      String normalizedExactEmail,
      Set<AccountStatus> allowedStatuses,
      Collection<UUID> restrictedIdentityIds,
      int page,
      int size,
      String sortParam) {
    int safePage = Math.max(0, page);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    String effectiveSort = (sortParam == null || sortParam.isBlank()) ? "lastName,asc" : sortParam;
    Sort sort = parseSort(effectiveSort).and(Sort.by(Sort.Direction.ASC, "id"));
    PageRequest pageable = PageRequest.of(safePage, safeSize, sort);

    if (restrictedIdentityIds != null && restrictedIdentityIds.isEmpty()) {
      return PageResponse.from(Page.empty(pageable));
    }

    Set<AccountStatus> statuses =
        allowedStatuses == null || allowedStatuses.isEmpty()
            ? Set.of(AccountStatus.ACTIVE)
            : allowedStatuses;

    Specification<UserIdentity> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(root.get("status").in(statuses));
          if (restrictedIdentityIds != null) {
            predicates.add(root.get("id").in(restrictedIdentityIds));
          }
          if (normalizedExactEmail != null && !normalizedExactEmail.isBlank()) {
            predicates.add(
                cb.equal(
                    root.get("email"), ContactNormalizer.normalizeEmail(normalizedExactEmail)));
          }
          if (nameQuery != null && !nameQuery.isBlank()) {
            String[] tokens = nameQuery.strip().toLowerCase(Locale.ROOT).split("\\s+");
            for (String token : tokens) {
              if (token.isEmpty()) {
                continue;
              }
              String pattern = "%" + escapeLike(token) + "%";
              predicates.add(
                  cb.or(
                      cb.like(cb.lower(root.get("firstName")), pattern, '\\'),
                      cb.like(cb.lower(root.get("lastName")), pattern, '\\')));
            }
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Page<UserIdentityResponse> pageResult =
        userIdentityRepository.findAll(spec, pageable).map(userIdentityMapper::toResponse);
    return PageResponse.from(pageResult);
  }

  @Override
  @Transactional(readOnly = true)
  public UserIdentityAccountView getAccountViewById(UUID identityId) {
    return userIdentityMapper.toAccountView(findIdentityOrThrow(identityId));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UserIdentityAccountView> findAccountViewByKeycloakSubject(String keycloakUserId) {
    if (keycloakUserId == null || keycloakUserId.isBlank()) {
      return Optional.empty();
    }
    return userIdentityRepository
        .findByKeycloakUserId(keycloakUserId.strip())
        .map(userIdentityMapper::toAccountView);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UserIdentityAccountView> findAccountViewBySubjectOrId(String subject) {
    if (subject == null || subject.isBlank()) {
      return Optional.empty();
    }
    String value = subject.strip();
    Optional<UserIdentityAccountView> bySubject = findAccountViewByKeycloakSubject(value);
    if (bySubject.isPresent()) {
      return bySubject;
    }
    try {
      return userIdentityRepository
          .findById(UUID.fromString(value))
          .map(userIdentityMapper::toAccountView);
    } catch (IllegalArgumentException exception) {
      return Optional.empty();
    }
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UserIdentityAccountView> findAccountViewByNormalizedEmail(
      String normalizedEmail) {
    if (normalizedEmail == null || normalizedEmail.isBlank()) {
      return Optional.empty();
    }
    return userIdentityRepository
        .findByEmail(ContactNormalizer.normalizeEmail(normalizedEmail))
        .map(userIdentityMapper::toAccountView);
  }

  @Override
  @Transactional
  public UserIdentityResponse markActivationSent(UUID identityId) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getStatus() != AccountStatus.PENDING_VERIFICATION) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Cannot send an activation link from status " + identity.getStatus());
    }
    Instant now = Instant.now(clock);
    identity.setActivationLastSentAt(now);
    identity.setUpdatedAt(now);
    return userIdentityMapper.toResponse(userIdentityRepository.saveAndFlush(identity));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Instant> getActivationLastSentAt(UUID identityId) {
    return Optional.ofNullable(findIdentityOrThrow(identityId).getActivationLastSentAt());
  }

  @Override
  @Transactional(readOnly = true)
  public UserIdentityAccountView getActiveAccountViewByKeycloakSubject(String keycloakUserId) {
    return userIdentityMapper.toAccountView(findActiveBySubjectOrThrow(keycloakUserId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean existsByNormalizedEmail(String normalizedEmail) {
    return userIdentityRepository.existsByEmail(ContactNormalizer.normalizeEmail(normalizedEmail));
  }

  @Override
  @Transactional
  public UserIdentityResponse linkKeycloakUserId(UUID identityId, String keycloakUserId) {
    if (keycloakUserId == null || keycloakUserId.isBlank()) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Keycloak user id must not be blank");
    }
    String cleanKeycloakId = keycloakUserId.strip();
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getKeycloakUserId() != null) {
      if (identity.getKeycloakUserId().equals(cleanKeycloakId)) {
        return userIdentityMapper.toResponse(identity);
      }
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Identity is already linked to another Keycloak user");
    }

    identity.setKeycloakUserId(cleanKeycloakId);
    identity.setUpdatedAt(Instant.now(clock));
    try {
      UserIdentity saved = userIdentityRepository.saveAndFlush(identity);
      log.info("Linked identityId={} to Keycloak account", saved.getId());
      return userIdentityMapper.toResponse(saved);
    } catch (DataIntegrityViolationException ex) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Keycloak user id is already linked to another identity",
          ex);
    }
  }

  @Override
  @Transactional
  public UserIdentityResponse activateAfterEmailVerification(UUID identityId) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getStatus() == AccountStatus.ACTIVE && identity.isEmailVerified()) {
      return userIdentityMapper.toResponse(identity);
    }
    if (identity.getStatus() != AccountStatus.PENDING_VERIFICATION) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Cannot activate identity from status " + identity.getStatus());
    }
    if (identity.getKeycloakUserId() == null || identity.getKeycloakUserId().isBlank()) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Identity is not linked to Keycloak");
    }

    identity.setEmailVerified(true);
    identity.setStatus(AccountStatus.ACTIVE);
    identity.setUpdatedAt(Instant.now(clock));
    UserIdentity saved = userIdentityRepository.saveAndFlush(identity);
    log.info("Activated identityId={} after email verification", saved.getId());
    return userIdentityMapper.toResponse(saved);
  }

  @Override
  @Transactional
  public UserIdentityResponse applyLifecycleTransition(
      UUID identityId, AccountStatus targetStatus, Instant deletedAt) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    identity.setStatus(targetStatus);
    identity.setDeletedAt(targetStatus == AccountStatus.DELETED ? deletedAt : null);
    identity.setUpdatedAt(Instant.now(clock));
    UserIdentity saved = userIdentityRepository.saveAndFlush(identity);
    log.info("Transitioned identityId={} to status={}", saved.getId(), saved.getStatus());
    return userIdentityMapper.toResponse(saved);
  }

  @Override
  @Transactional
  public UserIdentityResponse markPendingEmail(UUID identityId, String normalizedPendingEmail) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Account is not active");
    }
    String clean = ContactNormalizer.normalizeEmail(normalizedPendingEmail);
    identity.setPendingEmail(clean);
    identity.setPendingEmailExpiresAt(
        Instant.now(clock).plus(accountProperties.emailChangeValidity()));
    identity.setUpdatedAt(Instant.now(clock));
    return userIdentityMapper.toResponse(userIdentityRepository.saveAndFlush(identity));
  }

  @Override
  @Transactional
  public void clearPendingEmailChange(UUID identityId) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getPendingEmail() == null && identity.getPendingEmailExpiresAt() == null) {
      return;
    }
    identity.setPendingEmail(null);
    identity.setPendingEmailExpiresAt(null);
    identity.setUpdatedAt(Instant.now(clock));
    userIdentityRepository.saveAndFlush(identity);
  }

  @Override
  @Transactional
  public UserIdentityResponse applyVerifiedEmailChange(UUID identityId, String normalizedNewEmail) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Account is not active");
    }
    String clean = ContactNormalizer.normalizeEmail(normalizedNewEmail);
    if (!clean.equals(identity.getEmail()) && userIdentityRepository.existsByEmail(clean)) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists");
    }
    identity.setEmail(clean);
    identity.setPendingEmail(null);
    identity.setPendingEmailExpiresAt(null);
    identity.setEmailVerified(true);
    identity.setUpdatedAt(Instant.now(clock));
    try {
      UserIdentity saved = userIdentityRepository.saveAndFlush(identity);
      log.info("Applied verified email change for identityId={}", saved.getId());
      return userIdentityMapper.toResponse(saved);
    } catch (DataIntegrityViolationException ex) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists", ex);
    }
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isAccountBlockedBySubject(String keycloakUserId) {
    if (keycloakUserId == null || keycloakUserId.isBlank()) {
      return false;
    }
    return userIdentityRepository
        .findByKeycloakUserId(keycloakUserId.strip())
        .map(identity -> identity.getStatus() != AccountStatus.ACTIVE)
        .orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isAccountBlocked(String keycloakSubject) {
    return isAccountBlockedBySubject(keycloakSubject);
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

  private UserIdentity findActiveBySubjectOrThrow(String keycloakUserId) {
    if (keycloakUserId == null || keycloakUserId.isBlank()) {
      throw new ApiException(
          ErrorCode.AUTHENTICATION_REQUIRED, ErrorCode.AUTHENTICATION_REQUIRED.getDefaultMessage());
    }
    UserIdentity identity =
        userIdentityRepository
            .findByKeycloakUserId(keycloakUserId.strip())
            .orElseThrow(
                () -> new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"));

    if (identity.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Account is not active");
    }
    return identity;
  }

  private UserIdentity findIdentityOrThrow(UUID identityId) {
    return userIdentityRepository
        .findById(identityId)
        .orElseThrow(() -> new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"));
  }

  /**
   * Détermine le username de la nouvelle identité ({@code ASP-ID-INC-07-003..006}) :
   * personnalisation initiale si fournie, sinon génération automatique d'un nom disponible.
   */
  private String resolveUsername(String requestedUsername, String normalizedEmail) {
    if (requestedUsername != null && !requestedUsername.isBlank()) {
      String normalized = normalizeUsername(requestedUsername);
      validateUsernameFormat(normalized);
      if (usernameProperties.isReserved(normalized)) {
        throw new ApiException(ErrorCode.USERNAME_RESERVED, "Username is reserved");
      }
      if (userIdentityRepository.existsByUsername(normalized)) {
        throw new ApiException(ErrorCode.USERNAME_ALREADY_EXISTS, "Username already exists");
      }
      return normalized;
    }

    String base = buildUsernameBase(normalizedEmail);
    if (isAvailable(base)) {
      return base;
    }
    for (int attempt = 1; attempt <= usernameProperties.maxCollisionAttempts(); attempt++) {
      String candidate = appendCollisionSuffix(base, attempt);
      if (isAvailable(candidate)) {
        return candidate;
      }
    }
    throw new ApiException(
        ErrorCode.USERNAME_ALREADY_EXISTS, "No available username could be generated");
  }

  private boolean isAvailable(String candidate) {
    return !usernameProperties.isReserved(candidate)
        && !userIdentityRepository.existsByUsername(candidate);
  }

  private void validateUsernameFormat(String normalizedUsername) {
    int length = normalizedUsername.length();
    if (length < usernameProperties.minLength()
        || length > usernameProperties.maxLength()
        || !usernameProperties.compiledPattern().matcher(normalizedUsername).matches()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Username format is invalid");
    }
  }

  private String buildUsernameBase(String normalizedEmail) {
    int atIndex = normalizedEmail.indexOf('@');
    String local = atIndex > 0 ? normalizedEmail.substring(0, atIndex) : normalizedEmail;
    String sanitized = local.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
    sanitized = sanitized.replaceAll("^[^a-z0-9]+", "");
    if (sanitized.length() < usernameProperties.minLength()) {
      sanitized = "user" + sanitized;
    }
    int maxLength = usernameProperties.maxLength();
    return sanitized.length() > maxLength ? sanitized.substring(0, maxLength) : sanitized;
  }

  private String appendCollisionSuffix(String base, int attempt) {
    String suffix = "-" + attempt;
    int maxLength = usernameProperties.maxLength();
    String prefix =
        base.length() + suffix.length() <= maxLength
            ? base
            : base.substring(0, maxLength - suffix.length());
    return prefix + suffix;
  }

  private static String normalizeUsername(String username) {
    return username.strip().toLowerCase(Locale.ROOT);
  }

  private static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}

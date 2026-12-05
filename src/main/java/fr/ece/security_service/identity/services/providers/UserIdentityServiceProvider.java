package fr.ece.security_service.identity.services.providers;

import fr.ece.security_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.security_service.audit.services.AuditService;
import fr.ece.security_service.configs.exception.ApiException;
import fr.ece.security_service.configs.exception.ErrorCode;
import fr.ece.security_service.configs.security.ActiveAccountChecker;
import fr.ece.security_service.configs.web.PageResponse;
import fr.ece.security_service.enums.AccountStatus;
import fr.ece.security_service.enums.AccountType;
import fr.ece.security_service.enums.AuditActorType;
import fr.ece.security_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.security_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.security_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.security_service.identity.entities.UserIdentity;
import fr.ece.security_service.identity.mapper.UserIdentityMapper;
import fr.ece.security_service.identity.repository.UserIdentityRepository;
import fr.ece.security_service.identity.services.UserIdentityService;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

  @Override
  @Transactional
  public UserIdentityResponse create(UserIdentityCreateRequest request) {
    String normalizedEmail = normalizeEmail(request.email());
    if (userIdentityRepository.existsByEmail(normalizedEmail)) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists");
    }

    Instant now = Instant.now(clock);
    UserIdentity entity = userIdentityMapper.toEntity(request);
    entity.setEmail(normalizedEmail);
    entity.setEmailVerified(false);
    entity.setFirstName(request.firstName().strip());
    entity.setLastName(request.lastName().strip());
    entity.setPhoneNumber(normalizeOptional(request.phoneNumber()));
    entity.setStatus(AccountStatus.PENDING_VERIFICATION);
    entity.setAccountType(
        request.accountType() != null ? request.accountType() : AccountType.STANDARD);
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

  @Override
  @Transactional
  public UserIdentityResponse updateProfileByKeycloakSubject(
      String keycloakUserId, UserIdentityUpdateRequest request) {
    UserIdentity identity = findActiveBySubjectOrThrow(keycloakUserId);
    boolean changed = false;

    if (request.firstName() != null) {
      identity.setFirstName(request.firstName().strip());
      changed = true;
    }
    if (request.lastName() != null) {
      identity.setLastName(request.lastName().strip());
      changed = true;
    }
    if (request.phoneNumber() != null) {
      identity.setPhoneNumber(normalizeOptional(request.phoneNumber()));
      changed = true;
    }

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
    return userIdentityMapper.toResponse(identity);
  }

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
            String escaped = escapeLike(normalizeEmail(emailQuery));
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
  public UserIdentityAccountView getAccountViewById(UUID identityId) {
    return userIdentityMapper.toAccountView(findIdentityOrThrow(identityId));
  }

  @Override
  @Transactional(readOnly = true)
  public UserIdentityAccountView getActiveAccountViewByKeycloakSubject(String keycloakUserId) {
    return userIdentityMapper.toAccountView(findActiveBySubjectOrThrow(keycloakUserId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean existsByNormalizedEmail(String normalizedEmail) {
    return userIdentityRepository.existsByEmail(normalizeEmail(normalizedEmail));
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
    String clean = normalizeEmail(normalizedPendingEmail);
    identity.setPendingEmail(clean);
    identity.setUpdatedAt(Instant.now(clock));
    return userIdentityMapper.toResponse(userIdentityRepository.saveAndFlush(identity));
  }

  @Override
  @Transactional
  public UserIdentityResponse applyVerifiedEmailChange(UUID identityId, String normalizedNewEmail) {
    UserIdentity identity = findIdentityOrThrow(identityId);
    if (identity.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Account is not active");
    }
    String clean = normalizeEmail(normalizedNewEmail);
    if (!clean.equals(identity.getEmail()) && userIdentityRepository.existsByEmail(clean)) {
      throw new ApiException(ErrorCode.EMAIL_ALREADY_EXISTS, "Email already exists");
    }
    identity.setEmail(clean);
    identity.setPendingEmail(null);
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

  private static String normalizeEmail(String email) {
    return email.strip().toLowerCase(Locale.ROOT);
  }

  private static String normalizeOptional(String value) {
    if (value == null) {
      return null;
    }
    String stripped = value.strip();
    return stripped.isEmpty() ? null : stripped;
  }

  private static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}

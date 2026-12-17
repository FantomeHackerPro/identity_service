package fr.ece.identity_service.directory.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.directory.dtos.request.DirectorySearchCriteria;
import fr.ece.identity_service.directory.dtos.response.DirectoryProfessionalProfileResponse;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserProfileResponse;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserSummaryResponse;
import fr.ece.identity_service.directory.services.DirectoryService;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.integration.project.dtos.response.ContextMembershipVerifyResponse;
import fr.ece.identity_service.integration.project.services.ProjectMembershipService;
import fr.ece.identity_service.integration.security.PermissionCode;
import fr.ece.identity_service.integration.security.services.SecurityDecisionService;
import fr.ece.identity_service.preferences.services.PreferencesService;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.professional.dtos.response.UserAvailabilityResponse;
import fr.ece.identity_service.professional.dtos.response.UserEducationResponse;
import fr.ece.identity_service.professional.dtos.response.UserLanguageResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalExperienceResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalLinkResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalProfileResponse;
import fr.ece.identity_service.professional.dtos.response.UserSkillResponse;
import fr.ece.identity_service.professional.services.ProfessionalService;
import fr.ece.identity_service.storage.dtos.response.ProfileFileResponse;
import fr.ece.identity_service.storage.services.ProfileFileService;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Implémentation du module {@code directory} : composition temps réel par interfaces {@code
 * *Service}, filtrage strict des champs {@code PRIVATE}, vérification contextuelle PM Service en
 * mode fail-closed et dégradation sûre si {@code preferences} ou {@code professional} est
 * temporairement indisponible.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DirectoryServiceProvider implements DirectoryService {

  private static final int MIN_QUERY_LENGTH = 3;

  private final UserIdentityService userIdentityService;
  private final ProfessionalService professionalService;
  private final PreferencesService preferencesService;
  private final ProfileFileService profileFileService;
  private final ProjectMembershipService projectMembershipService;
  private final SecurityDecisionService securityDecisionService;
  private final AuditService auditService;

  @Override
  public PageResponse<DirectoryUserSummaryResponse> searchUsers(
      String requesterSubject, DirectorySearchCriteria criteria, String correlationId) {
    validateSearchCriteria(criteria);

    boolean emailSearchRequested = criteria.email() != null && !criteria.email().isBlank();
    if (emailSearchRequested
        && !securityDecisionService.isAuthorized(
            requesterSubject, PermissionCode.DIRECTORY_SEARCH_BY_EMAIL, null)) {
      throw new ApiException(
          ErrorCode.PERMISSION_DENIED,
          "Permission DIRECTORY_SEARCH_BY_EMAIL is required to search by email");
    }

    boolean isAdminSearch = false;
    Set<AccountStatus> allowedStatuses = Set.of(AccountStatus.ACTIVE);
    if (criteria.includeInactive()) {
      if (!securityDecisionService.isAuthorized(
          requesterSubject, PermissionCode.DIRECTORY_ADMIN_SEARCH, null)) {
        throw new ApiException(
            ErrorCode.PERMISSION_DENIED,
            "Permission DIRECTORY_ADMIN_SEARCH is required to include inactive accounts");
      }
      isAdminSearch = true;
      allowedStatuses =
          EnumSet.of(
              AccountStatus.ACTIVE,
              AccountStatus.PENDING_VERIFICATION,
              AccountStatus.SUSPENDED,
              AccountStatus.DISABLED,
              AccountStatus.DELETED);
    }

    Set<UUID> restrictedIds = null;
    Set<VisibilityLevel> contextAllowedLevels = new HashSet<>();
    if (isAdminSearch) {
      contextAllowedLevels.addAll(EnumSet.allOf(VisibilityLevel.class));
    }

    if (criteria.organizationId() != null || criteria.projectId() != null) {
      ContextMembershipVerifyResponse membership =
          projectMembershipService.verifyContextMembership(
              requesterSubject, criteria.organizationId(), criteria.projectId(), null);
      if (!membership.isMember()) {
        throw new ApiException(
            ErrorCode.PERMISSION_DENIED,
            "Requester is not a member of the requested organization or project");
      }
      if (membership.memberIdentityIds() != null) {
        restrictedIds = new HashSet<>(membership.memberIdentityIds());
      } else {
        restrictedIds = Set.of();
      }
      if (criteria.organizationId() != null) {
        contextAllowedLevels.add(VisibilityLevel.ORGANIZATION);
      }
      if (criteria.projectId() != null) {
        contextAllowedLevels.add(VisibilityLevel.PROJECT);
      }
    }

    boolean hasProfessionalCriteria = hasProfessionalFilters(criteria);
    if (hasProfessionalCriteria) {
      Optional<Set<UUID>> proMatches;
      try {
        proMatches =
            professionalService.findMatchingUserIds(
                criteria.skills(),
                criteria.languages(),
                criteria.certification(),
                criteria.education(),
                criteria.availability(),
                contextAllowedLevels);
      } catch (RuntimeException ex) {
        log.warn("Professional service degraded during directory search: {}", ex.getMessage());
        proMatches = Optional.of(Set.of());
      }
      if (proMatches.isPresent()) {
        restrictedIds = intersectIds(restrictedIds, proMatches.get());
      }
    }

    PageResponse<UserIdentityResponse> page =
        userIdentityService.searchDirectoryIdentities(
            criteria.q(),
            criteria.email(),
            allowedStatuses,
            restrictedIds,
            criteria.page(),
            criteria.size(),
            criteria.sort());

    List<UUID> pageIds = page.content().stream().map(UserIdentityResponse::id).toList();
    Optional<UserIdentityAccountView> requesterIdentity =
        userIdentityService.findAccountViewByKeycloakSubject(requesterSubject);
    UUID requesterUserId = requesterIdentity.map(UserIdentityAccountView::id).orElse(null);

    Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>> visibilities =
        loadVisibilitiesSafely(pageIds).data();
    Map<UUID, UserProfessionalProfileResponse> profiles = loadProfilesSafely(pageIds).data();
    Map<UUID, List<ProfileFileResponse>> files = loadFilesSafely(pageIds);

    boolean finalIsAdminSearch = isAdminSearch;
    Set<VisibilityLevel> finalContextLevels = Set.copyOf(contextAllowedLevels);
    List<DirectoryUserSummaryResponse> summaries =
        page.content().stream()
            .map(
                identity -> {
                  boolean privileged = finalIsAdminSearch || identity.id().equals(requesterUserId);
                  Map<VisibilityFieldKey, VisibilityLevel> userVis =
                      visibilities.getOrDefault(identity.id(), Map.of());
                  UserProfessionalProfileResponse pro = profiles.get(identity.id());
                  List<ProfileFileResponse> userFiles =
                      files.getOrDefault(identity.id(), List.of());
                  return toSummaryResponse(
                      identity, pro, userFiles, userVis, privileged, finalContextLevels);
                })
            .toList();

    if (emailSearchRequested || isAdminSearch) {
      Map<String, Object> auditMeta = new HashMap<>();
      auditMeta.put("emailFilterUsed", emailSearchRequested);
      auditMeta.put("includeInactive", criteria.includeInactive());
      auditMeta.put("directoryScope", isAdminSearch ? "ADMIN" : "EMAIL_LOOKUP");
      auditMeta.put("resultCount", summaries.size());
      if (criteria.organizationId() != null) {
        auditMeta.put("organizationId", criteria.organizationId().toString());
      }
      if (criteria.projectId() != null) {
        auditMeta.put("projectId", criteria.projectId().toString());
      }
      auditService.recordSuccess(
          new AuditRecordCommand(
              requesterSubject,
              AuditActorType.USER,
              "DIRECTORY_SEARCH_EXECUTED",
              "DIRECTORY",
              requesterUserId != null ? requesterUserId.toString() : requesterSubject,
              "Sensitive or administrative directory search executed",
              null,
              auditMeta,
              correlationId));
    }

    return new PageResponse<>(
        summaries, page.page(), page.size(), page.totalElements(), page.totalPages());
  }

  @Override
  public DirectoryUserProfileResponse getUserProfile(
      String requesterSubject,
      UUID targetUserId,
      UUID organizationId,
      UUID projectId,
      String correlationId) {
    ResolvedAccessContext access =
        resolveTargetAccessContext(requesterSubject, targetUserId, organizationId, projectId);
    UserIdentityResponse identity = access.targetIdentity();

    SafeLoadResult<Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>>> visLoad =
        loadVisibilitiesSafely(List.of(targetUserId));
    SafeLoadResult<Map<UUID, UserProfessionalProfileResponse>> proLoad =
        loadProfilesSafely(List.of(targetUserId));
    Map<UUID, List<ProfileFileResponse>> files = loadFilesSafely(List.of(targetUserId));

    Map<VisibilityFieldKey, VisibilityLevel> userVis =
        visLoad.data().getOrDefault(targetUserId, Map.of());
    UserProfessionalProfileResponse pro = proLoad.data().get(targetUserId);
    boolean degraded = visLoad.degraded() || proLoad.degraded();

    DirectoryProfessionalProfileResponse filteredPro =
        filterProfessionalProfile(
            targetUserId, pro, userVis, access.privileged(), access.allowedLevels(), degraded);

    String visibleEmail =
        isFieldVisible(
                access.privileged(),
                access.allowedLevels(),
                userVis,
                VisibilityFieldKey.EMAIL,
                null)
            ? identity.email()
            : null;
    String visiblePhone =
        isFieldVisible(
                access.privileged(),
                access.allowedLevels(),
                userVis,
                VisibilityFieldKey.PHONE_NUMBER,
                null)
            ? identity.phoneNumber()
            : null;
    UUID visibleAvatarId =
        resolveVisibleAvatarId(
            files.getOrDefault(targetUserId, List.of()),
            userVis,
            access.privileged(),
            access.allowedLevels());

    auditProfileView(requesterSubject, targetUserId, organizationId, projectId, correlationId);
    return new DirectoryUserProfileResponse(
        identity.id(),
        identity.firstName(),
        identity.lastName(),
        identity.displayName(),
        identity.status(),
        visibleEmail,
        visiblePhone,
        visibleAvatarId,
        filteredPro,
        degraded);
  }

  @Override
  public DirectoryProfessionalProfileResponse getUserProfessionalProfile(
      String requesterSubject,
      UUID targetUserId,
      UUID organizationId,
      UUID projectId,
      String correlationId) {
    ResolvedAccessContext access =
        resolveTargetAccessContext(requesterSubject, targetUserId, organizationId, projectId);

    SafeLoadResult<Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>>> visLoad =
        loadVisibilitiesSafely(List.of(targetUserId));
    SafeLoadResult<Map<UUID, UserProfessionalProfileResponse>> proLoad =
        loadProfilesSafely(List.of(targetUserId));

    Map<VisibilityFieldKey, VisibilityLevel> userVis =
        visLoad.data().getOrDefault(targetUserId, Map.of());
    UserProfessionalProfileResponse pro = proLoad.data().get(targetUserId);
    boolean degraded = visLoad.degraded() || proLoad.degraded();

    auditProfileView(requesterSubject, targetUserId, organizationId, projectId, correlationId);
    return filterProfessionalProfile(
        targetUserId, pro, userVis, access.privileged(), access.allowedLevels(), degraded);
  }

  private ResolvedAccessContext resolveTargetAccessContext(
      String requesterSubject, UUID targetUserId, UUID organizationId, UUID projectId) {
    UserIdentityResponse targetIdentity = userIdentityService.getById(targetUserId);
    UUID requesterId =
        userIdentityService
            .findAccountViewByKeycloakSubject(requesterSubject)
            .map(UserIdentityAccountView::id)
            .orElse(null);

    boolean isOwner = targetUserId.equals(requesterId);
    boolean isAdmin = false;

    if (!isOwner && targetIdentity.status() != AccountStatus.ACTIVE) {
      if (!securityDecisionService.isAuthorized(
          requesterSubject, PermissionCode.DIRECTORY_ADMIN_SEARCH, targetUserId.toString())) {
        throw new ApiException(
            ErrorCode.PERMISSION_DENIED, "Target account is not active in directory");
      }
      isAdmin = true;
    }

    boolean privileged = isOwner || isAdmin;
    Set<VisibilityLevel> allowedLevels = new HashSet<>();
    if (privileged) {
      allowedLevels.addAll(EnumSet.allOf(VisibilityLevel.class));
    }

    if (organizationId != null || projectId != null) {
      ContextMembershipVerifyResponse membership =
          projectMembershipService.verifyContextMembership(
              requesterSubject, organizationId, projectId, targetUserId);
      if (!membership.isMember()) {
        throw new ApiException(
            ErrorCode.PERMISSION_DENIED,
            "Requester is not a member of the requested organization or project");
      }
      if (membership.memberIdentityIds() != null
          && !membership.memberIdentityIds().isEmpty()
          && !membership.memberIdentityIds().contains(targetUserId)) {
        throw new ApiException(
            ErrorCode.PERMISSION_DENIED,
            "Target identity is not part of the requested organization or project");
      }
      if (organizationId != null) {
        allowedLevels.add(VisibilityLevel.ORGANIZATION);
      }
      if (projectId != null) {
        allowedLevels.add(VisibilityLevel.PROJECT);
      }
    }

    return new ResolvedAccessContext(targetIdentity, privileged, Set.copyOf(allowedLevels));
  }

  private DirectoryUserSummaryResponse toSummaryResponse(
      UserIdentityResponse identity,
      UserProfessionalProfileResponse pro,
      List<ProfileFileResponse> userFiles,
      Map<VisibilityFieldKey, VisibilityLevel> userVis,
      boolean privileged,
      Set<VisibilityLevel> allowedLevels) {
    String email =
        isFieldVisible(privileged, allowedLevels, userVis, VisibilityFieldKey.EMAIL, null)
            ? identity.email()
            : null;

    String headline =
        pro != null
                && isFieldVisible(
                    privileged,
                    allowedLevels,
                    userVis,
                    VisibilityFieldKey.JOB_TITLE,
                    pro.visibility())
            ? pro.headline()
            : null;

    String city =
        pro != null
                && isFieldVisible(
                    privileged, allowedLevels, userVis, VisibilityFieldKey.CITY, pro.visibility())
            ? pro.city()
            : null;

    String country =
        pro != null
                && isFieldVisible(
                    privileged,
                    allowedLevels,
                    userVis,
                    VisibilityFieldKey.COUNTRY,
                    pro.visibility())
            ? pro.country()
            : null;

    UUID avatarFileId = resolveVisibleAvatarId(userFiles, userVis, privileged, allowedLevels);

    AvailabilityStatus availabilityStatus =
        pro != null
                && pro.currentAvailability() != null
                && isFieldVisible(
                    privileged,
                    allowedLevels,
                    userVis,
                    VisibilityFieldKey.AVAILABILITY,
                    pro.currentAvailability().visibility())
            ? pro.currentAvailability().status()
            : null;

    List<String> visibleSkillCodes =
        pro == null
            ? List.of()
            : pro.skills().stream()
                .filter(
                    s ->
                        isFieldVisible(
                            privileged,
                            allowedLevels,
                            userVis,
                            VisibilityFieldKey.SKILLS,
                            s.visibility()))
                .map(UserSkillResponse::skillCode)
                .toList();

    List<String> visibleLanguageCodes =
        pro == null
            ? List.of()
            : pro.languages().stream()
                .filter(
                    l ->
                        isFieldVisible(
                            privileged,
                            allowedLevels,
                            userVis,
                            VisibilityFieldKey.LANGUAGES,
                            l.visibility()))
                .map(UserLanguageResponse::isoCode)
                .toList();

    boolean hasVerifiedCert =
        pro != null
            && pro.certifications().stream()
                .filter(
                    c ->
                        isFieldVisible(
                            privileged,
                            allowedLevels,
                            userVis,
                            VisibilityFieldKey.CERTIFICATIONS,
                            c.visibility()))
                .anyMatch(CertificationResponse::verified);

    return new DirectoryUserSummaryResponse(
        identity.id(),
        identity.firstName(),
        identity.lastName(),
        identity.displayName(),
        identity.status(),
        email,
        headline,
        city,
        country,
        avatarFileId,
        availabilityStatus,
        visibleSkillCodes,
        visibleLanguageCodes,
        hasVerifiedCert);
  }

  private DirectoryProfessionalProfileResponse filterProfessionalProfile(
      UUID targetUserId,
      UserProfessionalProfileResponse pro,
      Map<VisibilityFieldKey, VisibilityLevel> userVis,
      boolean privileged,
      Set<VisibilityLevel> allowedLevels,
      boolean degraded) {
    if (pro == null) {
      return new DirectoryProfessionalProfileResponse(
          targetUserId,
          null,
          null,
          null,
          null,
          null,
          null,
          List.of(),
          List.of(),
          List.of(),
          List.of(),
          List.of(),
          List.of(),
          degraded);
    }

    String headline =
        isFieldVisible(
                privileged, allowedLevels, userVis, VisibilityFieldKey.JOB_TITLE, pro.visibility())
            ? pro.headline()
            : null;
    String summary =
        isFieldVisible(privileged, allowedLevels, userVis, VisibilityFieldKey.BIO, pro.visibility())
            ? pro.summary()
            : null;
    Integer years =
        isFieldVisible(
                privileged, allowedLevels, userVis, VisibilityFieldKey.JOB_TITLE, pro.visibility())
            ? pro.yearsOfExperience()
            : null;
    String city =
        isFieldVisible(
                privileged, allowedLevels, userVis, VisibilityFieldKey.CITY, pro.visibility())
            ? pro.city()
            : null;
    String country =
        isFieldVisible(
                privileged, allowedLevels, userVis, VisibilityFieldKey.COUNTRY, pro.visibility())
            ? pro.country()
            : null;

    UserAvailabilityResponse availability =
        pro.currentAvailability() != null
                && isFieldVisible(
                    privileged,
                    allowedLevels,
                    userVis,
                    VisibilityFieldKey.AVAILABILITY,
                    pro.currentAvailability().visibility())
            ? pro.currentAvailability()
            : null;

    List<UserSkillResponse> skills =
        pro.skills().stream()
            .filter(
                s ->
                    isFieldVisible(
                        privileged,
                        allowedLevels,
                        userVis,
                        VisibilityFieldKey.SKILLS,
                        s.visibility()))
            .toList();

    List<UserProfessionalExperienceResponse> experiences =
        pro.experiences().stream()
            .filter(
                e ->
                    isFieldVisible(
                        privileged,
                        allowedLevels,
                        userVis,
                        VisibilityFieldKey.EXPERIENCES,
                        e.visibility()))
            .toList();

    List<CertificationResponse> certifications =
        pro.certifications().stream()
            .filter(
                c ->
                    isFieldVisible(
                        privileged,
                        allowedLevels,
                        userVis,
                        VisibilityFieldKey.CERTIFICATIONS,
                        c.visibility()))
            .toList();

    List<UserEducationResponse> educations =
        pro.educations().stream()
            .filter(
                ed ->
                    isFieldVisible(
                        privileged,
                        allowedLevels,
                        userVis,
                        VisibilityFieldKey.EDUCATIONS,
                        ed.visibility()))
            .toList();

    List<UserLanguageResponse> languages =
        pro.languages().stream()
            .filter(
                l ->
                    isFieldVisible(
                        privileged,
                        allowedLevels,
                        userVis,
                        VisibilityFieldKey.LANGUAGES,
                        l.visibility()))
            .toList();

    List<UserProfessionalLinkResponse> links =
        pro.links().stream()
            .filter(
                link ->
                    isFieldVisible(
                        privileged,
                        allowedLevels,
                        userVis,
                        VisibilityFieldKey.LINKS,
                        link.visibility()))
            .toList();

    return new DirectoryProfessionalProfileResponse(
        targetUserId,
        headline,
        summary,
        years,
        city,
        country,
        availability,
        skills,
        experiences,
        certifications,
        educations,
        languages,
        links,
        degraded);
  }

  private UUID resolveVisibleAvatarId(
      List<ProfileFileResponse> files,
      Map<VisibilityFieldKey, VisibilityLevel> userVis,
      boolean privileged,
      Set<VisibilityLevel> allowedLevels) {
    return files.stream()
        .filter(file -> file.category() == ProfileFileCategory.AVATAR)
        .filter(
            file ->
                isFieldVisible(
                    privileged,
                    allowedLevels,
                    userVis,
                    VisibilityFieldKey.AVATAR,
                    file.visibility()))
        .map(ProfileFileResponse::id)
        .findFirst()
        .orElse(null);
  }

  private static boolean isFieldVisible(
      boolean privileged,
      Set<VisibilityLevel> allowedLevels,
      Map<VisibilityFieldKey, VisibilityLevel> userVis,
      VisibilityFieldKey fieldKey,
      VisibilityLevel itemLevel) {
    if (privileged) {
      return true;
    }
    if (allowedLevels == null || allowedLevels.isEmpty()) {
      return false;
    }
    VisibilityLevel overall =
        userVis.getOrDefault(VisibilityFieldKey.PROFILE_OVERALL, VisibilityLevel.PRIVATE);
    VisibilityLevel fieldLevel = userVis.getOrDefault(fieldKey, VisibilityLevel.PRIVATE);
    if (overall == VisibilityLevel.PRIVATE || fieldLevel == VisibilityLevel.PRIVATE) {
      return false;
    }
    if (!allowedLevels.contains(overall) || !allowedLevels.contains(fieldLevel)) {
      return false;
    }
    return itemLevel == null
        || (itemLevel != VisibilityLevel.PRIVATE && allowedLevels.contains(itemLevel));
  }

  private SafeLoadResult<Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>>>
      loadVisibilitiesSafely(List<UUID> userIds) {
    if (userIds.isEmpty()) {
      return new SafeLoadResult<>(Map.of(), false);
    }
    try {
      return new SafeLoadResult<>(preferencesService.getEffectiveVisibilityMaps(userIds), false);
    } catch (RuntimeException ex) {
      log.warn("Preferences service unavailable during directory composition: {}", ex.getMessage());
      return new SafeLoadResult<>(Map.of(), true);
    }
  }

  private SafeLoadResult<Map<UUID, UserProfessionalProfileResponse>> loadProfilesSafely(
      List<UUID> userIds) {
    if (userIds.isEmpty()) {
      return new SafeLoadResult<>(Map.of(), false);
    }
    try {
      return new SafeLoadResult<>(professionalService.getProfilesBatch(userIds), false);
    } catch (RuntimeException ex) {
      log.warn(
          "Professional service unavailable during directory composition: {}", ex.getMessage());
      return new SafeLoadResult<>(Map.of(), true);
    }
  }

  private Map<UUID, List<ProfileFileResponse>> loadFilesSafely(List<UUID> userIds) {
    if (userIds.isEmpty()) {
      return Map.of();
    }
    try {
      return profileFileService.getAvailableFilesBatch(userIds);
    } catch (RuntimeException ex) {
      log.warn("Storage service unavailable during directory composition: {}", ex.getMessage());
      return Map.of();
    }
  }

  private void auditProfileView(
      String requesterSubject,
      UUID targetUserId,
      UUID organizationId,
      UUID projectId,
      String correlationId) {
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("targetUserId", targetUserId.toString());
    if (organizationId != null) {
      metadata.put("organizationId", organizationId.toString());
    }
    if (projectId != null) {
      metadata.put("projectId", projectId.toString());
    }
    auditService.recordSuccess(
        new AuditRecordCommand(
            requesterSubject,
            AuditActorType.USER,
            "DIRECTORY_PROFILE_VIEWED",
            "USER_IDENTITY",
            targetUserId.toString(),
            "Directory profile accessed",
            null,
            metadata,
            correlationId));
  }

  private static void validateSearchCriteria(DirectorySearchCriteria criteria) {
    if (criteria.q() != null && !criteria.q().isBlank()) {
      String clean = criteria.q().strip();
      if (clean.length() < MIN_QUERY_LENGTH) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR,
            "Search query q must contain at least " + MIN_QUERY_LENGTH + " characters");
      }
      if (clean.contains("*") || clean.contains("%")) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR, "Wildcard characters are not allowed in query q");
      }
    }
  }

  private static boolean hasProfessionalFilters(DirectorySearchCriteria criteria) {
    return (criteria.skills() != null && !criteria.skills().isEmpty())
        || (criteria.languages() != null && !criteria.languages().isEmpty())
        || (criteria.certification() != null && !criteria.certification().isBlank())
        || (criteria.education() != null && !criteria.education().isBlank())
        || criteria.availability() != null;
  }

  private static Set<UUID> intersectIds(Set<UUID> existing, Set<UUID> additional) {
    if (existing == null) {
      return new HashSet<>(additional);
    }
    Set<UUID> result = new HashSet<>(existing);
    result.retainAll(additional);
    return result;
  }

  private record ResolvedAccessContext(
      UserIdentityResponse targetIdentity,
      boolean privileged,
      Set<VisibilityLevel> allowedLevels) {}

  private record SafeLoadResult<T>(T data, boolean degraded) {}
}

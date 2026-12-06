package fr.ece.identity_service.professional.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.VerificationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.professional.dtos.request.CertificationCreateRequest;
import fr.ece.identity_service.professional.dtos.request.CertificationUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.CertificationVerificationRequest;
import fr.ece.identity_service.professional.dtos.request.ProfessionalProfilePatchRequest;
import fr.ece.identity_service.professional.dtos.request.ProfessionalProfilePutRequest;
import fr.ece.identity_service.professional.dtos.request.UserAvailabilityPutRequest;
import fr.ece.identity_service.professional.dtos.request.UserEducationCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserEducationUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserLanguageAddRequest;
import fr.ece.identity_service.professional.dtos.request.UserLanguageUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalExperienceCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalExperienceUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalLinkCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalLinkUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserSkillAddRequest;
import fr.ece.identity_service.professional.dtos.request.UserSkillUpdateRequest;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.professional.dtos.response.LanguageCatalogResponse;
import fr.ece.identity_service.professional.dtos.response.SkillCatalogResponse;
import fr.ece.identity_service.professional.dtos.response.UserAvailabilityResponse;
import fr.ece.identity_service.professional.dtos.response.UserEducationResponse;
import fr.ece.identity_service.professional.dtos.response.UserLanguageResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalExperienceResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalLinkResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalProfileResponse;
import fr.ece.identity_service.professional.dtos.response.UserSkillResponse;
import fr.ece.identity_service.professional.entities.Certification;
import fr.ece.identity_service.professional.entities.Language;
import fr.ece.identity_service.professional.entities.Skill;
import fr.ece.identity_service.professional.entities.UserAvailabilityHistory;
import fr.ece.identity_service.professional.entities.UserEducation;
import fr.ece.identity_service.professional.entities.UserLanguage;
import fr.ece.identity_service.professional.entities.UserProfessionalExperience;
import fr.ece.identity_service.professional.entities.UserProfessionalLink;
import fr.ece.identity_service.professional.entities.UserProfessionalProfile;
import fr.ece.identity_service.professional.entities.UserSkill;
import fr.ece.identity_service.professional.mapper.ProfessionalMapper;
import fr.ece.identity_service.professional.repository.CertificationRepository;
import fr.ece.identity_service.professional.repository.LanguageRepository;
import fr.ece.identity_service.professional.repository.SkillRepository;
import fr.ece.identity_service.professional.repository.UserAvailabilityHistoryRepository;
import fr.ece.identity_service.professional.repository.UserEducationRepository;
import fr.ece.identity_service.professional.repository.UserLanguageRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalExperienceRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalLinkRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalProfileRepository;
import fr.ece.identity_service.professional.repository.UserSkillRepository;
import fr.ece.identity_service.professional.services.ProfessionalService;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implémentation métier du module {@code professional} (`PRO-001`..`PRO-017`) : cohérence des
 * dates, URLs HTTP(S), séparation stricte déclaré/vérifié, historique de disponibilité et
 * chargement ensembliste sans N+1 pour `directory`.
 */
@Service
@RequiredArgsConstructor
public class ProfessionalServiceProvider implements ProfessionalService {

  private final UserIdentityService userIdentityService;
  private final UserProfessionalProfileRepository profileRepository;
  private final SkillRepository skillRepository;
  private final UserSkillRepository userSkillRepository;
  private final UserProfessionalExperienceRepository experienceRepository;
  private final CertificationRepository certificationRepository;
  private final UserEducationRepository educationRepository;
  private final LanguageRepository languageRepository;
  private final UserLanguageRepository userLanguageRepository;
  private final UserAvailabilityHistoryRepository availabilityRepository;
  private final UserProfessionalLinkRepository linkRepository;
  private final ProfessionalMapper mapper;
  private final AuditService auditService;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public UserProfessionalProfileResponse getMyProfile(
      String keycloakSubject, boolean includeArchived) {
    UserIdentityAccountView identity = activeIdentity(keycloakSubject);
    return assembleSingleProfile(identity.id(), includeArchived);
  }

  @Override
  @Transactional
  public UserProfessionalProfileResponse replaceMyProfile(
      String keycloakSubject, ProfessionalProfilePutRequest request, String correlationId) {
    UserIdentityAccountView identity = activeIdentity(keycloakSubject);
    Instant now = Instant.now(clock);
    UserProfessionalProfile entity =
        profileRepository
            .findByUserIdentityId(identity.id())
            .orElseGet(
                () ->
                    UserProfessionalProfile.builder()
                        .userIdentityId(identity.id())
                        .createdAt(now)
                        .build());

    entity.setHeadline(trimToNull(request.headline()));
    entity.setSummary(trimToNull(request.summary()));
    entity.setYearsOfExperience(request.yearsOfExperience());
    entity.setCity(trimToNull(request.city()));
    entity.setCountry(trimToNull(request.country()));
    entity.setPresentationPreferences(copyPresentationMap(request.presentationPreferences()));
    entity.setVisibility(defaultVisibility(request.visibility()));
    entity.setUpdatedAt(now);
    profileRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_PROFILE_UPDATED",
        "USER_PROFESSIONAL_PROFILE",
        identity.id().toString(),
        "User replaced general professional profile",
        Map.of("visibility", entity.getVisibility().name()),
        correlationId);
    return assembleSingleProfile(identity.id(), false);
  }

  @Override
  @Transactional
  public UserProfessionalProfileResponse patchMyProfile(
      String keycloakSubject, ProfessionalProfilePatchRequest request, String correlationId) {
    UserIdentityAccountView identity = activeIdentity(keycloakSubject);
    Instant now = Instant.now(clock);
    UserProfessionalProfile entity =
        profileRepository
            .findByUserIdentityId(identity.id())
            .orElseGet(
                () ->
                    UserProfessionalProfile.builder()
                        .userIdentityId(identity.id())
                        .visibility(VisibilityLevel.PRIVATE)
                        .createdAt(now)
                        .build());

    if (request.headline() != null) {
      entity.setHeadline(trimToNull(request.headline()));
    }
    if (request.summary() != null) {
      entity.setSummary(trimToNull(request.summary()));
    }
    if (request.yearsOfExperience() != null) {
      entity.setYearsOfExperience(request.yearsOfExperience());
    }
    if (request.city() != null) {
      entity.setCity(trimToNull(request.city()));
    }
    if (request.country() != null) {
      entity.setCountry(trimToNull(request.country()));
    }
    if (request.presentationPreferences() != null) {
      entity.setPresentationPreferences(copyPresentationMap(request.presentationPreferences()));
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (entity.getVisibility() == null) {
      entity.setVisibility(VisibilityLevel.PRIVATE);
    }
    entity.setUpdatedAt(now);
    profileRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_PROFILE_UPDATED",
        "USER_PROFESSIONAL_PROFILE",
        identity.id().toString(),
        "User updated general professional profile",
        Map.of("visibility", entity.getVisibility().name()),
        correlationId);
    return assembleSingleProfile(identity.id(), false);
  }

  @Override
  @Transactional(readOnly = true)
  public List<SkillCatalogResponse> listSkillCatalog() {
    return skillRepository.findAllByOrderByCategoryAscNameAsc().stream()
        .map(mapper::toSkillCatalogResponse)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<UserSkillResponse> listMySkills(String keycloakSubject, boolean includeArchived) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return userSkillRepository.findByIdentityWithSkill(identityId, includeArchived).stream()
        .map(mapper::toUserSkillResponse)
        .toList();
  }

  @Override
  @Transactional
  public UserSkillResponse addMySkill(
      String keycloakSubject, UserSkillAddRequest request, String correlationId) {
    UserIdentityAccountView identity = activeIdentity(keycloakSubject);
    Instant now = Instant.now(clock);
    Skill skill = resolveOrCreateSkill(identity.id(), request, now);

    Optional<UserSkill> existingOpt =
        userSkillRepository.findByIdentityAndSkillId(identity.id(), skill.getId());
    if (existingOpt.isPresent() && existingOpt.get().getDeletedAt() == null) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Skill already declared on profile: " + skill.getCode());
    }

    UserSkill entity =
        existingOpt.orElseGet(
            () ->
                UserSkill.builder()
                    .userIdentityId(identity.id())
                    .skill(skill)
                    .createdAt(now)
                    .build());
    entity.setLevel(request.level());
    entity.setYearsOfExperience(request.yearsOfExperience());
    entity.setVisibility(defaultVisibility(request.visibility()));
    entity.setArchived(false);
    entity.setDeletedAt(null);
    entity.setUpdatedAt(now);

    UserSkill saved = userSkillRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_CREATED",
        "USER_SKILL",
        saved.getId().toString(),
        "User added skill",
        Map.of("resourceType", "SKILL", "resourceId", saved.getId().toString()),
        correlationId);
    return mapper.toUserSkillResponse(saved);
  }

  @Override
  @Transactional
  public UserSkillResponse updateMySkill(
      String keycloakSubject, UUID skillId, UserSkillUpdateRequest request, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserSkill entity =
        userSkillRepository
            .findByIdentityAndSkillId(identityId, skillId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User skill not found"));

    if (request.level() != null) {
      entity.setLevel(request.level());
    }
    if (request.yearsOfExperience() != null) {
      entity.setYearsOfExperience(request.yearsOfExperience());
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (request.archived() != null) {
      entity.setArchived(request.archived());
    }
    entity.setUpdatedAt(Instant.now(clock));

    UserSkill saved = userSkillRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_UPDATED",
        "USER_SKILL",
        saved.getId().toString(),
        "User updated skill",
        Map.of(
            "resourceType",
            "SKILL",
            "resourceId",
            saved.getId().toString(),
            "archived",
            saved.isArchived()),
        correlationId);
    return mapper.toUserSkillResponse(saved);
  }

  @Override
  @Transactional
  public void deleteMySkill(String keycloakSubject, UUID skillId, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserSkill entity =
        userSkillRepository
            .findByIdentityAndSkillId(identityId, skillId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User skill not found"));

    Instant now = Instant.now(clock);
    entity.setArchived(true);
    entity.setDeletedAt(now);
    entity.setUpdatedAt(now);
    userSkillRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_DELETED",
        "USER_SKILL",
        entity.getId().toString(),
        "User logically deleted skill",
        Map.of("resourceType", "SKILL", "resourceId", entity.getId().toString()),
        correlationId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UserProfessionalExperienceResponse> listMyExperiences(
      String keycloakSubject, boolean includeArchived) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return experienceRepository.findByIdentity(identityId, includeArchived).stream()
        .map(mapper::toExperienceResponse)
        .toList();
  }

  @Override
  @Transactional
  public UserProfessionalExperienceResponse addMyExperience(
      String keycloakSubject,
      UserProfessionalExperienceCreateRequest request,
      String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    boolean currentRole = Boolean.TRUE.equals(request.currentRole());
    validateExperienceDates(request.startDate(), request.endDate(), currentRole);

    Instant now = Instant.now(clock);
    UserProfessionalExperience saved =
        experienceRepository.save(
            UserProfessionalExperience.builder()
                .userIdentityId(identityId)
                .employer(request.employer().strip())
                .jobTitle(request.jobTitle().strip())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .currentRole(currentRole)
                .description(trimToNull(request.description()))
                .location(trimToNull(request.location()))
                .visibility(defaultVisibility(request.visibility()))
                .archived(false)
                .createdAt(now)
                .updatedAt(now)
                .build());

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_CREATED",
        "USER_PROFESSIONAL_EXPERIENCE",
        saved.getId().toString(),
        "User added professional experience",
        Map.of("resourceType", "EXPERIENCE", "resourceId", saved.getId().toString()),
        correlationId);
    return mapper.toExperienceResponse(saved);
  }

  @Override
  @Transactional
  public UserProfessionalExperienceResponse updateMyExperience(
      String keycloakSubject,
      UUID experienceId,
      UserProfessionalExperienceUpdateRequest request,
      String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserProfessionalExperience entity =
        experienceRepository
            .findByIdAndUserIdentityId(experienceId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Experience not found"));

    if (request.employer() != null) {
      entity.setEmployer(requireNotBlank(request.employer(), "employer"));
    }
    if (request.jobTitle() != null) {
      entity.setJobTitle(requireNotBlank(request.jobTitle(), "jobTitle"));
    }
    LocalDate targetStart =
        request.startDate() != null ? request.startDate() : entity.getStartDate();
    LocalDate targetEnd = request.endDate() != null ? request.endDate() : entity.getEndDate();
    boolean targetCurrent =
        request.currentRole() != null ? request.currentRole() : entity.isCurrentRole();
    if (Boolean.TRUE.equals(request.currentRole()) && request.endDate() == null) {
      targetEnd = null;
    }
    validateExperienceDates(targetStart, targetEnd, targetCurrent);

    entity.setStartDate(targetStart);
    entity.setEndDate(targetEnd);
    entity.setCurrentRole(targetCurrent);
    if (request.description() != null) {
      entity.setDescription(trimToNull(request.description()));
    }
    if (request.location() != null) {
      entity.setLocation(trimToNull(request.location()));
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (request.archived() != null) {
      entity.setArchived(request.archived());
    }
    entity.setUpdatedAt(Instant.now(clock));

    UserProfessionalExperience saved = experienceRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_UPDATED",
        "USER_PROFESSIONAL_EXPERIENCE",
        saved.getId().toString(),
        "User updated professional experience",
        Map.of(
            "resourceType",
            "EXPERIENCE",
            "resourceId",
            saved.getId().toString(),
            "archived",
            saved.isArchived()),
        correlationId);
    return mapper.toExperienceResponse(saved);
  }

  @Override
  @Transactional
  public void deleteMyExperience(String keycloakSubject, UUID experienceId, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserProfessionalExperience entity =
        experienceRepository
            .findByIdAndUserIdentityId(experienceId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Experience not found"));

    Instant now = Instant.now(clock);
    entity.setArchived(true);
    entity.setDeletedAt(now);
    entity.setUpdatedAt(now);
    experienceRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_DELETED",
        "USER_PROFESSIONAL_EXPERIENCE",
        entity.getId().toString(),
        "User archived/deleted professional experience",
        Map.of("resourceType", "EXPERIENCE", "resourceId", entity.getId().toString()),
        correlationId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<CertificationResponse> listMyCertifications(
      String keycloakSubject, boolean includeArchived) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return certificationRepository.findByIdentity(identityId, includeArchived).stream()
        .map(mapper::toCertificationResponse)
        .toList();
  }

  @Override
  @Transactional
  public CertificationResponse addMyCertification(
      String keycloakSubject, CertificationCreateRequest request, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    validateDateOrder(request.obtainedAt(), request.expiresAt(), "expiresAt", "obtainedAt");

    Instant now = Instant.now(clock);
    Certification saved =
        certificationRepository.save(
            Certification.builder()
                .userIdentityId(identityId)
                .name(request.name().strip())
                .issuingOrganization(request.issuingOrganization().strip())
                .credentialReference(trimToNull(request.credentialReference()))
                .obtainedAt(request.obtainedAt())
                .expiresAt(request.expiresAt())
                .verificationStatus(VerificationStatus.DECLARED)
                .visibility(defaultVisibility(request.visibility()))
                .archived(false)
                .createdAt(now)
                .updatedAt(now)
                .build());

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_CREATED",
        "CERTIFICATION",
        saved.getId().toString(),
        "User declared certification",
        Map.of("resourceType", "CERTIFICATION", "certificationId", saved.getId().toString()),
        correlationId);
    return mapper.toCertificationResponse(saved);
  }

  @Override
  @Transactional
  public CertificationResponse updateMyCertification(
      String keycloakSubject,
      UUID certificationId,
      CertificationUpdateRequest request,
      String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    Certification entity =
        certificationRepository
            .findByIdAndUserIdentityId(certificationId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Certification not found"));

    boolean coreMetadataModified = false;
    if (request.name() != null) {
      entity.setName(requireNotBlank(request.name(), "name"));
      coreMetadataModified = true;
    }
    if (request.issuingOrganization() != null) {
      entity.setIssuingOrganization(
          requireNotBlank(request.issuingOrganization(), "issuingOrganization"));
      coreMetadataModified = true;
    }
    if (request.credentialReference() != null) {
      entity.setCredentialReference(trimToNull(request.credentialReference()));
      coreMetadataModified = true;
    }
    LocalDate targetObtained =
        request.obtainedAt() != null ? request.obtainedAt() : entity.getObtainedAt();
    LocalDate targetExpires =
        request.expiresAt() != null ? request.expiresAt() : entity.getExpiresAt();
    validateDateOrder(targetObtained, targetExpires, "expiresAt", "obtainedAt");
    if (request.obtainedAt() != null || request.expiresAt() != null) {
      entity.setObtainedAt(targetObtained);
      entity.setExpiresAt(targetExpires);
      coreMetadataModified = true;
    }
    if (coreMetadataModified && entity.getVerificationStatus() == VerificationStatus.VERIFIED) {
      // PRO-017 : toute modification par le déclarant d'une certification vérifiée repasse à
      // DECLARED.
      entity.setVerificationStatus(VerificationStatus.DECLARED);
      entity.setVerifiedAt(null);
      entity.setVerifiedBy(null);
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (request.archived() != null) {
      entity.setArchived(request.archived());
    }
    entity.setUpdatedAt(Instant.now(clock));

    Certification saved = certificationRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_UPDATED",
        "CERTIFICATION",
        saved.getId().toString(),
        "User updated certification",
        Map.of(
            "certificationId",
            saved.getId().toString(),
            "verificationStatus",
            saved.getVerificationStatus().name()),
        correlationId);
    return mapper.toCertificationResponse(saved);
  }

  @Override
  @Transactional
  public void deleteMyCertification(
      String keycloakSubject, UUID certificationId, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    Certification entity =
        certificationRepository
            .findByIdAndUserIdentityId(certificationId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Certification not found"));

    Instant now = Instant.now(clock);
    entity.setArchived(true);
    entity.setDeletedAt(now);
    entity.setUpdatedAt(now);
    certificationRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_DELETED",
        "CERTIFICATION",
        entity.getId().toString(),
        "User logically deleted certification",
        Map.of("certificationId", entity.getId().toString()),
        correlationId);
  }

  @Override
  @Transactional
  public CertificationResponse verifyUserCertification(
      UUID targetUserId,
      UUID certificationId,
      CertificationVerificationRequest request,
      String actorSubject,
      String correlationId) {
    userIdentityService.getAccountViewById(targetUserId);
    Certification entity =
        certificationRepository
            .findByIdAndUserIdentityId(certificationId, targetUserId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Certification not found"));

    VerificationStatus targetStatus = request.verificationStatus();
    if (targetStatus == VerificationStatus.DECLARED) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "Administrative verification status must be PENDING_VERIFICATION, VERIFIED, REJECTED or EXPIRED");
    }

    Instant now = Instant.now(clock);
    UUID verifierIdentityId =
        actorSubject != null
            ? userIdentityService
                .findAccountViewByKeycloakSubject(actorSubject)
                .map(UserIdentityAccountView::id)
                .orElse(null)
            : null;

    entity.setVerificationStatus(targetStatus);
    if (targetStatus == VerificationStatus.VERIFIED) {
      entity.setVerifiedAt(now);
      entity.setVerifiedBy(verifierIdentityId);
    } else {
      entity.setVerifiedAt(null);
      entity.setVerifiedBy(null);
    }
    entity.setUpdatedAt(now);
    Certification saved = certificationRepository.save(entity);

    recordAudit(
        actorSubject != null ? actorSubject : "SYSTEM",
        "CERTIFICATION_VERIFICATION_UPDATED",
        "CERTIFICATION",
        saved.getId().toString(),
        trimToNull(request.comment()) != null
            ? request.comment().strip()
            : "Administrative certification verification updated",
        Map.of(
            "targetUserId",
            targetUserId.toString(),
            "certificationId",
            saved.getId().toString(),
            "verificationStatus",
            saved.getVerificationStatus().name()),
        correlationId);
    return mapper.toCertificationResponse(saved);
  }

  @Override
  @Transactional
  public CertificationResponse attachProofFile(
      UUID userIdentityId, UUID certificationId, UUID proofFileId, String correlationId) {
    Certification entity =
        certificationRepository
            .findByIdAndUserIdentityId(certificationId, userIdentityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Certification not found"));
    entity.setProofFileId(proofFileId);
    if (entity.getVerificationStatus() == VerificationStatus.DECLARED) {
      entity.setVerificationStatus(VerificationStatus.PENDING_VERIFICATION);
    }
    entity.setUpdatedAt(Instant.now(clock));
    Certification saved = certificationRepository.save(entity);

    recordAudit(
        userIdentityId.toString(),
        "CERTIFICATION_PROOF_ATTACHED",
        "CERTIFICATION",
        saved.getId().toString(),
        "Proof file attached to certification",
        Map.of("certificationId", saved.getId().toString(), "proofFileId", proofFileId.toString()),
        correlationId);
    return mapper.toCertificationResponse(saved);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UserEducationResponse> listMyEducations(
      String keycloakSubject, boolean includeArchived) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return educationRepository.findByIdentity(identityId, includeArchived).stream()
        .map(mapper::toEducationResponse)
        .toList();
  }

  @Override
  @Transactional
  public UserEducationResponse addMyEducation(
      String keycloakSubject, UserEducationCreateRequest request, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    validateDateOrder(request.startDate(), request.endDate(), "endDate", "startDate");

    Instant now = Instant.now(clock);
    UserEducation saved =
        educationRepository.save(
            UserEducation.builder()
                .userIdentityId(identityId)
                .institution(request.institution().strip())
                .degree(request.degree().strip())
                .fieldOfStudy(trimToNull(request.fieldOfStudy()))
                .startDate(request.startDate())
                .endDate(request.endDate())
                .status(request.status())
                .visibility(defaultVisibility(request.visibility()))
                .archived(false)
                .createdAt(now)
                .updatedAt(now)
                .build());

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_CREATED",
        "USER_EDUCATION",
        saved.getId().toString(),
        "User added education entry",
        Map.of("resourceType", "EDUCATION", "resourceId", saved.getId().toString()),
        correlationId);
    return mapper.toEducationResponse(saved);
  }

  @Override
  @Transactional
  public UserEducationResponse updateMyEducation(
      String keycloakSubject,
      UUID educationId,
      UserEducationUpdateRequest request,
      String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserEducation entity =
        educationRepository
            .findByIdAndUserIdentityId(educationId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Education entry not found"));

    if (request.institution() != null) {
      entity.setInstitution(requireNotBlank(request.institution(), "institution"));
    }
    if (request.degree() != null) {
      entity.setDegree(requireNotBlank(request.degree(), "degree"));
    }
    if (request.fieldOfStudy() != null) {
      entity.setFieldOfStudy(trimToNull(request.fieldOfStudy()));
    }
    LocalDate targetStart =
        request.startDate() != null ? request.startDate() : entity.getStartDate();
    LocalDate targetEnd = request.endDate() != null ? request.endDate() : entity.getEndDate();
    validateDateOrder(targetStart, targetEnd, "endDate", "startDate");
    entity.setStartDate(targetStart);
    entity.setEndDate(targetEnd);
    if (request.status() != null) {
      entity.setStatus(request.status());
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (request.archived() != null) {
      entity.setArchived(request.archived());
    }
    entity.setUpdatedAt(Instant.now(clock));

    UserEducation saved = educationRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_UPDATED",
        "USER_EDUCATION",
        saved.getId().toString(),
        "User updated education entry",
        Map.of(
            "resourceType",
            "EDUCATION",
            "resourceId",
            saved.getId().toString(),
            "archived",
            saved.isArchived()),
        correlationId);
    return mapper.toEducationResponse(saved);
  }

  @Override
  @Transactional
  public void deleteMyEducation(String keycloakSubject, UUID educationId, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserEducation entity =
        educationRepository
            .findByIdAndUserIdentityId(educationId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Education entry not found"));

    Instant now = Instant.now(clock);
    entity.setArchived(true);
    entity.setDeletedAt(now);
    entity.setUpdatedAt(now);
    educationRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_DELETED",
        "USER_EDUCATION",
        entity.getId().toString(),
        "User logically deleted education entry",
        Map.of("resourceType", "EDUCATION", "resourceId", entity.getId().toString()),
        correlationId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<LanguageCatalogResponse> listLanguageCatalog() {
    return languageRepository.findAllByOrderByNameAsc().stream()
        .map(mapper::toLanguageCatalogResponse)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<UserLanguageResponse> listMyLanguages(
      String keycloakSubject, boolean includeArchived) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return userLanguageRepository.findByIdentityWithLanguage(identityId, includeArchived).stream()
        .map(mapper::toUserLanguageResponse)
        .toList();
  }

  @Override
  @Transactional
  public UserLanguageResponse addMyLanguage(
      String keycloakSubject, UserLanguageAddRequest request, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    Language language = resolveLanguage(request);

    Optional<UserLanguage> existingOpt =
        userLanguageRepository.findByIdentityAndLanguageId(identityId, language.getId());
    if (existingOpt.isPresent() && existingOpt.get().getDeletedAt() == null) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Language already declared on profile: " + language.getIsoCode());
    }

    Instant now = Instant.now(clock);
    UserLanguage entity =
        existingOpt.orElseGet(
            () ->
                UserLanguage.builder()
                    .userIdentityId(identityId)
                    .language(language)
                    .createdAt(now)
                    .build());
    entity.setProficiency(request.proficiency());
    entity.setVisibility(defaultVisibility(request.visibility()));
    entity.setArchived(false);
    entity.setDeletedAt(null);
    entity.setUpdatedAt(now);

    UserLanguage saved = userLanguageRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_CREATED",
        "USER_LANGUAGE",
        saved.getId().toString(),
        "User added language",
        Map.of("resourceType", "LANGUAGE", "resourceId", saved.getId().toString()),
        correlationId);
    return mapper.toUserLanguageResponse(saved);
  }

  @Override
  @Transactional
  public UserLanguageResponse updateMyLanguage(
      String keycloakSubject,
      UUID languageId,
      UserLanguageUpdateRequest request,
      String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserLanguage entity =
        userLanguageRepository
            .findByIdentityAndLanguageId(identityId, languageId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User language not found"));

    if (request.proficiency() != null) {
      entity.setProficiency(request.proficiency());
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (request.archived() != null) {
      entity.setArchived(request.archived());
    }
    entity.setUpdatedAt(Instant.now(clock));

    UserLanguage saved = userLanguageRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_UPDATED",
        "USER_LANGUAGE",
        saved.getId().toString(),
        "User updated language",
        Map.of(
            "resourceType",
            "LANGUAGE",
            "resourceId",
            saved.getId().toString(),
            "archived",
            saved.isArchived()),
        correlationId);
    return mapper.toUserLanguageResponse(saved);
  }

  @Override
  @Transactional
  public void deleteMyLanguage(String keycloakSubject, UUID languageId, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserLanguage entity =
        userLanguageRepository
            .findByIdentityAndLanguageId(identityId, languageId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User language not found"));

    Instant now = Instant.now(clock);
    entity.setArchived(true);
    entity.setDeletedAt(now);
    entity.setUpdatedAt(now);
    userLanguageRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_DELETED",
        "USER_LANGUAGE",
        entity.getId().toString(),
        "User logically deleted language",
        Map.of("resourceType", "LANGUAGE", "resourceId", entity.getId().toString()),
        correlationId);
  }

  @Override
  @Transactional(readOnly = true)
  public UserAvailabilityResponse getMyCurrentAvailability(String keycloakSubject) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserAvailabilityHistory current =
        availabilityRepository
            .findByUserIdentityIdAndCurrentEntryTrue(identityId)
            .orElseThrow(
                () ->
                    new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "No availability declared yet"));
    return mapper.toAvailabilityResponse(current);
  }

  @Override
  @Transactional
  public UserAvailabilityResponse putMyAvailability(
      String keycloakSubject, UserAvailabilityPutRequest request, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    validateDateOrder(request.startDate(), request.endDate(), "endDate", "startDate");

    Instant now = Instant.now(clock);
    availabilityRepository
        .findByUserIdentityIdAndCurrentEntryTrue(identityId)
        .ifPresent(
            previous -> {
              previous.setCurrentEntry(false);
              if (previous.getEndDate() == null
                  && !request.startDate().isBefore(previous.getStartDate())) {
                previous.setEndDate(request.startDate());
              }
              previous.setUpdatedAt(now);
              availabilityRepository.save(previous);
            });

    UserAvailabilityHistory saved =
        availabilityRepository.save(
            UserAvailabilityHistory.builder()
                .userIdentityId(identityId)
                .status(request.status())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .allocationPercent(request.allocationPercent())
                .note(trimToNull(request.note()))
                .currentEntry(true)
                .visibility(defaultVisibility(request.visibility()))
                .createdAt(now)
                .updatedAt(now)
                .build());

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_AVAILABILITY_UPDATED",
        "USER_AVAILABILITY_HISTORY",
        saved.getId().toString(),
        "User updated availability period",
        Map.of("status", saved.getStatus().name(), "resourceId", saved.getId().toString()),
        correlationId);
    return mapper.toAvailabilityResponse(saved);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UserAvailabilityResponse> listMyAvailabilityHistory(String keycloakSubject) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return availabilityRepository
        .findAllByUserIdentityIdOrderByStartDateDescCreatedAtDesc(identityId)
        .stream()
        .map(mapper::toAvailabilityResponse)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<UserProfessionalLinkResponse> listMyLinks(
      String keycloakSubject, boolean includeArchived) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    return linkRepository.findByIdentity(identityId, includeArchived).stream()
        .map(mapper::toLinkResponse)
        .toList();
  }

  @Override
  @Transactional
  public UserProfessionalLinkResponse addMyLink(
      String keycloakSubject, UserProfessionalLinkCreateRequest request, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    String validatedUrl = validateHttpUrl(request.url());
    Instant now = Instant.now(clock);

    UserProfessionalLink saved =
        linkRepository.save(
            UserProfessionalLink.builder()
                .userIdentityId(identityId)
                .linkType(request.linkType())
                .label(trimToNull(request.label()))
                .url(validatedUrl)
                .visibility(defaultVisibility(request.visibility()))
                .archived(false)
                .createdAt(now)
                .updatedAt(now)
                .build());

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_CREATED",
        "USER_PROFESSIONAL_LINK",
        saved.getId().toString(),
        "User added professional link",
        Map.of("resourceType", "LINK", "resourceId", saved.getId().toString()),
        correlationId);
    return mapper.toLinkResponse(saved);
  }

  @Override
  @Transactional
  public UserProfessionalLinkResponse updateMyLink(
      String keycloakSubject,
      UUID linkId,
      UserProfessionalLinkUpdateRequest request,
      String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserProfessionalLink entity =
        linkRepository
            .findByIdAndUserIdentityId(linkId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () ->
                    new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Professional link not found"));

    if (request.linkType() != null) {
      entity.setLinkType(request.linkType());
    }
    if (request.label() != null) {
      entity.setLabel(trimToNull(request.label()));
    }
    if (request.url() != null) {
      entity.setUrl(validateHttpUrl(request.url()));
    }
    if (request.visibility() != null) {
      entity.setVisibility(request.visibility());
    }
    if (request.archived() != null) {
      entity.setArchived(request.archived());
    }
    entity.setUpdatedAt(Instant.now(clock));

    UserProfessionalLink saved = linkRepository.save(entity);
    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_UPDATED",
        "USER_PROFESSIONAL_LINK",
        saved.getId().toString(),
        "User updated professional link",
        Map.of(
            "resourceType",
            "LINK",
            "resourceId",
            saved.getId().toString(),
            "archived",
            saved.isArchived()),
        correlationId);
    return mapper.toLinkResponse(saved);
  }

  @Override
  @Transactional
  public void deleteMyLink(String keycloakSubject, UUID linkId, String correlationId) {
    UUID identityId = activeIdentity(keycloakSubject).id();
    UserProfessionalLink entity =
        linkRepository
            .findByIdAndUserIdentityId(linkId, identityId)
            .filter(item -> item.getDeletedAt() == null)
            .orElseThrow(
                () ->
                    new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Professional link not found"));

    Instant now = Instant.now(clock);
    entity.setArchived(true);
    entity.setDeletedAt(now);
    entity.setUpdatedAt(now);
    linkRepository.save(entity);

    recordAudit(
        keycloakSubject,
        "PROFESSIONAL_ITEM_DELETED",
        "USER_PROFESSIONAL_LINK",
        entity.getId().toString(),
        "User logically deleted professional link",
        Map.of("resourceType", "LINK", "resourceId", entity.getId().toString()),
        correlationId);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, UserProfessionalProfileResponse> getProfilesBatch(
      Collection<UUID> userIdentityIds) {
    if (userIdentityIds == null || userIdentityIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Set<UUID> ids = new HashSet<>(userIdentityIds);

    Map<UUID, UserProfessionalProfile> profiles = new HashMap<>();
    profileRepository
        .findAllByUserIdentityIdIn(ids)
        .forEach(p -> profiles.put(p.getUserIdentityId(), p));

    Map<UUID, UserAvailabilityResponse> availabilities = new HashMap<>();
    availabilityRepository
        .findAllByUserIdentityIdInAndCurrentEntryTrue(ids)
        .forEach(a -> availabilities.put(a.getUserIdentityId(), mapper.toAvailabilityResponse(a)));

    Map<UUID, List<UserSkillResponse>> skillsByUser = new HashMap<>();
    userSkillRepository
        .findAllActiveByUserIdentityIdIn(ids)
        .forEach(
            s ->
                skillsByUser
                    .computeIfAbsent(s.getUserIdentityId(), ignored -> new ArrayList<>())
                    .add(mapper.toUserSkillResponse(s)));

    Map<UUID, List<UserProfessionalExperienceResponse>> experiencesByUser = new HashMap<>();
    experienceRepository
        .findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalseOrderByStartDateDesc(ids)
        .forEach(
            e ->
                experiencesByUser
                    .computeIfAbsent(e.getUserIdentityId(), ignored -> new ArrayList<>())
                    .add(mapper.toExperienceResponse(e)));

    Map<UUID, List<CertificationResponse>> certificationsByUser = new HashMap<>();
    certificationRepository
        .findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalseOrderByObtainedAtDesc(ids)
        .forEach(
            c ->
                certificationsByUser
                    .computeIfAbsent(c.getUserIdentityId(), ignored -> new ArrayList<>())
                    .add(mapper.toCertificationResponse(c)));

    Map<UUID, List<UserEducationResponse>> educationsByUser = new HashMap<>();
    educationRepository
        .findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalseOrderByStartDateDesc(ids)
        .forEach(
            ed ->
                educationsByUser
                    .computeIfAbsent(ed.getUserIdentityId(), ignored -> new ArrayList<>())
                    .add(mapper.toEducationResponse(ed)));

    Map<UUID, List<UserLanguageResponse>> languagesByUser = new HashMap<>();
    userLanguageRepository
        .findAllActiveByUserIdentityIdIn(ids)
        .forEach(
            l ->
                languagesByUser
                    .computeIfAbsent(l.getUserIdentityId(), ignored -> new ArrayList<>())
                    .add(mapper.toUserLanguageResponse(l)));

    Map<UUID, List<UserProfessionalLinkResponse>> linksByUser = new HashMap<>();
    linkRepository
        .findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalse(ids)
        .forEach(
            link ->
                linksByUser
                    .computeIfAbsent(link.getUserIdentityId(), ignored -> new ArrayList<>())
                    .add(mapper.toLinkResponse(link)));

    Map<UUID, UserProfessionalProfileResponse> result = new LinkedHashMap<>();
    for (UUID userId : ids) {
      UserProfessionalProfile profile = profiles.get(userId);
      result.put(
          userId,
          new UserProfessionalProfileResponse(
              profile != null ? profile.getId() : null,
              userId,
              profile != null ? profile.getHeadline() : null,
              profile != null ? profile.getSummary() : null,
              profile != null ? profile.getYearsOfExperience() : null,
              profile != null ? profile.getCity() : null,
              profile != null ? profile.getCountry() : null,
              profile != null ? profile.getPresentationPreferences() : null,
              profile != null ? profile.getVisibility() : VisibilityLevel.PRIVATE,
              availabilities.get(userId),
              List.copyOf(skillsByUser.getOrDefault(userId, List.of())),
              List.copyOf(experiencesByUser.getOrDefault(userId, List.of())),
              List.copyOf(certificationsByUser.getOrDefault(userId, List.of())),
              List.copyOf(educationsByUser.getOrDefault(userId, List.of())),
              List.copyOf(languagesByUser.getOrDefault(userId, List.of())),
              List.copyOf(linksByUser.getOrDefault(userId, List.of())),
              profile != null ? profile.getCreatedAt() : null,
              profile != null ? profile.getUpdatedAt() : null));
    }
    return result;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Set<UUID>> findMatchingUserIds(
      Collection<String> skillCodes,
      Collection<String> languageIsoCodes,
      String certificationQuery,
      String educationQuery,
      AvailabilityStatus availabilityStatus,
      Set<VisibilityLevel> allowedVisibilities) {
    List<String> normalizedSkills =
        skillCodes == null
            ? List.of()
            : skillCodes.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.strip().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
    List<String> normalizedLanguages =
        languageIsoCodes == null
            ? List.of()
            : languageIsoCodes.stream()
                .filter(l -> l != null && !l.isBlank())
                .map(l -> l.strip().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    String cleanCert = trimToNull(certificationQuery);
    String cleanEdu = trimToNull(educationQuery);

    if (normalizedSkills.isEmpty()
        && normalizedLanguages.isEmpty()
        && cleanCert == null
        && cleanEdu == null
        && availabilityStatus == null) {
      return Optional.empty();
    }
    if (allowedVisibilities == null || allowedVisibilities.isEmpty()) {
      return Optional.of(Set.of());
    }

    Set<UUID> intersection = null;
    if (!normalizedSkills.isEmpty()) {
      intersection =
          intersect(
              intersection,
              userSkillRepository.findUserIdsMatchingAllSkills(
                  normalizedSkills, allowedVisibilities, normalizedSkills.size()));
    }
    if (!normalizedLanguages.isEmpty()) {
      intersection =
          intersect(
              intersection,
              userLanguageRepository.findUserIdsMatchingAllLanguages(
                  normalizedLanguages, allowedVisibilities, normalizedLanguages.size()));
    }
    if (cleanCert != null) {
      String pattern = "%" + escapeLike(cleanCert.toLowerCase(Locale.ROOT)) + "%";
      intersection =
          intersect(
              intersection,
              certificationRepository.findUserIdsMatchingCertificationName(
                  pattern, allowedVisibilities));
    }
    if (cleanEdu != null) {
      String pattern = "%" + escapeLike(cleanEdu.toLowerCase(Locale.ROOT)) + "%";
      intersection =
          intersect(
              intersection,
              educationRepository.findUserIdsMatchingEducation(pattern, allowedVisibilities));
    }
    if (availabilityStatus != null) {
      intersection =
          intersect(
              intersection,
              availabilityRepository.findUserIdsWithCurrentAvailability(
                  availabilityStatus, allowedVisibilities));
    }
    return Optional.of(intersection != null ? Collections.unmodifiableSet(intersection) : Set.of());
  }

  private static Set<UUID> intersect(Set<UUID> current, List<UUID> matched) {
    Set<UUID> matchedSet = new HashSet<>(matched);
    if (current == null) {
      return matchedSet;
    }
    current.retainAll(matchedSet);
    return current;
  }

  private static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  private UserProfessionalProfileResponse assembleSingleProfile(
      UUID userIdentityId, boolean includeArchived) {
    Optional<UserProfessionalProfile> profileOpt =
        profileRepository.findByUserIdentityId(userIdentityId);
    UserAvailabilityResponse currentAvailability =
        availabilityRepository
            .findByUserIdentityIdAndCurrentEntryTrue(userIdentityId)
            .map(mapper::toAvailabilityResponse)
            .orElse(null);

    List<UserSkillResponse> skills =
        userSkillRepository.findByIdentityWithSkill(userIdentityId, includeArchived).stream()
            .map(mapper::toUserSkillResponse)
            .toList();
    List<UserProfessionalExperienceResponse> experiences =
        experienceRepository.findByIdentity(userIdentityId, includeArchived).stream()
            .map(mapper::toExperienceResponse)
            .toList();
    List<CertificationResponse> certifications =
        certificationRepository.findByIdentity(userIdentityId, includeArchived).stream()
            .map(mapper::toCertificationResponse)
            .toList();
    List<UserEducationResponse> educations =
        educationRepository.findByIdentity(userIdentityId, includeArchived).stream()
            .map(mapper::toEducationResponse)
            .toList();
    List<UserLanguageResponse> languages =
        userLanguageRepository.findByIdentityWithLanguage(userIdentityId, includeArchived).stream()
            .map(mapper::toUserLanguageResponse)
            .toList();
    List<UserProfessionalLinkResponse> links =
        linkRepository.findByIdentity(userIdentityId, includeArchived).stream()
            .map(mapper::toLinkResponse)
            .toList();

    UserProfessionalProfile profile = profileOpt.orElse(null);
    return new UserProfessionalProfileResponse(
        profile != null ? profile.getId() : null,
        userIdentityId,
        profile != null ? profile.getHeadline() : null,
        profile != null ? profile.getSummary() : null,
        profile != null ? profile.getYearsOfExperience() : null,
        profile != null ? profile.getCity() : null,
        profile != null ? profile.getCountry() : null,
        profile != null ? profile.getPresentationPreferences() : null,
        profile != null ? profile.getVisibility() : VisibilityLevel.PRIVATE,
        currentAvailability,
        skills,
        experiences,
        certifications,
        educations,
        languages,
        links,
        profile != null ? profile.getCreatedAt() : null,
        profile != null ? profile.getUpdatedAt() : null);
  }

  private UserIdentityAccountView activeIdentity(String keycloakSubject) {
    return userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
  }

  private Skill resolveOrCreateSkill(
      UUID creatorIdentityId, UserSkillAddRequest request, Instant now) {
    if (request.skillId() != null) {
      return skillRepository
          .findById(request.skillId())
          .orElseThrow(
              () ->
                  new ApiException(
                      ErrorCode.RESOURCE_NOT_FOUND,
                      "Skill not found in catalog: " + request.skillId()));
    }
    if (request.skillCode() != null && !request.skillCode().isBlank()) {
      String code = request.skillCode().strip().toUpperCase(Locale.ROOT);
      return skillRepository
          .findByCodeIgnoreCase(code)
          .orElseThrow(
              () ->
                  new ApiException(
                      ErrorCode.RESOURCE_NOT_FOUND, "Skill code not found in catalog: " + code));
    }
    if (request.customSkillName() == null || request.customSkillName().isBlank()) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "One of skillId, skillCode or customSkillName must be provided");
    }

    String cleanName = request.customSkillName().strip();
    String normalizedCode =
        cleanName.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
    if (normalizedCode.isBlank()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid customSkillName");
    }
    if (normalizedCode.length() > 80) {
      normalizedCode = normalizedCode.substring(0, 80);
    }

    String finalCode = normalizedCode;
    String category =
        request.customSkillCategory() != null && !request.customSkillCategory().isBlank()
            ? request.customSkillCategory().strip().toUpperCase(Locale.ROOT)
            : "CUSTOM";

    return skillRepository
        .findByCodeIgnoreCase(finalCode)
        .orElseGet(
            () ->
                skillRepository.save(
                    Skill.builder()
                        .code(finalCode)
                        .name(cleanName)
                        .category(category)
                        .custom(true)
                        .createdByIdentityId(creatorIdentityId)
                        .createdAt(now)
                        .build()));
  }

  private Language resolveLanguage(UserLanguageAddRequest request) {
    if (request.languageId() != null) {
      return languageRepository
          .findById(request.languageId())
          .orElseThrow(
              () ->
                  new ApiException(
                      ErrorCode.RESOURCE_NOT_FOUND,
                      "Language not found in catalog: " + request.languageId()));
    }
    if (request.isoCode() != null && !request.isoCode().isBlank()) {
      String iso = request.isoCode().strip().toLowerCase(Locale.ROOT);
      return languageRepository
          .findByIsoCodeIgnoreCase(iso)
          .orElseThrow(
              () ->
                  new ApiException(
                      ErrorCode.RESOURCE_NOT_FOUND,
                      "Language isoCode not found in catalog: " + iso));
    }
    throw new ApiException(
        ErrorCode.VALIDATION_ERROR, "Either languageId or isoCode must be provided");
  }

  private void recordAudit(
      String actorId,
      String action,
      String targetType,
      String targetId,
      String reason,
      Map<String, Object> afterData,
      String correlationId) {
    auditService.recordSuccess(
        new AuditRecordCommand(
            actorId,
            AuditActorType.USER,
            action,
            targetType,
            targetId,
            reason,
            null,
            afterData,
            correlationId));
  }

  private static void validateExperienceDates(
      LocalDate startDate, LocalDate endDate, boolean currentRole) {
    if (currentRole && endDate != null) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "endDate must be null when currentRole is true");
    }
    validateDateOrder(startDate, endDate, "endDate", "startDate");
  }

  private static void validateDateOrder(
      LocalDate start, LocalDate end, String endField, String startField) {
    if (start != null && end != null && end.isBefore(start)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, endField + " must not precede " + startField);
    }
  }

  private static String validateHttpUrl(String rawUrl) {
    String clean = trimToNull(rawUrl);
    if (clean == null) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "URL must not be blank");
    }
    try {
      URI uri = URI.create(clean);
      String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
      if ((!"http".equals(scheme) && !"https".equals(scheme))
          || uri.getHost() == null
          || uri.getHost().isBlank()) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR, "URL must be a valid HTTP or HTTPS address");
      }
      return uri.toString();
    } catch (IllegalArgumentException ex) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Malformed URL");
    }
  }

  private static VisibilityLevel defaultVisibility(VisibilityLevel requested) {
    return requested != null ? requested : VisibilityLevel.PRIVATE;
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.strip();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static String requireNotBlank(String value, String fieldName) {
    String trimmed = trimToNull(value);
    if (trimmed == null) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, fieldName + " must not be blank");
    }
    return trimmed;
  }

  private static Map<String, Object> copyPresentationMap(Map<String, Object> source) {
    return source == null ? null : new LinkedHashMap<>(source);
  }
}

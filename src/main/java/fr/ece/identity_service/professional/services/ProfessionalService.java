package fr.ece.identity_service.professional.services;

import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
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
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Contrat métier du module {@code professional} (`PRO-001`..`PRO-017`). */
public interface ProfessionalService {

  UserProfessionalProfileResponse getMyProfile(String keycloakSubject, boolean includeArchived);

  UserProfessionalProfileResponse replaceMyProfile(
      String keycloakSubject, ProfessionalProfilePutRequest request, String correlationId);

  UserProfessionalProfileResponse patchMyProfile(
      String keycloakSubject, ProfessionalProfilePatchRequest request, String correlationId);

  List<SkillCatalogResponse> listSkillCatalog();

  List<UserSkillResponse> listMySkills(String keycloakSubject, boolean includeArchived);

  UserSkillResponse addMySkill(
      String keycloakSubject, UserSkillAddRequest request, String correlationId);

  UserSkillResponse updateMySkill(
      String keycloakSubject, UUID skillId, UserSkillUpdateRequest request, String correlationId);

  void deleteMySkill(String keycloakSubject, UUID skillId, String correlationId);

  List<UserProfessionalExperienceResponse> listMyExperiences(
      String keycloakSubject, boolean includeArchived);

  UserProfessionalExperienceResponse addMyExperience(
      String keycloakSubject,
      UserProfessionalExperienceCreateRequest request,
      String correlationId);

  UserProfessionalExperienceResponse updateMyExperience(
      String keycloakSubject,
      UUID experienceId,
      UserProfessionalExperienceUpdateRequest request,
      String correlationId);

  void deleteMyExperience(String keycloakSubject, UUID experienceId, String correlationId);

  List<CertificationResponse> listMyCertifications(String keycloakSubject, boolean includeArchived);

  CertificationResponse addMyCertification(
      String keycloakSubject, CertificationCreateRequest request, String correlationId);

  CertificationResponse updateMyCertification(
      String keycloakSubject,
      UUID certificationId,
      CertificationUpdateRequest request,
      String correlationId);

  void deleteMyCertification(String keycloakSubject, UUID certificationId, String correlationId);

  CertificationResponse verifyUserCertification(
      UUID targetUserId,
      UUID certificationId,
      CertificationVerificationRequest request,
      String actorSubject,
      String correlationId);

  /** Point d'association en sens unique depuis {@code storage} (I10). */
  CertificationResponse attachProofFile(
      UUID userIdentityId, UUID certificationId, UUID proofFileId, String correlationId);

  List<UserEducationResponse> listMyEducations(String keycloakSubject, boolean includeArchived);

  UserEducationResponse addMyEducation(
      String keycloakSubject, UserEducationCreateRequest request, String correlationId);

  UserEducationResponse updateMyEducation(
      String keycloakSubject,
      UUID educationId,
      UserEducationUpdateRequest request,
      String correlationId);

  void deleteMyEducation(String keycloakSubject, UUID educationId, String correlationId);

  List<LanguageCatalogResponse> listLanguageCatalog();

  List<UserLanguageResponse> listMyLanguages(String keycloakSubject, boolean includeArchived);

  UserLanguageResponse addMyLanguage(
      String keycloakSubject, UserLanguageAddRequest request, String correlationId);

  UserLanguageResponse updateMyLanguage(
      String keycloakSubject,
      UUID languageId,
      UserLanguageUpdateRequest request,
      String correlationId);

  void deleteMyLanguage(String keycloakSubject, UUID languageId, String correlationId);

  UserAvailabilityResponse getMyCurrentAvailability(String keycloakSubject);

  UserAvailabilityResponse putMyAvailability(
      String keycloakSubject, UserAvailabilityPutRequest request, String correlationId);

  List<UserAvailabilityResponse> listMyAvailabilityHistory(String keycloakSubject);

  List<UserProfessionalLinkResponse> listMyLinks(String keycloakSubject, boolean includeArchived);

  UserProfessionalLinkResponse addMyLink(
      String keycloakSubject, UserProfessionalLinkCreateRequest request, String correlationId);

  UserProfessionalLinkResponse updateMyLink(
      String keycloakSubject,
      UUID linkId,
      UserProfessionalLinkUpdateRequest request,
      String correlationId);

  void deleteMyLink(String keycloakSubject, UUID linkId, String correlationId);

  /** Chargement ensembliste des profils professionnels sans N+1 pour I11 (`directory`, C3). */
  Map<UUID, UserProfessionalProfileResponse> getProfilesBatch(Collection<UUID> userIdentityIds);

  /**
   * Retourne les IDs correspondant à l'intersection des critères professionnels visibles, ou {@code
   * Optional.empty()} si aucun critère professionnel n'a été demandé (`DIR-002`..`008`).
   */
  Optional<Set<UUID>> findMatchingUserIds(
      Collection<String> skillCodes,
      Collection<String> languageIsoCodes,
      String certificationQuery,
      String educationQuery,
      AvailabilityStatus availabilityStatus,
      Set<VisibilityLevel> allowedVisibilities);
}

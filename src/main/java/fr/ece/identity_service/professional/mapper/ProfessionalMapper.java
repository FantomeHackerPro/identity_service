package fr.ece.identity_service.professional.mapper;

import fr.ece.identity_service.enums.VerificationStatus;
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
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Mapper MapStruct centralisé du module {@code professional}. */
@Mapper(componentModel = "spring", imports = VerificationStatus.class)
public interface ProfessionalMapper {

  SkillCatalogResponse toSkillCatalogResponse(Skill skill);

  LanguageCatalogResponse toLanguageCatalogResponse(Language language);

  @Mapping(target = "skillId", source = "skill.id")
  @Mapping(target = "skillCode", source = "skill.code")
  @Mapping(target = "skillName", source = "skill.name")
  @Mapping(target = "category", source = "skill.category")
  @Mapping(target = "customSkill", source = "skill.custom")
  UserSkillResponse toUserSkillResponse(UserSkill entity);

  UserProfessionalExperienceResponse toExperienceResponse(UserProfessionalExperience entity);

  @Mapping(
      target = "verified",
      expression = "java(entity.getVerificationStatus() == VerificationStatus.VERIFIED)")
  CertificationResponse toCertificationResponse(Certification entity);

  UserEducationResponse toEducationResponse(UserEducation entity);

  @Mapping(target = "languageId", source = "language.id")
  @Mapping(target = "isoCode", source = "language.isoCode")
  @Mapping(target = "languageName", source = "language.name")
  UserLanguageResponse toUserLanguageResponse(UserLanguage entity);

  UserAvailabilityResponse toAvailabilityResponse(UserAvailabilityHistory entity);

  UserProfessionalLinkResponse toLinkResponse(UserProfessionalLink entity);

  @Mapping(target = "id", source = "profile.id")
  @Mapping(target = "userId", source = "profile.userIdentityId")
  @Mapping(target = "createdAt", source = "profile.createdAt")
  @Mapping(target = "updatedAt", source = "profile.updatedAt")
  @Mapping(target = "visibility", source = "profile.visibility")
  UserProfessionalProfileResponse toProfileResponse(
      UserProfessionalProfile profile,
      UserAvailabilityResponse currentAvailability,
      List<UserSkillResponse> skills,
      List<UserProfessionalExperienceResponse> experiences,
      List<CertificationResponse> certifications,
      List<UserEducationResponse> educations,
      List<UserLanguageResponse> languages,
      List<UserProfessionalLinkResponse> links);
}

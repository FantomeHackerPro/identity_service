package fr.ece.identity_service.directory.dtos.response;

import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.professional.dtos.response.UserAvailabilityResponse;
import fr.ece.identity_service.professional.dtos.response.UserEducationResponse;
import fr.ece.identity_service.professional.dtos.response.UserLanguageResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalExperienceResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalLinkResponse;
import fr.ece.identity_service.professional.dtos.response.UserSkillResponse;
import java.util.List;
import java.util.UUID;

/**
 * Vue professionnelle filtrée selon les règles de visibilité et le contexte autorisé (`DIR-008`,
 * `DIR-012`, `DIR-015`).
 */
public record DirectoryProfessionalProfileResponse(
    UUID userId,
    String headline,
    String summary,
    Integer yearsOfExperience,
    String city,
    String country,
    UserAvailabilityResponse currentAvailability,
    List<UserSkillResponse> skills,
    List<UserProfessionalExperienceResponse> experiences,
    List<CertificationResponse> certifications,
    List<UserEducationResponse> educations,
    List<UserLanguageResponse> languages,
    List<UserProfessionalLinkResponse> links,
    boolean partialDueToDependencyDegradation) {}

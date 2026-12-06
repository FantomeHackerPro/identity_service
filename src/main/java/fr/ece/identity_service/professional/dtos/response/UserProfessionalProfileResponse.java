package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Profil professionnel complet ou agrégé d'un utilisateur (`GET/PUT/PATCH /professional/me`). */
public record UserProfessionalProfileResponse(
    UUID id,
    UUID userId,
    String headline,
    String summary,
    Integer yearsOfExperience,
    String city,
    String country,
    Map<String, Object> presentationPreferences,
    VisibilityLevel visibility,
    UserAvailabilityResponse currentAvailability,
    List<UserSkillResponse> skills,
    List<UserProfessionalExperienceResponse> experiences,
    List<CertificationResponse> certifications,
    List<UserEducationResponse> educations,
    List<UserLanguageResponse> languages,
    List<UserProfessionalLinkResponse> links,
    Instant createdAt,
    Instant updatedAt) {}

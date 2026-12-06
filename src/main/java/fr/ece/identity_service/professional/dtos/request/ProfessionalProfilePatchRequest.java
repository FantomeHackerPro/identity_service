package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Requête de mise à jour partielle des informations générales professionnelles (`PATCH
 * /api/v1/professional/me`, `PRO-010`).
 */
public record ProfessionalProfilePatchRequest(
    @Size(max = 160) String headline,
    @Size(max = 2000) String summary,
    @Min(0) @Max(80) Integer yearsOfExperience,
    @Size(max = 120) String city,
    @Size(max = 120) String country,
    Map<String, Object> presentationPreferences,
    VisibilityLevel visibility) {}

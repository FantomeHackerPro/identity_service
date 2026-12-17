package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.SkillLevel;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Mise à jour partielle ou archivage d'une compétence utilisateur. */
public record UserSkillUpdateRequest(
    SkillLevel level,
    @Min(0) @Max(80) Integer yearsOfExperience,
    VisibilityLevel visibility,
    Boolean archived) {}

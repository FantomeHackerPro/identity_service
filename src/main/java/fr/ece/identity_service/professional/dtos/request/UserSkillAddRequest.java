package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.SkillLevel;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Ajout d'une compétence issue du catalogue ({@code skillId} / {@code skillCode}) ou personnalisée
 * ({@code customSkillName}, `PRO-001`..`PRO-003`).
 */
public record UserSkillAddRequest(
    UUID skillId,
    @Size(max = 80) String skillCode,
    @Size(max = 120) String customSkillName,
    @Size(max = 80) String customSkillCategory,
    @NotNull SkillLevel level,
    @Min(0) @Max(80) Integer yearsOfExperience,
    VisibilityLevel visibility) {}

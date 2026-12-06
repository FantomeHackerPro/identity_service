package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.SkillLevel;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.util.UUID;

/** Compétence déclarée d'un utilisateur (`PRO-001`..`PRO-003`). */
public record UserSkillResponse(
    UUID id,
    UUID skillId,
    String skillCode,
    String skillName,
    String category,
    boolean customSkill,
    SkillLevel level,
    Integer yearsOfExperience,
    VisibilityLevel visibility,
    boolean archived,
    Instant createdAt,
    Instant updatedAt) {}

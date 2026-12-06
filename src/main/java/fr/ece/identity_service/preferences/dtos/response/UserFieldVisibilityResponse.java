package fr.ece.identity_service.preferences.dtos.response;

import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;

/** Règle de visibilité effective pour un champ donné (`PRE-003`..`PRE-010`). */
public record UserFieldVisibilityResponse(
    VisibilityFieldKey fieldKey,
    VisibilityLevel visibility,
    boolean defaultApplied,
    Instant updatedAt) {}

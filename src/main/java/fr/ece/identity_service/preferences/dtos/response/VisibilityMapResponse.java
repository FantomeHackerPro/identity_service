package fr.ece.identity_service.preferences.dtos.response;

import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Vue consolidée de la visibilité d'un utilisateur (toutes clés résolues avec repli `PRIVATE`). */
public record VisibilityMapResponse(
    UUID userId,
    VisibilityLevel overallVisibility,
    Map<VisibilityFieldKey, VisibilityLevel> effectiveRules,
    List<UserFieldVisibilityResponse> rules) {}

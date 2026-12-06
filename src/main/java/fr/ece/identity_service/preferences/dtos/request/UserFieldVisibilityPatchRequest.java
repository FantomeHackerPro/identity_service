package fr.ece.identity_service.preferences.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Requête de mise à jour de visibilité d'un champ (`PATCH
 * /api/v1/preferences/me/visibility/{fieldKey}`).
 */
public record UserFieldVisibilityPatchRequest(@NotBlank @Size(max = 20) String visibility) {}

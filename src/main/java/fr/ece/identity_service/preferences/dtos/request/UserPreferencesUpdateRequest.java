package fr.ece.identity_service.preferences.dtos.request;

import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Requête de mise à jour partielle des préférences générales ({@code PATCH
 * /api/v1/preferences/me}). Aucun identifiant ou champ technique n'est accepté (anti
 * mass-assignment).
 */
public record UserPreferencesUpdateRequest(
    @Size(max = 20) String preferredLocale,
    Map<String, Map<String, Boolean>> notificationSettings) {}

package fr.ece.identity_service.preferences.dtos.response;

import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Réponse API représentant les préférences utilisateur résolues (`PRE-001`, `PRE-002`). */
public record UserPreferencesResponse(
    UUID id,
    UUID userId,
    String preferredLocale,
    Map<String, Map<String, Boolean>> notificationSettings,
    NotificationSyncStatus notificationSyncStatus,
    Instant createdAt,
    Instant updatedAt) {}

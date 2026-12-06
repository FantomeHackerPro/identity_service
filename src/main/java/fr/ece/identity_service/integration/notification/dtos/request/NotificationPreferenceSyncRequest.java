package fr.ece.identity_service.integration.notification.dtos.request;

import java.util.Map;
import java.util.UUID;

/**
 * Requête de synchronisation des préférences de notification vers Notification Service (`PRE-002`,
 * `DEC-PRE-01`).
 */
public record NotificationPreferenceSyncRequest(
    UUID userId, String preferredLocale, Map<String, Map<String, Boolean>> notificationSettings) {}

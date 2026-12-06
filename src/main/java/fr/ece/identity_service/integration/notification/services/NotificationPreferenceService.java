package fr.ece.identity_service.integration.notification.services;

import fr.ece.identity_service.integration.notification.dtos.request.NotificationPreferenceSyncRequest;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;

/**
 * Interface de coordination avec Notification Service (`PRE-002`, `DEC-PRE-01`). Permet d'isoler le
 * contrat externe tant qu'il n'est pas figé en production (`C6`).
 */
public interface NotificationPreferenceService {

  NotificationSyncStatus syncPreferences(NotificationPreferenceSyncRequest request);
}

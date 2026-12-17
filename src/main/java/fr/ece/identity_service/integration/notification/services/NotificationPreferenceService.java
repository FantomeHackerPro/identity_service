package fr.ece.identity_service.integration.notification.services;

import fr.ece.identity_service.integration.notification.dtos.request.NotificationPreferenceSyncRequest;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;

/**
 * Interface de coordination avec Notification Service. Permet d'isoler le contrat externe tant
 * qu'il n'est pas figé en production.
 */
public interface NotificationPreferenceService {

  NotificationSyncStatus syncPreferences(NotificationPreferenceSyncRequest request);
}

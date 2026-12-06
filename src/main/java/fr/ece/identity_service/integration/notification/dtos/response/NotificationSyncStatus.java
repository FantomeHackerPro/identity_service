package fr.ece.identity_service.integration.notification.dtos.response;

/** Résultat d'une coordination vers Notification Service (`DEC-PRE-01`, conflit C6). */
public enum NotificationSyncStatus {
  SYNCED,
  SKIPPED_DISABLED
}

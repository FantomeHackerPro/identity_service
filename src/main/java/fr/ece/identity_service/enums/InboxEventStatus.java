package fr.ece.identity_service.enums;

/** Statuts de traitement d'un événement reçu dans l'Inbox persistante ({@code inbox_event}). */
public enum InboxEventStatus {
  RECEIVED,
  PROCESSED,
  FAILED
}

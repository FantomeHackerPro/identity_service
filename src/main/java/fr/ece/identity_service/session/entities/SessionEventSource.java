package fr.ece.identity_service.session.entities;

/** Origine d'un événement de session. */
public enum SessionEventSource {
  KEYCLOAK,
  IDENTITY_SERVICE,
  ADMIN_ACTION,
  SYSTEM
}

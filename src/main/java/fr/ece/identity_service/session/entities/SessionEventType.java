package fr.ece.identity_service.session.entities;

/** Types d'événements applicatifs de session. */
public enum SessionEventType {
  LOGIN,
  LOGOUT,
  SESSION_CREATED,
  SESSION_REVOKED,
  SESSION_EXPIRED,
  SESSION_SYNCED,
  SESSION_REVOCATION_FAILED,
  SESSION_STATE_UNKNOWN,
  CREDENTIAL_UPDATED
}

package fr.ece.identity_service.session.entities;

/** États de la projection locale d'une session. */
public enum SessionStatus {
  ACTIVE,
  EXPIRED,
  REVOKED,
  TERMINATED,
  UNKNOWN
}

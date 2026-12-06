package fr.ece.identity_service.session.entities;

/** États de la projection locale d'une session (`SES-012`). */
public enum SessionStatus {
  ACTIVE,
  EXPIRED,
  REVOKED,
  UNKNOWN
}

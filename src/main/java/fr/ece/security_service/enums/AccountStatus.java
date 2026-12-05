package fr.ece.security_service.enums;

/** Statuts du cycle de vie applicatif d'une identité ASPEN au MVP (PRD §10). */
public enum AccountStatus {
  PENDING_VERIFICATION,
  ACTIVE,
  SUSPENDED,
  DISABLED,
  DELETED,
  ANONYMIZED
}

package fr.ece.identity_service.enums;

/** Statuts du cycle de vie applicatif d'une identité ASPEN. */
public enum AccountStatus {
  PENDING_VERIFICATION,
  ACTIVE,
  SUSPENDED,
  DISABLED,
  DELETED,
  ANONYMIZED
}

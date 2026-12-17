package fr.ece.identity_service.enums;

/** Code de raison stable renvoyé par Security Service. */
public enum ReasonCode {
  ALLOWED,
  MISSING_PERMISSION,
  UNKNOWN_ACTION,
  INCOHERENT_SCOPE,
  ACCOUNT_INACTIVE,
  ACCOUNT_STATUS_UNAVAILABLE
}

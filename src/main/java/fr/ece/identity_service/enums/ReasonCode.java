package fr.ece.identity_service.enums;

/**
 * Code de raison stable renvoyé par Security Service (contrat OpenAPI « ASPEN Security Service API
 * » v1, PRD d'intégration §6.3).
 */
public enum ReasonCode {
  ALLOWED,
  MISSING_PERMISSION,
  UNKNOWN_ACTION,
  INCOHERENT_SCOPE,
  ACCOUNT_INACTIVE,
  ACCOUNT_STATUS_UNAVAILABLE
}

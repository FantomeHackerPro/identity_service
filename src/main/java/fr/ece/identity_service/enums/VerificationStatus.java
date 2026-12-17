package fr.ece.identity_service.enums;

/** État de vérification d'une certification. */
public enum VerificationStatus {
  DECLARED,
  PENDING_VERIFICATION,
  VERIFIED,
  REJECTED,
  EXPIRED
}

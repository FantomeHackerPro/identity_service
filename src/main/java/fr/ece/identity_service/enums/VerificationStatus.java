package fr.ece.identity_service.enums;

/** État de vérification d'une certification (`PRO-006`, `PRO-013`, `PRO-017`, `DEC-PRO-01`). */
public enum VerificationStatus {
  DECLARED,
  PENDING_VERIFICATION,
  VERIFIED,
  REJECTED,
  EXPIRED
}

package fr.ece.identity_service.enums;

/** Cycle d'état d'un fichier géré par le module {@code storage} (`STO-009`). */
public enum ProfileFileStatus {
  INITIATED,
  UPLOADED,
  VERIFIED,
  AVAILABLE,
  REJECTED,
  DELETED,
  FAILED
}

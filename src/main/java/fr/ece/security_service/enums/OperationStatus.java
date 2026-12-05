package fr.ece.security_service.enums;

/** Statuts d'exécution d'une {@code account_operation} (PRD §23). */
public enum OperationStatus {
  PENDING,
  PROCESSING,
  COMPLETED,
  FAILED,
  CANCELLED
}

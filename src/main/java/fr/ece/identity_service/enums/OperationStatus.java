package fr.ece.identity_service.enums;

/** Statuts d'exécution d'une {@code account_operation}. */
public enum OperationStatus {
  PENDING,
  PROCESSING,
  COMPLETED,
  FAILED,
  CANCELLED
}

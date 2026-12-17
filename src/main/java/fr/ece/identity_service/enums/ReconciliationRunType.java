package fr.ece.identity_service.enums;

/** Type d'exécution d'un moteur de réconciliation ({@code ASP-ID-INC-11-001..003}). */
public enum ReconciliationRunType {
  /** Identités modifiées depuis la dernière exécution complète ou incrémentale. */
  INCREMENTAL,
  /** Balayage complet planifié de toutes les identités répliquées. */
  FULL,
  /** Réconciliation ciblée sur une identité ASPEN donnée. */
  TARGETED
}

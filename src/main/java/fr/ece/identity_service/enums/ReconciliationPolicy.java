package fr.ece.identity_service.enums;

/**
 * Politique de résolution appliquée à une divergence ({@code ASP-ID-INC-11-006/010}) : correction
 * automatique depuis la source d'autorité, revue humaine, escalade ou blocage des corrections
 * automatiques dangereuses.
 */
public enum ReconciliationPolicy {
  /** Correction automatique : la source d'autorité (Identity DB) est répliquée vers Keycloak. */
  AUTO_FIX_LOCAL,
  /** Conflit sensible soumis à une validation humaine avant toute correction. */
  HUMAN_REVIEW,
  /** Conflit de sécurité escaladé vers Security Service / exploitation. */
  ESCALATE_SECURITY,
  /** Correction automatique dangereuse : jamais appliquée automatiquement. */
  BLOCK_AUTO_FIX
}

package fr.ece.identity_service.enums;

/** Décision humaine sur une divergence ({@code ASP-ID-INC-11-008/013}). */
public enum ReconciliationDecision {
  /** La valeur locale (source d'autorité Identity) est appliquée côté Keycloak. */
  APPLY_LOCAL,
  /** La valeur distante Keycloak est appliquée localement (attributs non sensibles uniquement). */
  APPLY_REMOTE,
  /** Divergence classée sans correction (acceptée/documentée). */
  IGNORE
}

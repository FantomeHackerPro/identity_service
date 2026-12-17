package fr.ece.identity_service.enums;

/**
 * Statut d'une divergence ({@code ASP-ID-INC-11-005..013}) : {@code OPEN} détectée en attente de
 * traitement, {@code AUTO_RESOLVED} corrigée automatiquement, {@code AUTO_FIX_FAILED} tentative
 * automatique en échec, {@code PENDING_HUMAN} soumise à validation humaine, {@code ESCALATED}
 * escaladée (conflit de sécurité / lien distant absent), {@code BLOCKED} correction automatique
 * dangereuse empêchée, {@code RESOLVED} tranchée manuellement.
 */
public enum ReconciliationDivergenceStatus {
  OPEN,
  AUTO_RESOLVED,
  AUTO_FIX_FAILED,
  PENDING_HUMAN,
  ESCALATED,
  BLOCKED,
  RESOLVED
}

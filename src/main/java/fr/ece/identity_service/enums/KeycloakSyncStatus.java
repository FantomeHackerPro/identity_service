package fr.ece.identity_service.enums;

/**
 * État de synchronisation des attributs répliqués vers Keycloak ({@code ASP-ID-INC-08-008/013},
 * {@code LOT-ID-08}). Persisté sur {@code user_identity.keycloak_sync_status}.
 */
public enum KeycloakSyncStatus {
  /** Répliques Keycloak à jour avec la source {@code IDENTITY_DB}. */
  SYNCED,
  /** Modification locale en attente de réplication vers Keycloak. */
  PENDING,
  /** Dernière tentative de réplication vers Keycloak en échec (réconciliation {@code INC-11}). */
  FAILED
}

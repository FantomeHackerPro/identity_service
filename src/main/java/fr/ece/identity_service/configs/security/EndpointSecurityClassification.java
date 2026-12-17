package fr.ece.identity_service.configs.security;

/**
 * Classification de sécurité normative appliquée à chaque endpoint exposé par Identity Service
 * ({@code ASP-ID-INC-05-002}, {@code RG-ID-INC-05-001}).
 */
public enum EndpointSecurityClassification {
  /** Endpoint explicitement public (sonde santé, documentation OpenAPI en profil local). */
  PUBLIC,
  /**
   * Opération self-service de l'utilisateur sur son propre compte, exemptée d'évaluation centrale
   * Security Service mais soumise au JWT valide et aux contrôles métier locaux.
   */
  SELF_SERVICE_EXEMPTED,
  /**
   * Endpoint protégé soumis au JWT valide, au statut {@code ACTIVE} et à l'évaluation centralisée
   * Security Service via {@code @PreAuthorize} (fail closed).
   */
  PROTECTED_PERMISSION,
  /**
   * Endpoint interne service-à-service authentifié par jeton technique Keycloak et restreint par
   * liste blanche explicite de {@code client_id}/{@code azp}.
   */
  INTERNAL_SERVICE,
  /** Endpoint d'observabilité/infrastructure protégé par authentification JWT. */
  INFRASTRUCTURE_AUTHENTICATED
}

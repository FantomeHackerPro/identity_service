package fr.ece.identity_service.configs.security;

/**
 * SPI transverse permettant à la couche sécurité de vérifier si un sujet Keycloak correspond à un
 * compte local bloqué (non {@code ACTIVE}), sans coupler {@code configs} aux modules métier.
 */
@FunctionalInterface
public interface ActiveAccountChecker {

  /**
   * Indique si le compte associé au {@code keycloakSubject} existe localement dans un statut non
   * actif.
   */
  boolean isAccountBlocked(String keycloakSubject);
}

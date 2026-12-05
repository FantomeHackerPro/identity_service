package fr.ece.security_service.integration.security.services;

import org.springframework.security.core.Authentication;

/**
 * Contrat d'intégration avec Security Service (PRD §3, §19, DEC-OPEN-03). Un JWT valide ne suffit
 * pas : toute opération sensible interroge ce service en stratégie fail-closed.
 */
public interface SecurityDecisionService {

  /**
   * Interroge Security Service pour savoir si {@code subject} détient {@code permission} sur {@code
   * resourceId} (optionnel).
   *
   * @throws fr.ece.security_service.configs.exception.ApiException 503 si Security Service est
   *     indisponible
   */
  boolean isAuthorized(String subject, String permission, String resourceId);

  /** Méthode utilitaire SpEL pour {@code @PreAuthorize} sans identifiant de ressource cible. */
  default boolean hasPermission(Authentication authentication, String permission) {
    return hasPermission(authentication, permission, null);
  }

  /** Méthode utilitaire SpEL pour {@code @PreAuthorize} avec identifiant de ressource cible. */
  default boolean hasPermission(
      Authentication authentication, String permission, String resourceId) {
    if (authentication == null || !authentication.isAuthenticated()) {
      return false;
    }
    String subject = authentication.getName();
    if (subject == null || subject.isBlank()) {
      return false;
    }
    return isAuthorized(subject, permission, resourceId);
  }
}

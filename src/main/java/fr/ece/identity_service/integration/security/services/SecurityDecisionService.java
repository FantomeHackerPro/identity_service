package fr.ece.identity_service.integration.security.services;

import org.springframework.security.core.Authentication;

/**
 * Contrat d'intégration avec Security Service (PRD §3, §19, DEC-OPEN-03). Un JWT valide ne suffit
 * pas : toute opération sensible interroge ce service en stratégie fail-closed.
 */
public interface SecurityDecisionService {

  /**
   * Interroge Security Service pour savoir si {@code actorId} détient {@code permission} sur {@code
   * resourceId} (optionnel).
   *
   * @param actorId identifiant d'acteur déjà résolu depuis un JWT validé (jamais une valeur du
   *     frontend) — SEC-INT-F-004
   * @throws fr.ece.identity_service.configs.exception.ApiException 503 si Security Service est
   *     indisponible
   */
  boolean isAuthorized(String actorId, String permission, String resourceId);

  /** Méthode utilitaire SpEL pour {@code @PreAuthorize} sans identifiant de ressource cible. */
  default boolean hasPermission(Authentication authentication, String permission) {
    return hasPermission(authentication, permission, null);
  }

  /**
   * Méthode utilitaire SpEL pour {@code @PreAuthorize} avec identifiant de ressource cible.
   *
   * <p>L'{@code actorId} est résolu via {@link ActorIdResolver} depuis le JWT validé ; toute
   * irrésolution entraîne un refus (fail closed).
   */
  boolean hasPermission(Authentication authentication, String permission, String resourceId);
}

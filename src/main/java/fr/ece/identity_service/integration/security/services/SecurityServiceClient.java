package fr.ece.identity_service.integration.security.services;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.dtos.response.AuthorizationDecisionResponse;

/**
 * Client REST bas niveau vers l'endpoint unique de décision d'autorisation de Security Service,
 * {@code POST /api/v1/authorization/decisions} (PRD d'intégration §6.1, §14).
 *
 * <p>Stratégie fail closed : toute indisponibilité, timeout, erreur réseau, réponse vide ou
 * illisible lève une {@link ApiException} {@code 503 DEPENDENCY_UNAVAILABLE} et n'accorde jamais de
 * droit.
 */
public interface SecurityServiceClient {

  /**
   * Évalue une demande d'autorisation auprès de Security Service.
   *
   * @param request contexte d'autorisation construit côté serveur
   * @return la décision brute renvoyée par Security Service (jamais {@code null})
   * @throws ApiException {@code 503} si Security Service est indisponible ou renvoie une réponse
   *     inexploitable
   */
  AuthorizationDecisionResponse decide(AuthorizationDecisionRequest request);
}

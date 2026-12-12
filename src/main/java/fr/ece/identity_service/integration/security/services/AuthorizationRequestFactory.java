package fr.ece.identity_service.integration.security.services;

import fr.ece.identity_service.enums.ScopeType;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import java.util.Map;

/**
 * Fabrique de la requête d'autorisation adressée à Security Service (PRD d'intégration §14,
 * SEC-INT-F-005).
 *
 * <p>Tous les champs sont construits côté serveur à partir des données détenues par Identity
 * Service : {@code actorId} provient d'un JWT validé (jamais du frontend), et la portée
 * ressource/{@code scopeType}/{@code scopeId} est déduite du contexte métier. Le champ {@code
 * clientService} n'est jamais émis : le service appelant est déduit du JWT côté Security.
 */
public interface AuthorizationRequestFactory {

  /**
   * Construit une demande d'autorisation complète.
   *
   * @param actorId acteur issu d'un JWT validé (SEC-INT-F-004)
   * @param action code de permission (OPEN-05)
   * @param resourceType type de ressource contrôlée (optionnel)
   * @param resourceId identifiant de ressource (optionnel)
   * @param scopeType portée ; {@code scopeId} obligatoire pour ORGANIZATION/PROJECT, interdit pour
   *     PLATFORM
   * @param scopeId identifiant de portée
   * @param context contexte minimal, non sensible (optionnel)
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 400} si {@code actorId} /
   *     {@code action} est vide ou si la cohérence {@code scopeType}/{@code scopeId} est rompue
   */
  AuthorizationDecisionRequest create(
      String actorId,
      String action,
      String resourceType,
      String resourceId,
      ScopeType scopeType,
      String scopeId,
      Map<String, String> context);

  /**
   * Raccourci pour une décision de portée {@link ScopeType#PLATFORM} sans ressource typée — cas des
   * points de contrôle Identity actuels (PRD §8).
   */
  default AuthorizationDecisionRequest platform(String actorId, String action, String resourceId) {
    return create(actorId, action, null, resourceId, ScopeType.PLATFORM, null, null);
  }
}

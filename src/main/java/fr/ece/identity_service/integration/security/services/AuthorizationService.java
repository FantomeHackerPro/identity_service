package fr.ece.identity_service.integration.security.services;

import org.springframework.security.access.AccessDeniedException;

/**
 * Service applicatif centralisant la règle d'autorisation ALLOW/DENY et la conversion des erreurs
 * techniques (PRD d'intégration §14, SEC-INT-F-006 à F-008).
 *
 * <p>Stratégie fail closed : seul un {@code 200} + {@code decision == "ALLOW"} (littéral) autorise.
 * Toute autre issue ({@code DENY}, décision absente/inconnue, JSON invalide, 4xx/5xx, timeout,
 * erreur réseau, réponse vide) refuse l'opération, sans fallback ni cache permissif
 * (SEC-INT-NF-001).
 */
public interface AuthorizationService {

  /**
   * Indique si {@code actorId} est autorisé à exécuter {@code action} sur {@code resourceId}
   * (optionnel).
   *
   * @return {@code true} uniquement si Security Service répond {@code ALLOW}
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 503} si Security Service
   *     est indisponible ou renvoie une réponse inexploitable
   */
  boolean isPermitted(String actorId, String action, String resourceId);

  /**
   * Variante stricte de {@link #isPermitted} : lève une {@link AccessDeniedException} (refus
   * métier, 403) si l'opération n'est pas autorisée. Les erreurs techniques (indisponibilité,
   * timeout, réponse illisible) se propagent en {@code 503} sans être converties en refus.
   */
  void requirePermission(String actorId, String action, String resourceId);
}

package fr.ece.identity_service.configs.web;

import java.util.function.Supplier;

/**
 * Exécuteur mutualisé des appels sortants interservices (retry borné, bulkhead, circuit breaker).
 */
public interface OutboundCallExecutor {

  /**
   * Exécute {@code action} pour la dépendance {@code dependency} avec la politique d'erreur {@code
   * policy}. Toute indisponibilité est convertie en échec fail closed, jamais en succès permissif.
   */
  <T> T execute(
      String dependency, String operation, Supplier<T> action, OutboundFailurePolicy policy);
}

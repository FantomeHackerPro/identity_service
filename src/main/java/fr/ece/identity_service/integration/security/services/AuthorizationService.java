package fr.ece.identity_service.integration.security.services;

import java.util.Map;
import org.springframework.security.access.AccessDeniedException;

/**
 * Service applicatif centralisant la règle d'autorisation ALLOW/DENY et la conversion des erreurs
 * techniques.
 *
 * <p>Stratégie fail closed : seul un {@code 200} + {@code decision == "ALLOW"} (littéral) autorise.
 * Toute autre issue ({@code DENY}, décision absente/inconnue, JSON invalide, 4xx/5xx, timeout,
 * erreur réseau, réponse vide) refuse l'opération, sans fallback ni cache permissif.
 */
public interface AuthorizationService {

  /**
   * Indique si {@code actorId} est autorisé à exécuter {@code action} sur {@code resourceId}
   * (optionnel), sans contexte additionnel.
   *
   * @return {@code true} uniquement si Security Service répond {@code ALLOW}
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 503} si Security Service
   *     est indisponible ou renvoie une réponse inexploitable
   */
  default boolean isPermitted(String actorId, String action, String resourceId) {
    return isPermitted(actorId, action, resourceId, null);
  }

  /**
   * Variante enrichie transmettant un contexte utilisateur et opérationnel <b>non sensible</b>
   * (voir {@link DecisionContextFactory}) : fraîcheur du jeton et corrélation de traces ({@code
   * ASP-ID-INC-04-004}, {@code ASP-ID-INC-04-007}).
   *
   * @param context contexte non sensible dérivé côté serveur, ou {@code null} si indisponible
   * @return {@code true} uniquement si Security Service répond {@code ALLOW}
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 503} si Security Service
   *     est indisponible ou renvoie une réponse inexploitable
   */
  boolean isPermitted(
      String actorId, String action, String resourceId, Map<String, String> context);

  /**
   * Variante stricte de {@link #isPermitted} : lève une {@link AccessDeniedException} (refus
   * métier, 403) si l'opération n'est pas autorisée. Les erreurs techniques (indisponibilité,
   * timeout, réponse illisible) se propagent en {@code 503} sans être converties en refus.
   */
  void requirePermission(String actorId, String action, String resourceId);
}

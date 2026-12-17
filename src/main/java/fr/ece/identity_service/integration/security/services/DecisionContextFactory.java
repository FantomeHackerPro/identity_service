package fr.ece.identity_service.integration.security.services;

import java.util.Map;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Construit le contexte utilisateur et opérationnel <b>non sensible</b> transmis à Security Service
 * avec chaque demande de décision ({@code ASP-ID-INC-04-003}, {@code ASP-ID-INC-04-004}).
 *
 * <p>Le contexte est entièrement dérivé côté serveur à partir du JWT déjà validé et de la requête
 * courante (corrélation de traces). Il ne contient jamais de secret, de jeton brut ni de valeur
 * provenant du frontend : il permet à Security Service d'évaluer la fraîcheur des informations
 * indispensables à la décision ({@code ASP-ID-INC-04-007}) et de corréler la décision à l'opération
 * métier ({@code ASP-ID-INC-04-011}).
 */
public interface DecisionContextFactory {

  /**
   * @param jwt le JWT validé (peut être {@code null})
   * @return un contexte immuable non vide, ou {@code null} si aucun indice vérifiable n'est
   *     disponible (le champ {@code context} n'est alors pas transmis)
   */
  Map<String, String> buildContext(Jwt jwt);
}

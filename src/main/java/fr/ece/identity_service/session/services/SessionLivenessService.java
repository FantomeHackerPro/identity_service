package fr.ece.identity_service.session.services;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Contrat de vivacité de session adossé à la projection locale {@code user_session}.
 *
 * <p>Comble la fenêtre résiduelle du JWT (access token valable jusqu'à {@code exp} même après
 * révocation de la session Keycloak) pour les endpoints {@code PROTECTED_PERMISSION} : le claim
 * {@code sid} du jeton est rapproché de la session projetée localement.
 */
public interface SessionLivenessService {

  /**
   * Vérifie que la session Keycloak portée par le JWT ({@code sid}) est active localement.
   *
   * <ul>
   *   <li>Session connue et {@code ACTIVE} → OK.
   *   <li>Session connue non {@code ACTIVE} (révoquée/terminée/expirée) → refus fail-closed.
   *   <li>Session absente de la projection (délai de propagation du polling d'événements) → tolérée
   *       uniquement pendant une grâce bornée à compter de {@code iat} ; au-delà, refus.
   * </ul>
   *
   * @param jwt jeton déjà validé (signature, {@code iss}, {@code aud}, {@code exp})
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 401} si la session n'est
   *     pas active
   */
  void assertSessionActive(Jwt jwt);

  /**
   * Variante booléenne de {@link #assertSessionActive(Jwt)} exposée aux autres services ASPEN via
   * {@code GET /api/v1/sessions/me/liveness} : {@code true} si la session portée par le {@code sid}
   * du jeton est active (ou dans la grâce de propagation), {@code false} sinon. Jamais d'exception
   * métier — le refus reste décidé par l'appelant.
   */
  boolean isSessionActive(Jwt jwt);
}

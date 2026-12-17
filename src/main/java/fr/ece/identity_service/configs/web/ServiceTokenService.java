package fr.ece.identity_service.configs.web;

import fr.ece.identity_service.enums.ServiceAuthMode;
import java.util.Optional;

/**
 * Authentification technique dédiée aux appels sortants interservices ({@code ASP-ID-INC-06-001}).
 *
 * <p>Le jeton technique est émis par Keycloak ({@code RG-ID-INC-06-002}) au moyen d'un client
 * dédié, distinct du client d'administration Keycloak ({@code ASP-ID-INC-06-002}). Il est conservé
 * uniquement en mémoire jusqu'à son expiration sécurisée ({@code RG-ID-INC-06-007}) et n'est jamais
 * journalisé ({@code RG-ID-INC-06-008}).
 */
public interface ServiceTokenService {

  /** Mode d'authentification sortante configuré. */
  ServiceAuthMode mode();

  /**
   * Retourne le jeton technique courant, obtenu ou rafraîchi depuis Keycloak puis mis en cache
   * mémoire.
   *
   * @return le jeton technique, ou {@link Optional#empty()} lorsque le mode configuré est {@link
   *     ServiceAuthMode#USER_BEARER}
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 503
   *     DEPENDENCY_UNAVAILABLE} (fail closed) lorsque le jeton ne peut pas être obtenu
   */
  Optional<String> technicalAccessToken();
}

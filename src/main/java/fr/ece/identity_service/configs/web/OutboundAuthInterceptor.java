package fr.ece.identity_service.configs.web;

import java.io.IOException;
import java.util.Optional;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Intercepteur d'authentification des appels sortants interservices ({@code
 * ASP-ID-INC-06-001/06-003}).
 *
 * <p>Deux stratégies, sélectionnées par {@code aspen.integrations.service-auth.mode} :
 *
 * <ul>
 *   <li>{@code USER_BEARER} (par défaut) : le jeton utilisateur courant est propagé tel quel ; le
 *       destinataire peut le vérifier localement (signature Keycloak) et distinguer l'acteur
 *       ({@code sub}) du service appelant ({@code azp}) ({@code RG-ID-INC-06-005/006}).
 *   <li>{@code TECHNICAL} : un jeton technique {@code client_credentials} dédié, distinct du client
 *       d'administration Keycloak, est utilisé ({@code ASP-ID-INC-06-002}).
 * </ul>
 *
 * <p>Aucun jeton n'est journalisé ({@code RG-ID-INC-06-008}). La délégation applicative d'une
 * preuve utilisateur via un jeton technique (Token Exchange) relève de {@code ASP-ID-INC-06-005} et
 * n'introduit aucun en-tête propriétaire non validé.
 */
public class OutboundAuthInterceptor implements ClientHttpRequestInterceptor {

  private final ServiceTokenService serviceTokenService;

  public OutboundAuthInterceptor(ServiceTokenService serviceTokenService) {
    this.serviceTokenService = serviceTokenService;
  }

  @Override
  public ClientHttpResponse intercept(
      HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
    Optional<String> technicalToken = serviceTokenService.technicalAccessToken();
    if (technicalToken.isPresent()) {
      request.getHeaders().setBearerAuth(technicalToken.get());
    } else {
      BearerTokenPropagationInterceptor.propagateUserToken(request);
    }
    return execution.execute(request, body);
  }
}

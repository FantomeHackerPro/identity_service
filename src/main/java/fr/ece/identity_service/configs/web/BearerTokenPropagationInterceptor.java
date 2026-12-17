package fr.ece.identity_service.configs.web;

import java.io.IOException;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Propage l'access token JWT de l'utilisateur courant vers un service externe sous {@code
 * Authorization: Bearer <JWT>}.
 *
 * <p>Le token est transmis tel quel, sans être décodé, reconstruit, modifié ni journalisé. Aucun ID
 * token ni refresh token n'est utilisé.
 */
public class BearerTokenPropagationInterceptor implements ClientHttpRequestInterceptor {

  /**
   * Applique le jeton utilisateur courant en {@code Authorization: Bearer} sur la requête sortante,
   * sans le décoder, le modifier ni le journaliser.
   *
   * @param request requête sortante à enrichir
   */
  public static void propagateUserToken(HttpRequest request) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
      String tokenValue = jwtAuthentication.getToken().getTokenValue();
      if (tokenValue != null && !tokenValue.isBlank()) {
        request.getHeaders().setBearerAuth(tokenValue);
      }
    }
  }

  @Override
  public ClientHttpResponse intercept(
      HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
    propagateUserToken(request);
    return execution.execute(request, body);
  }
}

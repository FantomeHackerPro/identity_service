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
 * Authorization: Bearer <JWT>} (option B, PRD d'intégration §2, §5, SEC-INT-F-002).
 *
 * <p>Le token est transmis tel quel, sans être décodé, reconstruit, modifié ni journalisé. Aucun ID
 * token ni refresh token n'est utilisé.
 */
public class BearerTokenPropagationInterceptor implements ClientHttpRequestInterceptor {

  @Override
  public ClientHttpResponse intercept(
      HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
      String tokenValue = jwtAuthentication.getToken().getTokenValue();
      if (tokenValue != null && !tokenValue.isBlank()) {
        request.getHeaders().setBearerAuth(tokenValue);
      }
    }
    return execution.execute(request, body);
  }
}

package fr.ece.identity_service.configs.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Tests de {@link OutboundAuthInterceptor} : propagation utilisateur par défaut, mode technique.
 */
class OutboundAuthInterceptorTest {

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void shouldPropagateUserTokenByDefault() throws Exception {
    ServiceTokenService tokenService = mock(ServiceTokenService.class);
    when(tokenService.technicalAccessToken()).thenReturn(Optional.empty());
    OutboundAuthInterceptor interceptor = new OutboundAuthInterceptor(tokenService);
    authenticateAs("user-token");
    MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, URI.create("/x"));

    interceptor.intercept(request, new byte[0], okExecution());

    assertThat(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
        .isEqualTo("Bearer user-token");
  }

  @Test
  void shouldNotAddAuthorizationHeaderWhenNoUserAuthentication() throws Exception {
    ServiceTokenService tokenService = mock(ServiceTokenService.class);
    when(tokenService.technicalAccessToken()).thenReturn(Optional.empty());
    OutboundAuthInterceptor interceptor = new OutboundAuthInterceptor(tokenService);
    MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, URI.create("/x"));

    interceptor.intercept(request, new byte[0], okExecution());

    assertThat(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION)).isNull();
  }

  @Test
  void shouldUseTechnicalTokenAndOverrideUserToken() throws Exception {
    ServiceTokenService tokenService = mock(ServiceTokenService.class);
    when(tokenService.technicalAccessToken()).thenReturn(Optional.of("technical-token"));
    OutboundAuthInterceptor interceptor = new OutboundAuthInterceptor(tokenService);
    authenticateAs("user-token");
    MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, URI.create("/x"));

    interceptor.intercept(request, new byte[0], okExecution());

    assertThat(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
        .isEqualTo("Bearer technical-token");
  }

  @Test
  void shouldFailClosedWhenTechnicalTokenIsUnavailable() {
    ServiceTokenService tokenService = mock(ServiceTokenService.class);
    when(tokenService.technicalAccessToken())
        .thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "unavailable"));
    OutboundAuthInterceptor interceptor = new OutboundAuthInterceptor(tokenService);
    MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, URI.create("/x"));

    assertThatThrownBy(() -> interceptor.intercept(request, new byte[0], okExecution()))
        .isInstanceOf(ApiException.class);
  }

  private static org.springframework.http.client.ClientHttpRequestExecution okExecution() {
    return (req, body) -> new MockClientHttpResponse(new byte[0], HttpStatus.OK);
  }

  private static void authenticateAs(String tokenValue) {
    Jwt jwt =
        Jwt.withTokenValue(tokenValue)
            .header("alg", "none")
            .claim("sub", "user-1")
            .claim("azp", "aspen-frontend")
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
  }
}

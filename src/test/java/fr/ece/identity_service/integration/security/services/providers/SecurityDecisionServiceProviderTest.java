package fr.ece.identity_service.integration.security.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.integration.security.services.AuthorizationService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class SecurityDecisionServiceProviderTest {

  private AuthorizationService authorizationService;
  private SecurityDecisionServiceProvider provider;

  @BeforeEach
  void setUp() {
    authorizationService = Mockito.mock(AuthorizationService.class);
    provider =
        new SecurityDecisionServiceProvider(authorizationService, new SubClaimActorIdResolver());
  }

  @Test
  void shouldDelegateToAuthorizationServiceWithActorIdResolvedFromValidatedJwtSubject() {
    when(authorizationService.isPermitted("keycloak-sub-42", "USER_READ", "target-9"))
        .thenReturn(true);
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256").subject("keycloak-sub-42").build();
    JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt, List.of());

    assertThat(provider.hasPermission(authentication, "USER_READ", "target-9")).isTrue();
  }

  @Test
  void shouldFailClosedWhenActorIdCannotBeResolved() {
    Jwt jwtWithoutSubject =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .claim("iss", "https://keycloak/realms/aspen")
            .build();
    JwtAuthenticationToken authentication =
        new JwtAuthenticationToken(jwtWithoutSubject, List.of());

    assertThat(provider.hasPermission(authentication, "USER_READ", null)).isFalse();
    assertThat(provider.hasPermission(null, "USER_READ", null)).isFalse();
    Mockito.verifyNoInteractions(authorizationService);
  }

  @Test
  void shouldNotEvaluatePermissionWhenAuthenticationIsNotAuthenticated() {
    Authentication notAuthenticated = Mockito.mock(Authentication.class);

    assertThat(provider.hasPermission(notAuthenticated, "USER_READ", null)).isFalse();
    Mockito.verifyNoInteractions(authorizationService);
  }

  @Test
  void shouldDelegateIsAuthorizedToAuthorizationService() {
    when(authorizationService.isPermitted("actor-1", "USER_CREATE", null)).thenReturn(true);

    assertThat(provider.isAuthorized("actor-1", "USER_CREATE", null)).isTrue();
  }
}

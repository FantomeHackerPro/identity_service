package fr.ece.identity_service.integration.security.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.integration.security.services.AuthorizationService;
import fr.ece.identity_service.integration.security.services.DecisionContextFactory;
import fr.ece.identity_service.session.services.SessionLivenessService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class SecurityDecisionServiceProviderTest {

  private AuthorizationService authorizationService;
  private DecisionContextFactory decisionContextFactory;
  private SessionLivenessService sessionLivenessService;
  private SecurityDecisionServiceProvider provider;

  @BeforeEach
  void setUp() {
    authorizationService = Mockito.mock(AuthorizationService.class);
    decisionContextFactory = Mockito.mock(DecisionContextFactory.class);
    sessionLivenessService = Mockito.mock(SessionLivenessService.class);
    provider =
        new SecurityDecisionServiceProvider(
            authorizationService,
            new SubClaimActorIdResolver(),
            decisionContextFactory,
            sessionLivenessService);
  }

  @Test
  void shouldDelegateToAuthorizationServiceWithActorIdResolvedFromValidatedJwtSubject() {
    Map<String, String> context = Map.of("correlationId", "trace-1");
    when(decisionContextFactory.buildContext(Mockito.any())).thenReturn(context);
    when(authorizationService.isPermitted("keycloak-sub-42", "identity.read", "target-9", context))
        .thenReturn(true);
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256").subject("keycloak-sub-42").build();
    JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt, List.of());

    assertThat(provider.hasPermission(authentication, "identity.read", "target-9")).isTrue();
  }

  @Test
  void shouldPropagateServerDerivedContextToAuthorizationService() {
    Map<String, String> context =
        Map.of(
            "authTime", Instant.parse("2026-01-01T00:00:00Z").toString(),
            "tokenAgeSeconds", "42",
            "correlationId", "trace-abc");
    when(decisionContextFactory.buildContext(Mockito.any())).thenReturn(context);
    when(authorizationService.isPermitted("keycloak-sub-7", "identity.create", null, context))
        .thenReturn(true);
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256").subject("keycloak-sub-7").build();
    JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt, List.of());

    assertThat(provider.hasPermission(authentication, "identity.create", null)).isTrue();
    Mockito.verify(authorizationService)
        .isPermitted("keycloak-sub-7", "identity.create", null, context);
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

    assertThat(provider.hasPermission(authentication, "identity.read", null)).isFalse();
    assertThat(provider.hasPermission(null, "identity.read", null)).isFalse();
    Mockito.verifyNoInteractions(authorizationService);
    Mockito.verifyNoInteractions(decisionContextFactory);
  }

  @Test
  void shouldNotEvaluatePermissionWhenAuthenticationIsNotAuthenticated() {
    Authentication notAuthenticated = Mockito.mock(Authentication.class);

    assertThat(provider.hasPermission(notAuthenticated, "identity.read", null)).isFalse();
    Mockito.verifyNoInteractions(authorizationService);
    Mockito.verifyNoInteractions(decisionContextFactory);
  }

  @Test
  void shouldDelegateIsAuthorizedToAuthorizationService() {
    when(authorizationService.isPermitted("actor-1", "identity.create", null)).thenReturn(true);

    assertThat(provider.isAuthorized("actor-1", "identity.create", null)).isTrue();
  }
}

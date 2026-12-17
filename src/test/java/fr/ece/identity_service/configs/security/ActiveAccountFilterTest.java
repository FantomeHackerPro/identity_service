package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

class ActiveAccountFilterTest {

  private ActiveAccountChecker checker;
  private ActiveAccountFilter filter;
  private FilterChain filterChain;

  @BeforeEach
  void setUp() {
    checker = mock(ActiveAccountChecker.class);
    RestAccessDeniedHandler deniedHandler =
        new RestAccessDeniedHandler(
            new ObjectMapper(), Clock.fixed(Instant.parse("2026-12-15T18:00:00Z"), ZoneOffset.UTC));
    filter = new ActiveAccountFilter(checker, deniedHandler);
    filterChain = mock(FilterChain.class);
  }

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void blockedAccountShouldReceive403JsonAndStopFilterChain() throws Exception {
    setJwtAuthentication("kc-suspended");
    when(checker.isAccountBlocked("kc-suspended")).thenReturn(true);

    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/sessions/me");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, filterChain);

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getContentAsString()).contains("PERMISSION_DENIED");
    verifyNoInteractions(filterChain);
  }

  @Test
  void activeAccountShouldProceedThroughFilterChain() throws Exception {
    setJwtAuthentication("kc-active");
    when(checker.isAccountBlocked("kc-active")).thenReturn(false);

    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/sessions/me");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, filterChain);

    verify(filterChain).doFilter(request, response);
  }

  @Test
  void meEndpointShouldBypassFilterAndDelegateToServiceLayer() throws Exception {
    setJwtAuthentication("kc-pending");

    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identities/me");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, filterChain);

    verifyNoInteractions(checker);
    verify(filterChain).doFilter(request, response);
  }

  private static void setJwtAuthentication(String subject) {
    Jwt jwt =
        Jwt.withTokenValue("mock-token")
            .header("alg", "RS256")
            .subject(subject)
            .audience(List.of("aspen-identity-api"))
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
  }
}

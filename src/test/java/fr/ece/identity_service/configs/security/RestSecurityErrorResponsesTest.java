package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Tests unitaires des points d'entrée sécurité ({@code INC-18-019/020/022}) : challenge {@code
 * WWW-Authenticate: Bearer} sur 401 et négociation RFC 9457 {@code application/problem+json}.
 */
class RestSecurityErrorResponsesTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-16T10:00:00Z"), ZoneOffset.UTC);
  private final ObjectMapper objectMapper = new ObjectMapper();

  private RestAuthenticationEntryPoint entryPoint() {
    return new RestAuthenticationEntryPoint(objectMapper, CLOCK);
  }

  private RestAccessDeniedHandler deniedHandler() {
    return new RestAccessDeniedHandler(objectMapper, CLOCK);
  }

  @Test
  void shouldEmitBearerChallengeOn401() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identities");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-401");
    MockHttpServletResponse response = new MockHttpServletResponse();

    entryPoint().commence(request, response, new BadCredentialsException("bad jwt"));

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
    assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
    JsonNode body = objectMapper.readTree(response.getContentAsString());
    assertThat(body.get("code").asText()).isEqualTo("AUTHENTICATION_REQUIRED");
    assertThat(body.get("traceId").asText()).isEqualTo("trace-401");
  }

  @Test
  void shouldNegotiateProblemJsonOn401() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identities");
    request.addHeader("Accept", "application/problem+json");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-401-pd");
    MockHttpServletResponse response = new MockHttpServletResponse();

    entryPoint().commence(request, response, new BadCredentialsException("bad jwt"));

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
    assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    JsonNode body = objectMapper.readTree(response.getContentAsString());
    assertThat(body.get("type").asText())
        .isEqualTo("urn:aspen:identity:error:AUTHENTICATION_REQUIRED");
    assertThat(body.get("status").asInt()).isEqualTo(401);
    assertThat(body.get("instance").asText()).isEqualTo("/api/v1/identities");
    assertThat(body.get("code").asText()).isEqualTo("AUTHENTICATION_REQUIRED");
    assertThat(body.get("traceId").asText()).isEqualTo("trace-401-pd");
  }

  @Test
  void shouldNegotiateProblemJsonOn403() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");
    request.addHeader("Accept", "application/problem+json");
    MockHttpServletResponse response = new MockHttpServletResponse();

    deniedHandler().handle(request, response, new AccessDeniedException("denied"));

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    JsonNode body = objectMapper.readTree(response.getContentAsString());
    assertThat(body.get("code").asText()).isEqualTo("PERMISSION_DENIED");
    assertThat(body.get("status").asInt()).isEqualTo(403);
  }

  @Test
  void shouldKeepLegacyFormatOn403WithoutProblemJson() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/users");
    MockHttpServletResponse response = new MockHttpServletResponse();

    deniedHandler().handle(request, response, new AccessDeniedException("denied"));

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
    JsonNode body = objectMapper.readTree(response.getContentAsString());
    assertThat(body.get("code").asText()).isEqualTo("PERMISSION_DENIED");
    assertThat(body.get("path").asText()).isEqualTo("/api/v1/admin/users");
  }
}

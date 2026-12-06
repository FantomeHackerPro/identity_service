package fr.ece.identity_service.configs.exception;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T00:00:00Z");
  private final GlobalExceptionHandler handler =
      new GlobalExceptionHandler(Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

  @Test
  void shouldMapApiExceptionToNormalizedResponse() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identities/1");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-xyz");

    ResponseEntity<ApiErrorResponse> response =
        handler.handleApiException(
            new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().timestamp()).isEqualTo(FIXED_NOW);
    assertThat(response.getBody().status()).isEqualTo(404);
    assertThat(response.getBody().code()).isEqualTo("IDENTITY_NOT_FOUND");
    assertThat(response.getBody().message()).isEqualTo("Identity not found");
    assertThat(response.getBody().path()).isEqualTo("/api/v1/identities/1");
    assertThat(response.getBody().traceId()).isEqualTo("trace-xyz");
  }

  @Test
  void shouldHideInternalDetailsOnUnexpectedException() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/identities");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-500");

    ResponseEntity<ApiErrorResponse> response =
        handler.handleUnexpected(
            new RuntimeException("jdbc:postgresql://secret-password"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("INTERNAL_ERROR");
    assertThat(response.getBody().message()).doesNotContain("secret-password");
    assertThat(response.getBody().traceId()).isEqualTo("trace-500");
  }
}

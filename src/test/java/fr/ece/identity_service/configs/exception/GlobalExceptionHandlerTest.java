package fr.ece.identity_service.configs.exception;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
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

    ResponseEntity<?> response =
        handler.handleApiException(
            new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(response.getBody()).isInstanceOf(ApiErrorResponse.class);
    ApiErrorResponse body = (ApiErrorResponse) response.getBody();
    assertThat(body.timestamp()).isEqualTo(FIXED_NOW);
    assertThat(body.status()).isEqualTo(404);
    assertThat(body.code()).isEqualTo("IDENTITY_NOT_FOUND");
    assertThat(body.message()).isEqualTo("Identity not found");
    assertThat(body.path()).isEqualTo("/api/v1/identities/1");
    assertThat(body.traceId()).isEqualTo("trace-xyz");
  }

  @Test
  void shouldMapOptimisticLockToConflict() {
    MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/v1/identities/me");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-409");

    ResponseEntity<?> response =
        handler.handleOptimisticLock(
            new OptimisticLockingFailureException("stale version"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(response.getBody()).isInstanceOf(ApiErrorResponse.class);
    ApiErrorResponse body = (ApiErrorResponse) response.getBody();
    assertThat(body.code()).isEqualTo("CONCURRENT_MODIFICATION");
    assertThat(body.traceId()).isEqualTo("trace-409");
  }

  @Test
  void shouldHideInternalDetailsOnUnexpectedException() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/identities");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-500");

    ResponseEntity<?> response =
        handler.handleUnexpected(
            new RuntimeException("jdbc:postgresql://secret-password"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(response.getBody()).isInstanceOf(ApiErrorResponse.class);
    ApiErrorResponse body = (ApiErrorResponse) response.getBody();
    assertThat(body.code()).isEqualTo("INTERNAL_ERROR");
    assertThat(body.message()).doesNotContain("secret-password");
    assertThat(body.traceId()).isEqualTo("trace-500");
  }

  @Test
  void shouldNegotiateRfc9457WhenClientAcceptsProblemJson() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identities/1");
    request.setAttribute(CorrelationIdFilter.TRACE_ID_ATTRIBUTE, "trace-pd");
    request.addHeader("Accept", "application/json, application/problem+json");

    ResponseEntity<?> response =
        handler.handleApiException(
            new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"), request);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(response.getHeaders().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(response.getBody()).isInstanceOf(ProblemDetail.class);
    ProblemDetail problem = (ProblemDetail) response.getBody();
    assertThat(problem.getStatus()).isEqualTo(404);
    assertThat(problem.getType().toString())
        .isEqualTo(ProblemDetails.TYPE_PREFIX + "IDENTITY_NOT_FOUND");
    assertThat(problem.getTitle()).isEqualTo(ErrorCode.IDENTITY_NOT_FOUND.getDefaultMessage());
    assertThat(problem.getDetail()).isEqualTo("Identity not found");
    assertThat(problem.getInstance().toString()).isEqualTo("/api/v1/identities/1");
    assertThat(problem.getProperties()).containsEntry("code", "IDENTITY_NOT_FOUND");
    assertThat(problem.getProperties()).containsEntry("traceId", "trace-pd");
  }

  @Test
  void shouldKeepLegacyFormatWithoutProblemJsonAccept() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identities/1");
    request.addHeader("Accept", "application/json");

    ResponseEntity<?> response =
        handler.handleApiException(
            new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"), request);

    assertThat(response.getBody()).isInstanceOf(ApiErrorResponse.class);
  }
}

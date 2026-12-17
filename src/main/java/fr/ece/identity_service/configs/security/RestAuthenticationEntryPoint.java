package fr.ece.identity_service.configs.security;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.exception.ProblemDetails;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Réponse JSON normalisée 401 lors d'absence, d'invalidité ou d'expiration du JWT. Émet le
 * challenge {@code WWW-Authenticate: Bearer} (RFC 9110) et négocie {@code application/problem+json}
 * (RFC 9457) tout en préservant le format historique.
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private final ObjectMapper objectMapper;
  private final Clock clock;

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {
    ErrorCode errorCode = ErrorCode.AUTHENTICATION_REQUIRED;
    String traceId = CorrelationIdFilter.resolveTraceId(request);
    response.setStatus(errorCode.getStatus().value());
    response.setHeader("WWW-Authenticate", "Bearer");
    if (ProblemDetails.acceptsProblemJson(request)) {
      response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
      objectMapper.writeValue(
          response.getOutputStream(),
          ProblemDetails.toProblemMap(errorCode, null, request.getRequestURI(), traceId));
      return;
    }
    ApiErrorResponse payload =
        new ApiErrorResponse(
            Instant.now(clock),
            errorCode.getStatus().value(),
            errorCode.name(),
            errorCode.getDefaultMessage(),
            request.getRequestURI(),
            traceId);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    objectMapper.writeValue(response.getOutputStream(), payload);
  }
}

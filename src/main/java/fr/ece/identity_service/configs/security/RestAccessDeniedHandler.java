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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Réponse JSON normalisée 403 lorsque l'acteur authentifié n'a pas la permission requise. Négocie
 * {@code application/problem+json} (RFC 9457) tout en préservant le format historique.
 */
@Component
@RequiredArgsConstructor
public class RestAccessDeniedHandler implements AccessDeniedHandler {

  private final ObjectMapper objectMapper;
  private final Clock clock;

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    ErrorCode errorCode = ErrorCode.PERMISSION_DENIED;
    String traceId = CorrelationIdFilter.resolveTraceId(request);
    response.setStatus(errorCode.getStatus().value());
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

package fr.ece.identity_service.configs.exception;

import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.time.Instant;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Gestionnaire centralisé des exceptions REST produisant le format d'erreur normalisé sans exposer
 * de détails internes.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

  private final Clock clock;

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<?> handleApiException(ApiException ex, HttpServletRequest request) {
    return buildResponse(ex.getErrorCode(), ex.getMessage(), request);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<?> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    String details =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining("; "));
    String message = details.isBlank() ? ErrorCode.VALIDATION_ERROR.getDefaultMessage() : details;
    return buildResponse(ErrorCode.VALIDATION_ERROR, message, request);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<?> handleConstraintViolation(
      ConstraintViolationException ex, HttpServletRequest request) {
    String details =
        ex.getConstraintViolations().stream()
            .map(v -> v.getPropertyPath() + ": " + v.getMessage())
            .collect(Collectors.joining("; "));
    String message = details.isBlank() ? ErrorCode.VALIDATION_ERROR.getDefaultMessage() : details;
    return buildResponse(ErrorCode.VALIDATION_ERROR, message, request);
  }

  @ExceptionHandler({
    HandlerMethodValidationException.class,
    MissingServletRequestParameterException.class,
    MethodArgumentTypeMismatchException.class
  })
  public ResponseEntity<?> handleBadRequest(Exception ex, HttpServletRequest request) {
    return buildResponse(
        ErrorCode.VALIDATION_ERROR, ErrorCode.VALIDATION_ERROR.getDefaultMessage(), request);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<?> handleUnreadableMessage(
      HttpMessageNotReadableException ex, HttpServletRequest request) {
    return buildResponse(ErrorCode.VALIDATION_ERROR, "Malformed request body", request);
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<?> handleAuthenticationException(
      AuthenticationException ex, HttpServletRequest request) {
    return buildResponse(
        ErrorCode.AUTHENTICATION_REQUIRED,
        ErrorCode.AUTHENTICATION_REQUIRED.getDefaultMessage(),
        request);
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<?> handleAccessDeniedException(
      AccessDeniedException ex, HttpServletRequest request) {
    return buildResponse(
        ErrorCode.PERMISSION_DENIED, ErrorCode.PERMISSION_DENIED.getDefaultMessage(), request);
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ResponseEntity<?> handleOptimisticLock(
      OptimisticLockingFailureException ex, HttpServletRequest request) {
    return buildResponse(
        ErrorCode.CONCURRENT_MODIFICATION,
        ErrorCode.CONCURRENT_MODIFICATION.getDefaultMessage(),
        request);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<?> handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
    return buildResponse(
        ErrorCode.RESOURCE_NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND.getDefaultMessage(), request);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<?> handleUnexpected(Exception ex, HttpServletRequest request) {
    String traceId = CorrelationIdFilter.resolveTraceId(request);
    log.error("Unhandled exception on path={} traceId={}", request.getRequestURI(), traceId, ex);
    return buildResponse(
        ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getDefaultMessage(), request);
  }

  private ResponseEntity<?> buildResponse(
      ErrorCode errorCode, String message, HttpServletRequest request) {
    String traceId = CorrelationIdFilter.resolveTraceId(request);
    if (ProblemDetails.acceptsProblemJson(request)) {
      return ResponseEntity.status(errorCode.getStatus())
          .contentType(MediaType.APPLICATION_PROBLEM_JSON)
          .body(ProblemDetails.toProblemDetail(errorCode, message, request, traceId));
    }
    ApiErrorResponse body =
        new ApiErrorResponse(
            Instant.now(clock),
            errorCode.getStatus().value(),
            errorCode.name(),
            message,
            request.getRequestURI(),
            traceId);
    return ResponseEntity.status(errorCode.getStatus()).body(body);
  }
}

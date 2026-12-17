package fr.ece.identity_service.configs.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** Codes d'erreur applicatifs stables. */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {
  VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation failed"),
  AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Authentication is required"),
  PERMISSION_DENIED(HttpStatus.FORBIDDEN, "Access is denied"),
  IDENTITY_NOT_FOUND(HttpStatus.NOT_FOUND, "Identity not found"),
  RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
  EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "Email already exists"),
  USERNAME_ALREADY_EXISTS(HttpStatus.CONFLICT, "Username already exists"),
  USERNAME_RESERVED(HttpStatus.BAD_REQUEST, "Username is reserved"),
  INVALID_STATE_TRANSITION(HttpStatus.CONFLICT, "Invalid account state transition"),
  CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "Resource was modified concurrently"),
  RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
  DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Dependent service unavailable"),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected internal error occurred");

  private final HttpStatus status;
  private final String defaultMessage;
}

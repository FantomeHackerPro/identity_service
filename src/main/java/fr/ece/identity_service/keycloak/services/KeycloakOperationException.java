package fr.ece.identity_service.keycloak.services;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import lombok.Getter;

/**
 * Exception typée distinguant les erreurs Keycloak transitoires (rejouables) des erreurs
 * définitives, avec code et message expurgés de tout secret.
 */
@Getter
public class KeycloakOperationException extends ApiException {

  private final boolean transientError;
  private final String safeCode;

  public KeycloakOperationException(
      boolean transientError, ErrorCode errorCode, String safeCode, String safeMessage) {
    super(errorCode, safeMessage);
    this.transientError = transientError;
    this.safeCode = safeCode;
  }

  public KeycloakOperationException(
      boolean transientError,
      ErrorCode errorCode,
      String safeCode,
      String safeMessage,
      Throwable cause) {
    super(errorCode, safeMessage, cause);
    this.transientError = transientError;
    this.safeCode = safeCode;
  }
}

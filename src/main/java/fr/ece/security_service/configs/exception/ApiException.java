package fr.ece.security_service.configs.exception;

import lombok.Getter;

/** Exception applicative de base associée à un {@link ErrorCode} stable. */
@Getter
public class ApiException extends RuntimeException {

  private final ErrorCode errorCode;

  public ApiException(ErrorCode errorCode, String message) {
    super(message != null && !message.isBlank() ? message : errorCode.getDefaultMessage());
    this.errorCode = errorCode;
  }

  public ApiException(ErrorCode errorCode, String message, Throwable cause) {
    super(message != null && !message.isBlank() ? message : errorCode.getDefaultMessage(), cause);
    this.errorCode = errorCode;
  }
}

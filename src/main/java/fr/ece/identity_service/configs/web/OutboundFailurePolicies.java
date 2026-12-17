package fr.ece.identity_service.configs.web;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.TimeoutException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

/** Fabriques de {@link OutboundFailurePolicy} pour les clients REST sortants. */
public final class OutboundFailurePolicies {

  private OutboundFailurePolicies() {}

  /**
   * Politique standard : retry sur erreurs transitoires, sinon {@code 503 DEPENDENCY_UNAVAILABLE}.
   */
  public static OutboundFailurePolicy standard(String unavailableMessage) {
    return new OutboundFailurePolicy() {
      @Override
      public boolean isRetryable(Throwable failure) {
        return isTransient(failure);
      }

      @Override
      public RuntimeException mapFailure(Throwable failure) {
        if (failure instanceof ApiException apiException) {
          return apiException;
        }
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, unavailableMessage, failure);
      }
    };
  }

  /**
   * Indique si l'échec est transitoire : timeout, erreur réseau ou statut {@code 429}/{@code 5xx}.
   * Les {@link ApiException} déjà classifiées (validation, réponse vide, refus métier) ne sont
   * jamais rejouées.
   */
  public static boolean isTransient(Throwable failure) {
    for (Throwable current = failure; current != null; current = current.getCause()) {
      if (current instanceof ApiException) {
        return false;
      }
      if (current instanceof ResourceAccessException
          || current instanceof HttpTimeoutException
          || current instanceof SocketTimeoutException
          || current instanceof TimeoutException) {
        return true;
      }
      if (current instanceof RestClientResponseException responseException) {
        int status = responseException.getStatusCode().value();
        if (status == 429 || status >= 500) {
          return true;
        }
      }
      if (current.getCause() == current) {
        break;
      }
    }
    return false;
  }
}

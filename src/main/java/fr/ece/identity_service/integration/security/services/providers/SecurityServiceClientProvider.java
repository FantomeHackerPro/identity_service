package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.configs.SecurityClientConfiguration;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.dtos.response.AuthorizationDecisionResponse;
import fr.ece.identity_service.integration.security.services.SecurityServiceClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Implémentation HTTP de {@link SecurityServiceClient} : appel de {@code POST
 * /api/v1/authorization/decisions} avec timeouts explicites, retries bornés sur erreurs
 * transitoires et stratégie fail closed ({@code 503 DEPENDENCY_UNAVAILABLE}).
 *
 * <p>[HYPOTHÈSE OPEN-07] L'évaluation d'une décision est traitée comme une opération idempotente
 * (lecture) : les retries bornés par {@code aspen.operations.retry.*} s'appliquent uniquement aux
 * erreurs transitoires ({@code 429}, {@code 5xx}, erreur réseau). Aucun cache des décisions.
 */
@Slf4j
@Service
public class SecurityServiceClientProvider implements SecurityServiceClient {

  static final String DECISIONS_PATH = "/api/v1/authorization/decisions";

  private final RestClient restClient;
  private final AspenOperationsProperties.RetryProperties retryProperties;

  @Autowired
  public SecurityServiceClientProvider(
      @Qualifier(SecurityClientConfiguration.SECURITY_SERVICE_REST_CLIENT) RestClient restClient,
      AspenOperationsProperties operationsProperties) {
    this(restClient, operationsProperties.retry());
  }

  SecurityServiceClientProvider(
      RestClient restClient, AspenOperationsProperties.RetryProperties retryProperties) {
    this.restClient = restClient;
    this.retryProperties = retryProperties;
  }

  @Override
  public AuthorizationDecisionResponse decide(AuthorizationDecisionRequest request) {
    int maxAttempts = retryProperties.maxAttempts();
    long delayMs = retryProperties.initialInterval();

    for (int attempt = 1; attempt <= maxAttempts; attempt++) {
      try {
        AuthorizationDecisionResponse response =
            restClient
                .post()
                .uri(DECISIONS_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AuthorizationDecisionResponse.class);
        if (response == null) {
          throw new ApiException(
              ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service returned an empty decision");
        }
        return response;
      } catch (RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        boolean transientError = status == 429 || status >= 500;
        if (!transientError || attempt == maxAttempts) {
          log.warn(
              "Security service error action={} status={} attempt={}/{}",
              request.action(),
              status,
              attempt,
              maxAttempts);
          throw new ApiException(
              ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service unavailable", ex);
        }
        delayMs = sleepBackoff(delayMs);
      } catch (ResourceAccessException ex) {
        if (attempt == maxAttempts) {
          log.warn(
              "Security service unreachable action={} attempt={}/{} reason={}",
              request.action(),
              attempt,
              maxAttempts,
              ex.getClass().getSimpleName());
          throw new ApiException(
              ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service unavailable", ex);
        }
        delayMs = sleepBackoff(delayMs);
      } catch (RestClientException ex) {
        // Réponse illisible / schéma inattendu : fail closed, jamais d'autorisation par défaut.
        log.warn(
            "Security service returned an unreadable response action={} reason={}",
            request.action(),
            ex.getClass().getSimpleName());
        throw new ApiException(
            ErrorCode.DEPENDENCY_UNAVAILABLE,
            "Security service returned an unreadable response",
            ex);
      }
    }
    throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service unavailable");
  }

  private long sleepBackoff(long delayMs) {
    if (delayMs > 0) {
      try {
        Thread.sleep(delayMs);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        throw new ApiException(
            ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service check interrupted", interrupted);
      }
    }
    return Math.round(delayMs * retryProperties.multiplier());
  }
}

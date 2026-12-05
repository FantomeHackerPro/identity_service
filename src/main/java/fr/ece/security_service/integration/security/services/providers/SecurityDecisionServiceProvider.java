package fr.ece.security_service.integration.security.services.providers;

import fr.ece.security_service.configs.exception.ApiException;
import fr.ece.security_service.configs.exception.ErrorCode;
import fr.ece.security_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.security_service.configs.properties.AspenOperationsProperties;
import fr.ece.security_service.configs.web.RestClientSupport;
import fr.ece.security_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.security_service.integration.security.dtos.response.AuthorizationDecisionResponse;
import fr.ece.security_service.integration.security.services.SecurityDecisionService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Client REST {@code SecurityDecisionService} avec timeouts explicites, retries bornés sur erreurs
 * transitoires et stratégie fail-closed ({@code 503 DEPENDENCY_UNAVAILABLE}).
 */
@Slf4j
@Service("securityDecisionService")
public class SecurityDecisionServiceProvider implements SecurityDecisionService {

  private static final String AUTHORIZE_PATH = "/api/v1/authorize";

  private final RestClient restClient;
  private final AspenOperationsProperties.RetryProperties retryProperties;
  private final MeterRegistry meterRegistry;

  @Autowired
  public SecurityDecisionServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      AspenOperationsProperties operationsProperties,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.securityService().baseUrl(),
            integrationsProperties.securityService().connectionTimeout(),
            integrationsProperties.securityService().readTimeout()),
        operationsProperties.retry(),
        meterRegistry);
  }

  SecurityDecisionServiceProvider(
      RestClient restClient, AspenOperationsProperties.RetryProperties retryProperties) {
    this(restClient, retryProperties, new SimpleMeterRegistry());
  }

  SecurityDecisionServiceProvider(
      RestClient restClient,
      AspenOperationsProperties.RetryProperties retryProperties,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.retryProperties = retryProperties;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public boolean isAuthorized(String subject, String permission, String resourceId) {
    if (subject == null || subject.isBlank() || permission == null || permission.isBlank()) {
      return false;
    }

    AuthorizationDecisionRequest payload =
        new AuthorizationDecisionRequest(subject, permission, resourceId);

    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    try {
      int maxAttempts = retryProperties.maxAttempts();
      long delayMs = retryProperties.initialInterval();

      for (int attempt = 1; attempt <= maxAttempts; attempt++) {
        try {
          AuthorizationDecisionResponse response =
              restClient
                  .post()
                  .uri(AUTHORIZE_PATH)
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(payload)
                  .retrieve()
                  .body(AuthorizationDecisionResponse.class);

          if (response == null || response.allowed() == null) {
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service returned an empty decision");
          }
          boolean allowed = response.isAllowed();
          outcome = allowed ? "allowed" : "denied";
          log.debug(
              "Security decision permission={} resourceId={} allowed={}",
              permission,
              resourceId,
              allowed);
          return allowed;
        } catch (RestClientResponseException ex) {
          int status = ex.getStatusCode().value();
          boolean transientError = status == 429 || status >= 500;
          if (!transientError || attempt == maxAttempts) {
            log.warn(
                "Security service error permission={} status={} attempt={}/{}",
                permission,
                status,
                attempt,
                maxAttempts);
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        } catch (ResourceAccessException ex) {
          if (attempt == maxAttempts) {
            log.warn(
                "Security service unreachable permission={} attempt={}/{} reason={}",
                permission,
                attempt,
                maxAttempts,
                ex.getClass().getSimpleName());
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        }
      }
      throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service unavailable");
    } finally {
      sample.stop(
          meterRegistry.timer(
              "aspen.security.authorization.checks", "permission", permission, "outcome", outcome));
    }
  }

  private void sleepBackoff(long delayMs) {
    if (delayMs <= 0) {
      return;
    }
    try {
      Thread.sleep(delayMs);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new ApiException(
          ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service check interrupted", interrupted);
    }
  }
}

package fr.ece.identity_service.integration.notification.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.notification.dtos.request.NotificationPreferenceSyncRequest;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import fr.ece.identity_service.integration.notification.services.NotificationPreferenceService;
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
 * Client REST idempotent vers Notification Service ({@code PUT
 * /api/v1/notification-preferences/{userId}}), désactivable tant que le service cible n'est pas
 * déployé ({@code aspen.integrations.notification-service.sync-enabled=false}).
 */
@Slf4j
@Service
public class NotificationPreferenceServiceProvider implements NotificationPreferenceService {

  private static final String PREFERENCES_PATH = "/api/v1/notification-preferences/{userId}";

  private final RestClient restClient;
  private final AspenOperationsProperties.RetryProperties retryProperties;
  private final boolean syncEnabled;
  private final MeterRegistry meterRegistry;

  @Autowired
  public NotificationPreferenceServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      AspenOperationsProperties operationsProperties,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.notificationService().baseUrl(),
            integrationsProperties.notificationService().connectionTimeout(),
            integrationsProperties.notificationService().readTimeout()),
        operationsProperties.retry(),
        integrationsProperties.notificationService().syncEnabled(),
        meterRegistry);
  }

  NotificationPreferenceServiceProvider(
      RestClient restClient,
      AspenOperationsProperties.RetryProperties retryProperties,
      boolean syncEnabled) {
    this(restClient, retryProperties, syncEnabled, new SimpleMeterRegistry());
  }

  NotificationPreferenceServiceProvider(
      RestClient restClient,
      AspenOperationsProperties.RetryProperties retryProperties,
      boolean syncEnabled,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.retryProperties = retryProperties;
    this.syncEnabled = syncEnabled;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public NotificationSyncStatus syncPreferences(NotificationPreferenceSyncRequest request) {
    if (request == null || request.userId() == null) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Notification sync userId is required");
    }
    if (!syncEnabled) {
      log.debug(
          "Notification Service sync disabled; skipping external sync for userId={}",
          request.userId());
      return NotificationSyncStatus.SKIPPED_DISABLED;
    }

    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    try {
      int maxAttempts = retryProperties.maxAttempts();
      long delayMs = retryProperties.initialInterval();

      for (int attempt = 1; attempt <= maxAttempts; attempt++) {
        try {
          restClient
              .put()
              .uri(PREFERENCES_PATH, request.userId())
              .contentType(MediaType.APPLICATION_JSON)
              .body(request)
              .retrieve()
              .toBodilessEntity();
          outcome = "synced";
          return NotificationSyncStatus.SYNCED;
        } catch (RestClientResponseException ex) {
          int status = ex.getStatusCode().value();
          boolean transientError = status == 429 || status >= 500;
          if (!transientError || attempt == maxAttempts) {
            log.warn(
                "Notification Service error userId={} status={} attempt={}/{}",
                request.userId(),
                status,
                attempt,
                maxAttempts);
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Notification service unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        } catch (ResourceAccessException ex) {
          if (attempt == maxAttempts) {
            log.warn(
                "Notification Service unreachable userId={} attempt={}/{} reason={}",
                request.userId(),
                attempt,
                maxAttempts,
                ex.getClass().getSimpleName());
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Notification service unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        }
      }
      throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Notification service unavailable");
    } finally {
      sample.stop(meterRegistry.timer("aspen.notification.preferences.sync", "outcome", outcome));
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
          ErrorCode.DEPENDENCY_UNAVAILABLE, "Notification service sync interrupted", interrupted);
    }
  }
}

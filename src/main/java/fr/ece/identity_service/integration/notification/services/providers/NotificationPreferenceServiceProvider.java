package fr.ece.identity_service.integration.notification.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.CorrelationIdPropagationInterceptor;
import fr.ece.identity_service.configs.web.OutboundAuthInterceptor;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.OutboundCallExecutorProvider;
import fr.ece.identity_service.configs.web.OutboundFailurePolicies;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.notification.dtos.request.NotificationPreferenceSyncRequest;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import fr.ece.identity_service.integration.notification.services.NotificationPreferenceService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Client REST idempotent vers Notification Service ({@code PUT
 * /api/v1/notification-preferences/{userId}}), désactivable tant que le service cible n'est pas
 * déployé ({@code aspen.integrations.notification-service.sync-enabled=false}) et résilient via
 * l'exécuteur outbound mutualisé.
 */
@Slf4j
@Service
public class NotificationPreferenceServiceProvider implements NotificationPreferenceService {

  private static final String PREFERENCES_PATH = "/api/v1/notification-preferences/{userId}";

  private final RestClient restClient;
  private final OutboundCallExecutor outboundCallExecutor;
  private final boolean syncEnabled;
  private final MeterRegistry meterRegistry;

  @Autowired
  public NotificationPreferenceServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      OutboundAuthInterceptor outboundAuthInterceptor,
      OutboundCallExecutor outboundCallExecutor,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.notificationService().baseUrl(),
            integrationsProperties.notificationService().connectionTimeout(),
            integrationsProperties.notificationService().readTimeout(),
            List.of(outboundAuthInterceptor, new CorrelationIdPropagationInterceptor())),
        outboundCallExecutor,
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
    this(
        restClient,
        new OutboundCallExecutorProvider(
            new AspenOperationsProperties(retryProperties, null), Clock.systemUTC(), meterRegistry),
        syncEnabled,
        meterRegistry);
  }

  private NotificationPreferenceServiceProvider(
      RestClient restClient,
      OutboundCallExecutor outboundCallExecutor,
      boolean syncEnabled,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.outboundCallExecutor = outboundCallExecutor;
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
      outboundCallExecutor.execute(
          "notification-service",
          "sync_preferences",
          () -> {
            restClient
                .put()
                .uri(PREFERENCES_PATH, request.userId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
            return null;
          },
          OutboundFailurePolicies.standard("Notification service unavailable"));
      outcome = "synced";
      return NotificationSyncStatus.SYNCED;
    } finally {
      sample.stop(meterRegistry.timer("aspen.notification.preferences.sync", "outcome", outcome));
    }
  }
}

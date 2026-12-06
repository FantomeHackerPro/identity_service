package fr.ece.identity_service.integration.notification.services.providers;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.notification.dtos.request.NotificationPreferenceSyncRequest;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationPreferenceServiceProviderTest {

  private WireMockServer wireMock;

  @BeforeEach
  void setUp() {
    wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    wireMock.start();
  }

  @AfterEach
  void tearDown() {
    if (wireMock != null) {
      wireMock.stop();
    }
  }

  @Test
  void shouldSkipExternalCallWhenSyncIsDisabled() {
    NotificationPreferenceServiceProvider provider =
        new NotificationPreferenceServiceProvider(
            RestClientSupport.buildRestClient(wireMock.baseUrl(), 1000, 1000),
            new AspenOperationsProperties.RetryProperties(3, 5, 2.0),
            false);

    NotificationSyncStatus status =
        provider.syncPreferences(
            new NotificationPreferenceSyncRequest(
                UUID.randomUUID(), "fr", Map.of("SECURITY_ALERTS", Map.of("EMAIL", true))));

    assertThat(status).isEqualTo(NotificationSyncStatus.SKIPPED_DISABLED);
    assertThat(wireMock.getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldRetryTransientErrorAndFailClosedWhenUnavailable() {
    NotificationPreferenceServiceProvider provider =
        new NotificationPreferenceServiceProvider(
            RestClientSupport.buildRestClient(wireMock.baseUrl(), 1000, 1000),
            new AspenOperationsProperties.RetryProperties(3, 5, 1.5),
            true);

    UUID userId = UUID.randomUUID();
    String path = "/api/v1/notification-preferences/" + userId;
    wireMock.stubFor(
        WireMock.put(urlEqualTo(path))
            .inScenario("retry-sync")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(aResponse().withStatus(503))
            .willSetStateTo("recovered"));
    wireMock.stubFor(
        WireMock.put(urlEqualTo(path))
            .inScenario("retry-sync")
            .whenScenarioStateIs("recovered")
            .willReturn(aResponse().withStatus(204)));

    NotificationSyncStatus status =
        provider.syncPreferences(
            new NotificationPreferenceSyncRequest(
                userId, "en", Map.of("SECURITY_ALERTS", Map.of("EMAIL", true))));

    assertThat(status).isEqualTo(NotificationSyncStatus.SYNCED);
    wireMock.verify(
        2,
        putRequestedFor(urlEqualTo(path))
            .withRequestBody(
                equalToJson(
                    """
                    {
                      "userId": "%s",
                      "preferredLocale": "en",
                      "notificationSettings": {
                        "SECURITY_ALERTS": {
                          "EMAIL": true
                        }
                      }
                    }
                    """
                        .formatted(userId))));

    wireMock.resetAll();
    wireMock.stubFor(WireMock.put(urlEqualTo(path)).willReturn(aResponse().withStatus(500)));
    assertThatThrownBy(
            () ->
                provider.syncPreferences(
                    new NotificationPreferenceSyncRequest(
                        userId, "en", Map.of("SECURITY_ALERTS", Map.of("EMAIL", true)))))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    wireMock.verify(3, putRequestedFor(urlEqualTo(path)));
  }
}

package fr.ece.identity_service.integration.security.services.providers;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SecurityDecisionServiceProviderTest {

  private static WireMockServer wireMock;
  private SecurityDecisionServiceProvider provider;

  @BeforeAll
  static void startServer() {
    wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    wireMock.start();
  }

  @AfterAll
  static void stopServer() {
    if (wireMock != null) {
      wireMock.stop();
    }
  }

  @BeforeEach
  void setUp() {
    wireMock.resetAll();
    provider =
        new SecurityDecisionServiceProvider(
            RestClientSupport.buildRestClient(wireMock.baseUrl(), 300, 500),
            new AspenOperationsProperties.RetryProperties(3, 5L, 2.0d));
  }

  @Test
  void shouldReturnAllowedOrDeniedDecision() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorize"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"allowed\":true}")));
    assertThat(provider.isAuthorized("admin-1", "USER_CREATE", null)).isTrue();

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorize"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"allowed\":false,\"reason\":\"missing role\"}")));
    assertThat(provider.isAuthorized("user-1", "USER_CREATE", null)).isFalse();
  }

  @Test
  void shouldRetryTransientErrorAndFailClosedWhenUnavailable() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorize"))
            .inScenario("retry-ok")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(aResponse().withStatus(503))
            .willSetStateTo("RECOVERED"));

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorize"))
            .inScenario("retry-ok")
            .whenScenarioStateIs("RECOVERED")
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"allowed\":true}")));

    assertThat(provider.isAuthorized("admin-1", "USER_CREATE", null)).isTrue();
    wireMock.verify(2, postRequestedFor(urlEqualTo("/api/v1/authorize")));

    wireMock.resetAll();
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorize"))
            .willReturn(aResponse().withFixedDelay(800).withStatus(200)));

    assertThatThrownBy(() -> provider.isAuthorized("admin-1", "USER_CREATE", null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
  }
}

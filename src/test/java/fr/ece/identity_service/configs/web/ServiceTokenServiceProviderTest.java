package fr.ece.identity_service.configs.web;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.enums.ServiceAuthMode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** Tests de {@link ServiceTokenServiceProvider} : cache borné, rafraîchissement, fail closed. */
class ServiceTokenServiceProviderTest {

  private static final String TOKEN_PATH = "/realms/aspen/protocol/openid-connect/token";

  private static WireMockServer wireMock;

  private MutableClock clock;
  private ListAppender<ILoggingEvent> logAppender;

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
    clock = new MutableClock(Instant.parse("2026-12-16T10:00:00Z"));
    Logger logger = (Logger) LoggerFactory.getLogger(ServiceTokenServiceProvider.class);
    logAppender = new ListAppender<>();
    logAppender.start();
    logger.addAppender(logAppender);
  }

  @Test
  void shouldReturnEmptyWhenModeIsUserBearer() {
    ServiceTokenServiceProvider provider = provider(ServiceAuthMode.USER_BEARER, "", "");
    wireMock.stubFor(
        WireMock.post(urlEqualTo(TOKEN_PATH))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"unused-token\",\"expires_in\":60}")));

    assertThat(provider.mode()).isEqualTo(ServiceAuthMode.USER_BEARER);
    assertThat(provider.technicalAccessToken()).isEmpty();
    wireMock.verify(0, postRequestedFor(urlEqualTo(TOKEN_PATH)));
  }

  @Test
  void shouldFetchAndCacheTechnicalTokenWithDedicatedClient() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo(TOKEN_PATH))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"technical-token-1\",\"expires_in\":60}")));
    ServiceTokenServiceProvider provider =
        provider(ServiceAuthMode.TECHNICAL, "identity-service-client", "svc-super-secret");

    assertThat(provider.technicalAccessToken()).contains("technical-token-1");
    assertThat(provider.technicalAccessToken()).contains("technical-token-1");

    wireMock.verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    wireMock.verify(
        postRequestedFor(urlEqualTo(TOKEN_PATH))
            .withRequestBody(containing("grant_type=client_credentials"))
            .withRequestBody(containing("client_id=identity-service-client"))
            .withRequestBody(containing("audience=aspen-security-service")));
  }

  @Test
  void shouldRefreshTechnicalTokenAfterSecureExpiry() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo(TOKEN_PATH))
            .inScenario("technical-refresh")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"technical-token-1\",\"expires_in\":60}"))
            .willSetStateTo("second"));
    wireMock.stubFor(
        WireMock.post(urlEqualTo(TOKEN_PATH))
            .inScenario("technical-refresh")
            .whenScenarioStateIs("second")
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"technical-token-2\",\"expires_in\":600}")));
    ServiceTokenServiceProvider provider =
        provider(ServiceAuthMode.TECHNICAL, "identity-service-client", "svc-super-secret");

    assertThat(provider.technicalAccessToken()).contains("technical-token-1");

    // expires_in=60 → durée effective 30 s (marge de sécurité) : le jeton doit être rafraîchi.
    clock.advanceSeconds(31);
    assertThat(provider.technicalAccessToken()).contains("technical-token-2");
    wireMock.verify(2, postRequestedFor(urlEqualTo(TOKEN_PATH)));
  }

  @Test
  void shouldFailClosedWhenTokenEndpointRejects() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo(TOKEN_PATH))
            .willReturn(aResponse().withStatus(401).withBody("{\"error\":\"invalid_client\"}")));
    ServiceTokenServiceProvider provider =
        provider(ServiceAuthMode.TECHNICAL, "identity-service-client", "svc-super-secret");

    assertThatThrownBy(provider::technicalAccessToken)
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
  }

  @Test
  void shouldFailClosedWhenTechnicalClientIsNotConfigured() {
    ServiceTokenServiceProvider provider = provider(ServiceAuthMode.TECHNICAL, "", "");

    assertThatThrownBy(provider::technicalAccessToken)
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    wireMock.verify(0, postRequestedFor(urlEqualTo(TOKEN_PATH)));
  }

  @Test
  void shouldNeverLogRawTokenOrClientSecret() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo(TOKEN_PATH))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"ghs_super_secret_token\",\"expires_in\":60}")));
    ServiceTokenServiceProvider provider =
        provider(ServiceAuthMode.TECHNICAL, "identity-service-client", "svc-super-secret");

    Optional<String> token = provider.technicalAccessToken();

    assertThat(token).contains("ghs_super_secret_token");
    assertThat(logAppender.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .noneMatch(message -> message.contains("ghs_super_secret_token"))
        .noneMatch(message -> message.contains("svc-super-secret"));
  }

  private ServiceTokenServiceProvider provider(
      ServiceAuthMode mode, String clientId, String clientSecret) {
    AspenIntegrationsProperties.KeycloakProperties keycloakProperties =
        new AspenIntegrationsProperties.KeycloakProperties(
            wireMock.baseUrl(),
            "aspen",
            new AspenIntegrationsProperties.AdminProperties("admin-client", "admin-secret"),
            5000,
            10000);
    AspenIntegrationsProperties.ServiceAuthProperties serviceAuth =
        new AspenIntegrationsProperties.ServiceAuthProperties(
            mode,
            clientId,
            clientSecret,
            "aspen-security-service",
            List.of("identity:permissions:write"));
    return new ServiceTokenServiceProvider(
        RestClientSupport.buildRestClient(wireMock.baseUrl(), 5000, 10000),
        keycloakProperties,
        serviceAuth,
        clock,
        new OutboundCallExecutorProvider(
            new AspenOperationsProperties(
                new AspenOperationsProperties.RetryProperties(2, 1, 1.0), null),
            clock,
            new SimpleMeterRegistry()));
  }

  private static final class MutableClock extends Clock {

    private Instant instant;

    private MutableClock(Instant initial) {
      this.instant = initial;
    }

    void advanceSeconds(long seconds) {
      instant = instant.plusSeconds(seconds);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}

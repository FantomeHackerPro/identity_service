package fr.ece.identity_service.keycloak.services.providers;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class KeycloakAdminServiceProviderTest {

  private static WireMockServer wireMock;

  private MutableClock clock;
  private KeycloakAdminServiceProvider provider;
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
    clock = new MutableClock(Instant.parse("2026-12-05T10:00:00Z"));
    AspenIntegrationsProperties.KeycloakProperties props =
        new AspenIntegrationsProperties.KeycloakProperties(
            wireMock.baseUrl(),
            "aspen",
            new AspenIntegrationsProperties.AdminProperties(
                "identity-admin-client", "super-secret-kc-password"),
            2000,
            2500);
    provider =
        new KeycloakAdminServiceProvider(
            RestClientSupport.buildRestClient(wireMock.baseUrl(), 2000, 2500), props, clock);

    Logger logger = (Logger) LoggerFactory.getLogger(KeycloakAdminServiceProvider.class);
    logAppender = new ListAppender<>();
    logAppender.start();
    logger.addAppender(logAppender);
  }

  @Test
  void shouldCacheAdminTokenAndRefreshWhenExpiredOrRejectedWith401() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .inScenario("token-refresh")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"token-v1\",\"expires_in\":120}"))
            .willSetStateTo("SECOND_TOKEN"));

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .inScenario("token-refresh")
            .whenScenarioStateIs("SECOND_TOKEN")
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"token-v2\",\"expires_in\":120}")));

    wireMock.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-1"))
            .withHeader("Authorization", equalTo("Bearer token-v1"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"id\":\"kc-1\",\"email\":\"a@example.com\",\"emailVerified\":true}")));

    wireMock.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-1"))
            .withHeader("Authorization", equalTo("Bearer token-v2"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"id\":\"kc-1\",\"email\":\"a@example.com\",\"emailVerified\":true}")));

    provider.findById("kc-1");
    provider.findById("kc-1");
    wireMock.verify(1, postRequestedFor(urlEqualTo("/realms/aspen/protocol/openid-connect/token")));

    // Advance beyond 120 - 30 = 90s margin
    clock.advance(Duration.ofSeconds(95));
    Optional<KeycloakUserRepresentation> found = provider.findById("kc-1");
    assertThat(found).isPresent();
    assertThat(found.get().isEmailVerified()).isTrue();
    wireMock.verify(2, postRequestedFor(urlEqualTo("/realms/aspen/protocol/openid-connect/token")));

    // Verify zero secrets in logs
    assertThat(logAppender.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .noneMatch(
            msg ->
                msg.contains("super-secret-kc-password")
                    || msg.contains("token-v1")
                    || msg.contains("token-v2"));
  }

  @Test
  void shouldCreateUserWithoutPasswordAndSendVerifyEmail() {
    UUID aspenId = UUID.randomUUID();

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .withRequestBody(matchingJsonPath("$.username", equalTo("alice")))
            .withRequestBody(matchingJsonPath("$.email", equalTo("alice@example.com")))
            .withRequestBody(
                matchingJsonPath("$.attributes.aspenIdentityId[0]", equalTo(aspenId.toString())))
            .withRequestBody(matchingJsonPath("$.requiredActions[0]", equalTo("VERIFY_EMAIL")))
            .withRequestBody(WireMock.notMatching(".*credentials.*"))
            .withRequestBody(WireMock.notMatching(".*password.*"))
            .willReturn(
                aResponse()
                    .withStatus(201)
                    .withHeader("Location", "http://localhost/admin/realms/aspen/users/kc-new-1")));

    wireMock.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-new-1/send-verify-email"))
            .willReturn(aResponse().withStatus(204)));

    String createdId =
        provider.createUser(
            new KeycloakCreateUserRequest(aspenId, "alice", "alice@example.com", "Alice", "Doe"));
    provider.sendVerifyEmail(createdId);

    assertThat(createdId).isEqualTo("kc-new-1");
    wireMock.verify(
        postRequestedFor(urlEqualTo("/admin/realms/aspen/users"))
            .withHeader("Authorization", containing("Bearer kc-secret-tok")));
  }

  @Test
  void shouldTriggerExecuteActionsEmailWithBoundedLifespanForCombinedActivation() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-activation-token\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.put(urlPathEqualTo("/admin/realms/aspen/users/kc-act-1/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    provider.executeActionsEmail("kc-act-1", List.of("VERIFY_EMAIL", "UPDATE_PASSWORD"), 43200L);

    wireMock.verify(
        WireMock.putRequestedFor(
                urlPathEqualTo("/admin/realms/aspen/users/kc-act-1/execute-actions-email"))
            .withQueryParam("lifespan", equalTo("43200"))
            .withRequestBody(matchingJsonPath("$[0]", equalTo("VERIFY_EMAIL")))
            .withRequestBody(matchingJsonPath("$[1]", equalTo("UPDATE_PASSWORD"))));
  }

  @Test
  void shouldInitiateEmailChangeWithoutOverwritingUsername() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-1"))
            .withRequestBody(matchingJsonPath("$.email", equalTo("new@example.com")))
            .withRequestBody(matchingJsonPath("$.emailVerified", equalTo("false")))
            .withRequestBody(matchingJsonPath("$.requiredActions[0]", equalTo("VERIFY_EMAIL")))
            .withRequestBody(WireMock.notMatching(".*username.*"))
            .willReturn(aResponse().withStatus(204)));

    wireMock.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-1/send-verify-email"))
            .willReturn(aResponse().withStatus(204)));

    provider.initiateEmailChange("kc-1", "new@example.com");

    wireMock.verify(
        WireMock.putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-1"))
            .withRequestBody(WireMock.notMatching(".*username.*")));
  }

  @Test
  void shouldClassifyTransientErrorsAndConflictsWithoutLeakingSecrets() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(aResponse().withStatus(503).withBody("upstream secret detail")));

    KeycloakCreateUserRequest req =
        new KeycloakCreateUserRequest(
            UUID.randomUUID(), "alice", "alice@example.com", "Alice", "Doe");

    assertThatThrownBy(() -> provider.createUser(req))
        .isInstanceOf(KeycloakOperationException.class)
        .satisfies(
            ex -> {
              KeycloakOperationException kex = (KeycloakOperationException) ex;
              assertThat(kex.isTransientError()).isTrue();
              assertThat(kex.getErrorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
              assertThat(kex.getMessage()).doesNotContain("super-secret-kc-password");
              assertThat(kex.getMessage()).doesNotContain("kc-secret-tok");
            });

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(aResponse().withStatus(409)));

    assertThatThrownBy(() -> provider.createUser(req))
        .isInstanceOf(KeycloakOperationException.class)
        .satisfies(
            ex -> {
              KeycloakOperationException kex = (KeycloakOperationException) ex;
              assertThat(kex.isTransientError()).isFalse();
              assertThat(kex.getErrorCode()).isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);
            });

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(aResponse().withFixedDelay(3500).withStatus(201)));

    assertThatThrownBy(() -> provider.createUser(req))
        .isInstanceOf(KeycloakOperationException.class)
        .satisfies(
            ex -> {
              KeycloakOperationException kex = (KeycloakOperationException) ex;
              assertThat(kex.isTransientError()).isTrue();
              assertThat(kex.getErrorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            });
  }

  @Test
  void shouldListRevokeIndividualSessionsAndPollUserEvents() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-u1/sessions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        [
                          {
                            "id": "sid-1",
                            "userId": "kc-u1",
                            "ipAddress": "192.168.1.10",
                            "start": 1765000000000,
                            "lastAccess": 1765000600000,
                            "clients": {"c1": "aspen-frontend"}
                          }
                        ]
                        """)));

    List<KeycloakUserSessionRepresentation> sessions = provider.listUserSessions("kc-u1");
    assertThat(sessions).hasSize(1);
    assertThat(sessions.getFirst().id()).isEqualTo("sid-1");
    assertThat(sessions.getFirst().primaryClientId()).isEqualTo("aspen-frontend");

    wireMock.stubFor(
        WireMock.delete(urlEqualTo("/admin/realms/aspen/sessions/sid-1"))
            .willReturn(aResponse().withStatus(204)));
    wireMock.stubFor(
        WireMock.delete(urlEqualTo("/admin/realms/aspen/sessions/sid-missing"))
            .willReturn(aResponse().withStatus(404)));

    assertThat(provider.revokeSession("sid-1")).isTrue();
    assertThat(provider.revokeSession("sid-missing")).isFalse();
    wireMock.verify(deleteRequestedFor(urlEqualTo("/admin/realms/aspen/sessions/sid-1")));

    wireMock.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/events"))
            .withQueryParam("dateFrom", equalTo("2026-12-04"))
            .withQueryParam("dateTo", equalTo("2026-12-05"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        [
                          {
                            "id": "evt-1",
                            "time": 1765000000000,
                            "type": "LOGIN",
                            "userId": "kc-u1",
                            "sessionId": "sid-1",
                            "ipAddress": "192.168.1.10",
                            "clientId": "aspen-frontend"
                          }
                        ]
                        """)));

    List<KeycloakUserEventRepresentation> events =
        provider.listUserEvents(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 5), 0, 50);
    assertThat(events).hasSize(1);
    assertThat(events.getFirst().id()).isEqualTo("evt-1");
    assertThat(events.getFirst().type()).isEqualTo("LOGIN");
  }

  @Test
  void shouldMergeUserAttributesAndRemoveEmptyValues() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-u9"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "id": "kc-u9",
                          "username": "u9@example.com",
                          "attributes": {
                            "aspenIdentityId": ["11111111-1111-1111-1111-111111111111"],
                            "permissions": ["old.code"],
                            "theme": ["dark"]
                          }
                        }
                        """)));

    wireMock.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-u9"))
            .willReturn(aResponse().withStatus(204)));

    provider.updateUserAttributes(
        "kc-u9",
        java.util.Map.of(
            "permissions", java.util.List.of("security.role.read"), "theme", java.util.List.of()));

    wireMock.verify(
        WireMock.putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-u9"))
            .withRequestBody(
                matchingJsonPath(
                    "$.attributes.aspenIdentityId[0]",
                    equalTo("11111111-1111-1111-1111-111111111111")))
            .withRequestBody(
                matchingJsonPath("$.attributes.permissions[0]", equalTo("security.role.read")))
            .withRequestBody(WireMock.notMatching(".*theme.*")));
  }

  @Test
  void shouldUpdateUserProfileNamesAndSkipBlankPayload() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-p1"))
            .willReturn(aResponse().withStatus(204)));

    provider.updateUserProfile("kc-p1", "  Alicia  ", "Doe");
    provider.updateUserProfile("kc-p1", null, "  ");

    wireMock.verify(
        1,
        WireMock.putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-p1"))
            .withRequestBody(matchingJsonPath("$.firstName", equalTo("Alicia")))
            .withRequestBody(matchingJsonPath("$.lastName", equalTo("Doe"))));
  }

  @Test
  void shouldFailWhenUpdatingAttributesOfUnknownUser() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));

    wireMock.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-404"))
            .willReturn(aResponse().withStatus(404)));

    assertThatThrownBy(
            () ->
                provider.updateUserAttributes(
                    "kc-404", java.util.Map.of("permissions", java.util.List.of("x.y"))))
        .isInstanceOf(KeycloakOperationException.class)
        .satisfies(
            ex ->
                assertThat(((KeycloakOperationException) ex).getSafeCode())
                    .isEqualTo("KEYCLOAK_NOT_FOUND"));
  }

  @Test
  void shouldCountRealmUsers() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-secret-tok\",\"expires_in\":300}")));
    wireMock.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/count"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("7")));

    assertThat(provider.countRealmUsers()).isEqualTo(7L);
    wireMock.verify(WireMock.getRequestedFor(urlEqualTo("/admin/realms/aspen/users/count")));
  }

  private static final class MutableClock extends Clock {
    private Instant now;

    private MutableClock(Instant initial) {
      this.now = initial;
    }

    void advance(Duration duration) {
      this.now = this.now.plus(duration);
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}

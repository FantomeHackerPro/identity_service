package fr.ece.identity_service.session.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.repository.InboxEventRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test de bout en bout de {@code POST /api/v1/internal/session-events} ({@code
 * ASP-ID-INC-10-003/006}, {@code WP-ID-026}) : token service → allowlist/scopes → Inbox dédupliquée
 * → {@code session_event}/{@code user_session} ; doublons SPI/polling neutralisés.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InternalSessionEventControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";
  private static final String KC_SUB = "kc-sub-spi";

  private static WireMockServer keycloakServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private InboxEventRepository inboxEventRepository;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserSessionRepository userSessionRepository;

  @BeforeAll
  static void startServer() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("spi-test-kid").generate();
    keycloakServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    keycloakServer.start();
  }

  @AfterAll
  static void stopServer() {
    if (keycloakServer != null) {
      keycloakServer.stop();
    }
  }

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        () -> keycloakServer.baseUrl() + "/realms/aspen/protocol/openid-connect/certs");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
    registry.add("aspen.security.jwt.audience", () -> AUDIENCE);
    registry.add("aspen.security.internal.allowed-client-ids", () -> "aspen-event-listener");
  }

  @BeforeEach
  void resetState() {
    sessionEventRepository.deleteAll();
    userSessionRepository.deleteAll();
    inboxEventRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
    keycloakServer.resetAll();

    keycloakServer.stubFor(
        WireMock.get(WireMock.urlEqualTo("/realms/aspen/protocol/openid-connect/certs"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(new JWKSet(rsaKey.toPublicJWK()).toString())));

    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(KC_SUB)
            .email("spi@aspen.dev")
            .username("spi")
            .emailVerified(true)
            .firstName("Spi")
            .lastName("User")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
  }

  @Test
  void allowedServiceClientIngestsPushedEventThroughInbox() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/internal/session-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-event-listener"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(batchBody("spi-evt-1", "LOGIN", "spi-sess-1")))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.received").value(1))
        .andExpect(jsonPath("$.ingested").value(1));

    Optional<fr.ece.identity_service.session.entities.InboxEvent> inbox =
        inboxEventRepository.findByDedupKey("spi-evt-1");
    org.assertj.core.api.Assertions.assertThat(inbox).isPresent();
    org.assertj.core.api.Assertions.assertThat(inbox.get().getStatus())
        .isEqualTo(InboxEventStatus.PROCESSED);
    org.assertj.core.api.Assertions.assertThat(sessionEventRepository.findAll())
        .hasSize(1)
        .first()
        .satisfies(
            e -> {
              org.assertj.core.api.Assertions.assertThat(e.getExternalEventId())
                  .isEqualTo("spi-evt-1");
            });
    org.assertj.core.api.Assertions.assertThat(userSessionRepository.findAll())
        .hasSize(1)
        .first()
        .satisfies(
            s ->
                org.assertj.core.api.Assertions.assertThat(s.getStatus())
                    .isEqualTo(SessionStatus.ACTIVE));
  }

  @Test
  void duplicatePushAndPollingAreNeutralizedByDedupKey() throws Exception {
    String body = batchBody("spi-evt-2", "LOGIN", "spi-sess-2");
    for (int i = 0; i < 2; i++) {
      mockMvc
          .perform(
              post("/api/v1/internal/session-events")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-event-listener"))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body))
          .andExpect(status().isAccepted());
    }

    org.assertj.core.api.Assertions.assertThat(sessionEventRepository.findAll()).hasSize(1);
    org.assertj.core.api.Assertions.assertThat(userSessionRepository.findAll()).hasSize(1);
    mockMvc
        .perform(
            post("/api/v1/internal/session-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-event-listener"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.received").value(1))
        .andExpect(jsonPath("$.ingested").value(0));
  }

  @Test
  void unknownServiceClientIsForbidden() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/internal/session-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("other-client"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(batchBody("spi-evt-3", "LOGIN", "spi-sess-3")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
  }

  @Test
  void emptyBatchReturns400AndUnknownTypesAreIgnored() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/internal/session-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-event-listener"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"events\":[]}"))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/v1/internal/session-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-event-listener"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"events":[{"id":"spi-evt-4","time":1767225600000,"type":"REGISTER","userId":"%s","sessionId":"s1"}]}
                    """
                        .formatted(KC_SUB)))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.received").value(1))
        .andExpect(jsonPath("$.ingested").value(0));
    org.assertj.core.api.Assertions.assertThat(inboxEventRepository.findAll()).isEmpty();
  }

  private static String batchBody(String eventId, String type, String sessionId) {
    return """
        {"events":[{"id":"%s","time":1767225600000,"type":"%s","realmId":"aspen","clientId":"web","userId":"%s","sessionId":"%s","ipAddress":"10.1.2.3"}]}
        """
        .formatted(eventId, type, KC_SUB, sessionId);
  }

  private String signToken(String clientId) throws Exception {
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject("service-account-sub")
            .issuer(ISSUER)
            .audience(List.of(AUDIENCE))
            .claim("azp", clientId)
            .claim("client_id", clientId)
            .issueTime(Date.from(Instant.now().minusSeconds(10)))
            .expirationTime(Date.from(Instant.now().plusSeconds(300)))
            .build();
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(rsaKey.getKeyID())
            .type(JOSEObjectType.JWT)
            .build();
    SignedJWT signedJwt = new SignedJWT(header, claims);
    signedJwt.sign(new RSASSASigner(rsaKey));
    return signedJwt.serialize();
  }
}

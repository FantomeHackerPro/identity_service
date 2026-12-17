package fr.ece.identity_service.session.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import fr.ece.identity_service.audit.entities.AuditEntry;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.entities.InboxEvent;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.session.repository.InboxEventRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * IT {@code WP-ID-031} ({@code ASP-ID-INC-10-016}, {@code RG-ID-INC-10-013}) : administration
 * contrôlée des événements Inbox en échec — consultation, rejeu depuis le snapshot {@code payload}
 * (V15), garde {@code @PreAuthorize} fail-closed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminInboxEventIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private InboxEventRepository inboxEventRepository;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserSessionRepository userSessionRepository;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i31-test-kid").generate();
    keycloakServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    keycloakServer.start();
    securityServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    securityServer.start();
  }

  @AfterAll
  static void stopServers() {
    if (keycloakServer != null) {
      keycloakServer.stop();
    }
    if (securityServer != null) {
      securityServer.stop();
    }
  }

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        () -> keycloakServer.baseUrl() + "/realms/aspen/protocol/openid-connect/certs");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
    registry.add("aspen.security.jwt.audience", () -> AUDIENCE);
    registry.add("aspen.integrations.keycloak.base-url", () -> keycloakServer.baseUrl());
    registry.add("aspen.integrations.security-service.base-url", () -> securityServer.baseUrl());
  }

  @BeforeEach
  void resetState() {
    sessionEventRepository.deleteAll();
    userSessionRepository.deleteAll();
    inboxEventRepository.deleteAll();
    auditTestCleaner.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
    keycloakServer.resetAll();
    securityServer.resetAll();

    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/realms/aspen/protocol/openid-connect/certs"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(new JWKSet(rsaKey.toPublicJWK()).toString())));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));
  }

  @Test
  void shouldListGetAndReplayFailedInboxEvent() throws Exception {
    String adminToken = signToken("admin-sub");
    Instant now = Instant.now();

    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-sub-inbox-it")
                .email("inbox@aspen.dev")
                .username("inboxuser")
                .emailVerified(false)
                .firstName("In")
                .lastName("Box")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    InboxEvent failed =
        inboxEventRepository.saveAndFlush(
            InboxEvent.builder()
                .dedupKey("evt-inbox-it-1")
                .source(SessionEventSource.KEYCLOAK)
                .eventType("LOGIN")
                .status(InboxEventStatus.FAILED)
                .attemptCount(1)
                .lastErrorCode("UNKNOWN_IDENTITY")
                .lastErrorMessage("No identity for Keycloak subject")
                .receivedAt(now)
                .createdAt(now)
                .updatedAt(now)
                .payload(inboxPayload("kc-sub-inbox-it", "kc-sess-inbox-it"))
                .build());

    // 1. Liste filtrée FAILED
    mockMvc
        .perform(
            get("/api/v1/admin/inbox-events")
                .param("status", "FAILED")
                .param("size", "500")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].dedupKey").value("evt-inbox-it-1"))
        .andExpect(jsonPath("$.content[0].status").value("FAILED"))
        .andExpect(jsonPath("$.content[0].lastErrorCode").value("UNKNOWN_IDENTITY"));

    // 2. Détail avec payload normalisé (consultable, sans secret)
    mockMvc
        .perform(
            get("/api/v1/admin/inbox-events/{id}", failed.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.payload.type").value("LOGIN"))
        .andExpect(jsonPath("$.payload.userId").value("kc-sub-inbox-it"));

    // 3. Rejeu contrôlé : FAILED → PROCESSED, session_event + audit
    mockMvc
        .perform(
            post("/api/v1/admin/inbox-events/{id}/retry", failed.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PROCESSED"))
        .andExpect(jsonPath("$.attemptCount").value(2));

    InboxEvent replayed = inboxEventRepository.findById(failed.getId()).orElseThrow();
    assertThat(replayed.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(replayed.getProcessedAt()).isNotNull();
    assertThat(sessionEventRepository.existsByExternalEventId("evt-inbox-it-1")).isTrue();
    assertThat(userSessionRepository.findByKeycloakSessionId("kc-sess-inbox-it")).isPresent();

    List<AuditEntry> audits =
        auditEntryRepository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
            "INBOX_EVENT", failed.getId().toString());
    assertThat(audits).hasSize(1);
    assertThat(audits.getFirst().getAction()).isEqualTo("INBOX_EVENT_RETRY");

    // 4. Second rejeu refusé : plus FAILED ⇒ 409
    mockMvc
        .perform(
            post("/api/v1/admin/inbox-events/{id}/retry", failed.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

    // 5. Inconnu ⇒ 404
    mockMvc
        .perform(
            post("/api/v1/admin/inbox-events/{id}/retry", UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isNotFound());

    assertThat(identity.getId()).isNotNull();
  }

  @Test
  void shouldDenyInboxEventAdministrationWithoutPermission() throws Exception {
    String adminToken = signToken("admin-sub");
    InboxEvent failed =
        inboxEventRepository.saveAndFlush(
            InboxEvent.builder()
                .dedupKey("evt-inbox-it-deny")
                .source(SessionEventSource.KEYCLOAK)
                .eventType("LOGIN")
                .status(InboxEventStatus.FAILED)
                .attemptCount(1)
                .receivedAt(Instant.now())
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build());

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("INBOX_EVENT_READ")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/admin/inbox-events")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("INBOX_EVENT_RETRY")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            post("/api/v1/admin/inbox-events/{id}/retry", failed.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden());

    securityServer.verify(
        postRequestedFor(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("INBOX_EVENT_RETRY"))));
  }

  private static Map<String, Object> inboxPayload(String keycloakUserId, String sessionId) {
    return Map.of(
        "rawType", "LOGIN",
        "type", "LOGIN",
        "userId", keycloakUserId,
        "sessionId", sessionId,
        "clientId", "aspen-frontend",
        "occurredAt", Instant.now().minusSeconds(60).toString(),
        "ipAddress", "127.0.0.1",
        "userAgent", "it-agent",
        "result", "SUCCESS",
        "metadata", Map.of("clientId", "aspen-frontend"));
  }

  private String signToken(String subject) throws Exception {
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject(subject)
            .issuer(ISSUER)
            .audience(List.of(AUDIENCE))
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

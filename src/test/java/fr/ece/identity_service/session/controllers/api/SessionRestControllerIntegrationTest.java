package fr.ece.identity_service.session.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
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
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.entities.AuditEntry;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.AuditResult;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.entities.SessionEvent;
import fr.ece.identity_service.session.entities.SessionEventType;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.session.services.SessionSyncService;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SessionRestControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private SessionSyncService sessionSyncService;
  @Autowired private UserSessionRepository userSessionRepository;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;

  private ListAppender<ILoggingEvent> logAppender;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i7-session-kid").generate();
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
    auditTestCleaner.deleteAll();
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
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
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/realms/aspen/protocol/openid-connect/token"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"access_token\":\"kc-admin-secret-jwt\",\"expires_in\":300}")));
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));

    Logger appLogger = (Logger) LoggerFactory.getLogger("fr.ece.identity_service");
    logAppender = new ListAppender<>();
    logAppender.start();
    appLogger.addAppender(logAppender);
  }

  @AfterEach
  void cleanSessionData() {
    sessionEventRepository.deleteAll();
    userSessionRepository.deleteAll();
  }

  @Test
  void shouldListCurrentAndOwnSessionsRevokeOwnAndPreserveCurrentSession() throws Exception {
    Instant now = Instant.now();
    UserIdentity alice = saveUser("kc-alice", "alice@aspen.dev", now);
    UserIdentity bob = saveUser("kc-bob", "bob@aspen.dev", now);

    UserSession bobsSession =
        userSessionRepository.saveAndFlush(
            UserSession.builder()
                .keycloakSessionId("kc-sid-bob")
                .userIdentityId(bob.getId())
                .startedAt(now)
                .status(SessionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());

    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-alice/sessions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        [
                          {
                            "id": "kc-sid-current",
                            "userId": "kc-alice",
                            "ipAddress": "198.51.100.10",
                            "start": %d,
                            "lastAccess": %d,
                            "clients": {"c1": "aspen-frontend"}
                          },
                          {
                            "id": "kc-sid-mobile",
                            "userId": "kc-alice",
                            "ipAddress": "198.51.100.11",
                            "start": %d,
                            "lastAccess": %d,
                            "clients": {"c2": "aspen-mobile"}
                          }
                        ]
                        """
                            .formatted(
                                now.minusSeconds(600).toEpochMilli(),
                                now.toEpochMilli(),
                                now.minusSeconds(1200).toEpochMilli(),
                                now.minusSeconds(120).toEpochMilli()))));

    String aliceToken = signToken("kc-alice", "kc-sid-current");

    // Unauthenticated -> 401
    mockMvc.perform(get("/api/v1/sessions/me")).andExpect(status().isUnauthorized());

    // List own active sessions (with bounded pagination size=500 -> 100)
    mockMvc
        .perform(
            get("/api/v1/sessions/me")
                .param("size", "500")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100))
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.content[0].current").value(true))
        .andExpect(jsonPath("$.content[0].clientId").value("aspen-frontend"))
        .andExpect(jsonPath("$.content[0].ipAddress").value("198.51.100.10"))
        .andExpect(jsonPath("$.content[0].keycloakSessionId").doesNotExist())
        .andExpect(jsonPath("$.content[1].current").value(false));

    // Current session endpoint
    mockMvc
        .perform(
            get("/api/v1/sessions/me/current")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.current").value(true))
        .andExpect(jsonPath("$.ipAddress").value("198.51.100.10"));

    // Owner cannot revoke Bob's session (404 without leaking existence)
    mockMvc
        .perform(
            delete("/api/v1/sessions/me/{sessionId}", bobsSession.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

    // Revoke other sessions while preserving current
    keycloakServer.stubFor(
        WireMock.delete(urlEqualTo("/admin/realms/aspen/sessions/kc-sid-mobile"))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            delete("/api/v1/sessions/me/others")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revokedCount").value(1))
        .andExpect(jsonPath("$.currentPreserved").value(true));

    keycloakServer.verify(
        1, deleteRequestedFor(urlEqualTo("/admin/realms/aspen/sessions/kc-sid-mobile")));
    keycloakServer.verify(
        0, deleteRequestedFor(urlEqualTo("/admin/realms/aspen/sessions/kc-sid-current")));

    UserSession mobileAfter =
        userSessionRepository.findByKeycloakSessionId("kc-sid-mobile").orElseThrow();
    assertThat(mobileAfter.getStatus()).isEqualTo(SessionStatus.REVOKED);

    // No tokens, secrets, or personal IP addresses leaked in application logs
    assertThat(logAppender.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .noneMatch(
            msg ->
                msg.contains("kc-admin-secret-jwt")
                    || msg.contains(aliceToken)
                    || msg.contains("198.51.100.10")
                    || msg.contains("198.51.100.11"));
  }

  @Test
  void shouldEnforceAdminPermissionsAuditAndFailClosedBehavior() throws Exception {
    Instant now = Instant.now();
    UserIdentity target = saveUser("kc-target", "target@aspen.dev", now);
    UserSession targetSession =
        userSessionRepository.saveAndFlush(
            UserSession.builder()
                .keycloakSessionId("kc-sid-target-1")
                .userIdentityId(target.getId())
                .startedAt(now)
                .status(SessionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());

    String adminToken = signToken("admin-sub", "admin-sid");

    // Permission denied -> 403 without leaking session existence
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("SESSION_READ_USER")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/sessions/users/{userId}", target.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    // Security Service down -> 503 fail closed
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            get("/api/v1/sessions/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    // Restore Security Service allow; Keycloak fails on targeted admin revocation -> 503 + UNKNOWN
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));
    keycloakServer.stubFor(
        WireMock.delete(urlEqualTo("/admin/realms/aspen/sessions/kc-sid-target-1"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            delete(
                    "/api/v1/sessions/users/{userId}/{sessionId}",
                    target.getId(),
                    targetSession.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    UserSession afterFailure = userSessionRepository.findById(targetSession.getId()).orElseThrow();
    assertThat(afterFailure.getStatus()).isEqualTo(SessionStatus.UNKNOWN);

    // Keycloak recovers -> global admin revocation succeeds + audit recorded
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-target/logout"))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            delete("/api/v1/sessions/users/{userId}", target.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revokedCount").value(1));

    keycloakServer.verify(
        1, postRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-target/logout")));

    // Admin history read audited
    mockMvc
        .perform(
            get("/api/v1/sessions/users/{userId}/history", target.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));

    List<AuditEntry> adminAudits =
        auditEntryRepository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
            "USER_IDENTITY", target.getId().toString());
    assertThat(adminAudits)
        .extracting(AuditEntry::getAction)
        .contains("ADMIN_SESSION_REVOKE_ALL", "ADMIN_SESSION_HISTORY_READ");
    assertThat(adminAudits)
        .allSatisfy(a -> assertThat(a.getResult()).isEqualTo(AuditResult.SUCCESS));
  }

  @Test
  void shouldPollDeduplicateReconcileAndRecordLifecycleHookRevocation() throws Exception {
    Instant now = Instant.now();
    UserIdentity user = saveUser("kc-sync-user", "sync@aspen.dev", now);

    // 1. Poll events (LOGIN repeated twice -> deduplicated)
    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/events"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        [
                          {
                            "id": "kc-evt-login-1",
                            "time": %d,
                            "type": "LOGIN",
                            "userId": "kc-sync-user",
                            "sessionId": "kc-sid-sync-1",
                            "clientId": "aspen-frontend",
                            "ipAddress": "192.0.2.44",
                            "details": {"user_agent": "Chrome/130"}
                          }
                        ]
                        """
                            .formatted(now.toEpochMilli()))));

    assertThat(sessionSyncService.pollKeycloakEvents()).isEqualTo(1);
    assertThat(sessionSyncService.pollKeycloakEvents()).isEqualTo(0);

    // Query personal history endpoint
    String userToken = signToken("kc-sync-user", "kc-sid-sync-1");
    mockMvc
        .perform(
            get("/api/v1/sessions/me/history")
                .param("eventType", "LOGIN")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].eventType").value("LOGIN"))
        .andExpect(jsonPath("$.content[0].ipAddress").value("192.0.2.44"));

    // 2. Reconciliation: Keycloak returns empty list -> active session confirmed EXPIRED
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-sync-user/sessions"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));

    assertThat(sessionSyncService.reconcileActiveSessions()).isEqualTo(1);
    assertThat(
            userSessionRepository
                .findByKeycloakSessionId("kc-sid-sync-1")
                .orElseThrow()
                .getStatus())
        .isEqualTo(SessionStatus.EXPIRED);

    // 3. Account suspension lifecycle hook creates REVOKED event in session_event
    userSessionRepository.saveAndFlush(
        UserSession.builder()
            .keycloakSessionId("kc-sid-sync-2")
            .userIdentityId(user.getId())
            .startedAt(now)
            .status(SessionStatus.ACTIVE)
            .createdAt(now)
            .updatedAt(now)
            .build());
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-sync-user"))
            .willReturn(aResponse().withStatus(204)));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-sync-user/logout"))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/suspension", user.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("admin-sub", "admin-sid"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Policy violation\"}"))
        .andExpect(status().isOk());

    assertThat(
            userSessionRepository
                .findByKeycloakSessionId("kc-sid-sync-2")
                .orElseThrow()
                .getStatus())
        .isEqualTo(SessionStatus.REVOKED);
    List<SessionEvent> allEvents = sessionEventRepository.findAll();
    assertThat(allEvents)
        .extracting(SessionEvent::getEventType)
        .contains(
            SessionEventType.LOGIN,
            SessionEventType.SESSION_EXPIRED,
            SessionEventType.SESSION_REVOKED);

    // 4. Retention purge removes events older than P90D
    sessionEventRepository.saveAndFlush(
        SessionEvent.builder()
            .userIdentityId(user.getId())
            .eventType(SessionEventType.LOGIN)
            .result(fr.ece.identity_service.session.entities.SessionEventResult.SUCCESS)
            .occurredAt(now.minus(91, ChronoUnit.DAYS))
            .source(fr.ece.identity_service.session.entities.SessionEventSource.KEYCLOAK)
            .build());
    assertThat(sessionSyncService.purgeExpiredSessionData()).isGreaterThanOrEqualTo(1);
  }

  private UserIdentity saveUser(String keycloakUserId, String email, Instant now) {
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(keycloakUserId)
            .email(email)
            .username(email.substring(0, email.indexOf('@')).toLowerCase())
            .emailVerified(true)
            .firstName("Test")
            .lastName("User")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
  }

  private String signToken(String subject, String sid) throws Exception {
    JWTClaimsSet.Builder claims =
        new JWTClaimsSet.Builder()
            .subject(subject)
            .issuer(ISSUER)
            .audience(List.of(AUDIENCE))
            .issueTime(Date.from(Instant.now().minusSeconds(10)))
            .expirationTime(Date.from(Instant.now().plusSeconds(300)));
    if (sid != null) {
      claims.claim("sid", sid);
    }
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(rsaKey.getKeyID())
            .type(JOSEObjectType.JWT)
            .build();
    SignedJWT signedJwt = new SignedJWT(header, claims.build());
    signedJwt.sign(new RSASSASigner(rsaKey));
    return signedJwt.serialize();
  }
}

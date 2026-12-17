package fr.ece.identity_service.account.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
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
import fr.ece.identity_service.account.entities.AccountLifecycleHistory;
import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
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
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AccountOnboardingIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;

  private ListAppender<ILoggingEvent> rootLogAppender;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i2-test-kid").generate();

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
    rootLogAppender = new ListAppender<>();
    rootLogAppender.start();
    appLogger.addAppender(rootLogAppender);
  }

  @Test
  void shouldRejectMissingUserCreatePermissionWith403AndFailClosedWith503WhenSecurityDown()
      throws Exception {
    String token = signToken("user-without-perm");

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(WireMock.matchingJsonPath("$.action", equalTo("identity.create")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\",\"reasonCode\":\"MISSING_PERMISSION\"}")));

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"bob@example.com\",\"firstName\":\"Bob\",\"lastName\":\"A\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"bob@example.com\",\"firstName\":\"Bob\",\"lastName\":\"A\"}"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
  }

  @Test
  void shouldRecoverWhenKeycloakTemporarilyFailsAndReplayIdempotentlyWithoutDuplicate()
      throws Exception {
    String token = signToken("admin-sub");
    String payload =
        """
        {"email":"claire@example.com","firstName":"Claire","lastName":"Martin"}
        """;

    // Attempt 1: Keycloak returns 503 -> operation FAILED retryable, local identity
    // PENDING_VERIFICATION
    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/users"))
            .withQueryParam("q", matching("aspenIdentityId:.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("Idempotency-Key", "idem-claire-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    UserIdentity localPending =
        userIdentityRepository.findByEmail("claire@example.com").orElseThrow();
    assertThat(localPending.getKeycloakUserId()).isNull();
    assertThat(localPending.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);

    AccountOperation failedOp =
        accountOperationRepository
            .findByOperationTypeAndIdempotencyKey(OperationType.CREATE_IDENTITY, "idem-claire-1")
            .orElseThrow();
    assertThat(failedOp.getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(failedOp.getAttemptCount()).isEqualTo(1);
    assertThat(failedOp.getNextRetryAt()).isNotNull();

    // Attempt 2: Keycloak recovers, replay with same Idempotency-Key succeeds
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(
                aResponse()
                    .withStatus(201)
                    .withHeader(
                        "Location", "http://localhost/admin/realms/aspen/users/kc-claire-99")));
    keycloakServer.stubFor(
        WireMock.put(urlPathEqualTo("/admin/realms/aspen/users/kc-claire-99/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    MvcResult secondResult =
        mockMvc
            .perform(
                post("/api/v1/identities")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .header("Idempotency-Key", "idem-claire-1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(localPending.getId().toString()))
            .andExpect(jsonPath("$.operationId").value(failedOp.getId().toString()))
            .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
            .andReturn();

    // Attempt 3: Replay same Idempotency-Key after COMPLETED -> no second call to Keycloak POST
    // /users
    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("Idempotency-Key", "idem-claire-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(localPending.getId().toString()))
        .andExpect(jsonPath("$.operationId").value(failedOp.getId().toString()));

    keycloakServer.verify(2, postRequestedFor(urlEqualTo("/admin/realms/aspen/users")));

    // Different payload with same Idempotency-Key -> 409
    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("Idempotency-Key", "idem-claire-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"other@example.com\",\"firstName\":\"Other\",\"lastName\":\"X\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

    // Assert no token or secret leaked in application logs
    JsonNode json = objectMapper.readTree(secondResult.getResponse().getContentAsString());
    assertThat(json.has("keycloakUserId")).isFalse();
    assertThat(rootLogAppender.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .noneMatch(
            msg ->
                msg.contains("test-admin-secret")
                    || msg.contains("kc-admin-secret-jwt")
                    || msg.contains(token));
  }

  @Test
  void shouldHandleKeycloakConflictAndEmailVerificationConfirmationFlow() throws Exception {
    String adminToken = signToken("admin-sub");

    // Keycloak 409 conflict belonging to another user -> 409 EMAIL_ALREADY_EXISTS
    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/users"))
            .withQueryParam("q", matching("aspenIdentityId:.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(aResponse().withStatus(409)));
    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/users"))
            .withQueryParam("email", equalTo("taken@example.com"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "[{\"id\":\"kc-foreign\",\"email\":\"taken@example.com\",\"attributes\":{\"aspenIdentityId\":[\"other-uuid\"]}}]")));

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"taken@example.com\",\"firstName\":\"Taken\",\"lastName\":\"User\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));

    // Nominal creation then email verification confirmation
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(
                aResponse()
                    .withStatus(201)
                    .withHeader(
                        "Location", "http://localhost/admin/realms/aspen/users/kc-verify-1")));
    keycloakServer.stubFor(
        WireMock.put(urlPathEqualTo("/admin/realms/aspen/users/kc-verify-1/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    MvcResult createdResult =
        mockMvc
            .perform(
                post("/api/v1/identities")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\"verify@example.com\",\"firstName\":\"Verify\",\"lastName\":\"Me\"}"))
            .andExpect(status().isCreated())
            .andReturn();

    UUID identityId =
        UUID.fromString(
            objectMapper
                .readTree(createdResult.getResponse().getContentAsString())
                .get("id")
                .asText());

    // Before verification: Keycloak says emailVerified=false -> 409
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-verify-1"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"id\":\"kc-verify-1\",\"email\":\"verify@example.com\",\"emailVerified\":false,\"enabled\":true}")));

    mockMvc
        .perform(
            post("/api/v1/identities/{id}/email-verification/confirmation", identityId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

    // User's /me is blocked while PENDING_VERIFICATION
    String userToken = signToken("kc-verify-1");
    mockMvc
        .perform(
            get("/api/v1/identities/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    // After verification: Keycloak says emailVerified=true -> 200 ACTIVE & /me accessible
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-verify-1"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"id\":\"kc-verify-1\",\"email\":\"verify@example.com\",\"emailVerified\":true,\"enabled\":true}")));

    mockMvc
        .perform(
            post("/api/v1/identities/{id}/email-verification/confirmation", identityId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.emailVerified").value(true));

    List<AccountLifecycleHistory> history =
        accountLifecycleHistoryRepository.findByUserIdOrderByChangedAtAsc(identityId);
    assertThat(history).hasSize(2);
    assertThat(history.get(0).getNewStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
    assertThat(history.get(1).getPreviousStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
    assertThat(history.get(1).getNewStatus()).isEqualTo(AccountStatus.ACTIVE);

    mockMvc
        .perform(
            get("/api/v1/identities/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
  }

  @Test
  void shouldResendCombinedActivationLinkAndEnforceAntiAbuseCooldown() throws Exception {
    String token = signToken("admin-resend");

    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/users"))
            .withQueryParam("q", matching("aspenIdentityId:.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(
                aResponse()
                    .withStatus(201)
                    .withHeader(
                        "Location", "http://localhost/admin/realms/aspen/users/kc-resend-1")));
    keycloakServer.stubFor(
        WireMock.put(urlPathEqualTo("/admin/realms/aspen/users/kc-resend-1/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    MvcResult created =
        mockMvc
            .perform(
                post("/api/v1/identities")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\"resend@example.com\",\"firstName\":\"Re\",\"lastName\":\"Send\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    UUID identityId =
        UUID.fromString(
            objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());

    // First resend -> 200 with recorded operation and activation timestamp
    mockMvc
        .perform(
            post("/api/v1/identities/{id}/activation/resend", identityId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(identityId.toString()))
        .andExpect(jsonPath("$.operationId").isNotEmpty());

    assertThat(userIdentityRepository.findById(identityId).orElseThrow().getActivationLastSentAt())
        .isNotNull();
    assertThat(
            accountOperationRepository.findAll().stream()
                .filter(op -> op.getOperationType() == OperationType.RESEND_ACTIVATION)
                .toList())
        .hasSize(1);

    // Second resend within cooldown -> 429 (anti-abuse protection)
    mockMvc
        .perform(
            post("/api/v1/identities/{id}/activation/resend", identityId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
  }

  @Test
  void shouldReinviteExistingPendingIdentityWithoutCreatingDuplicate() throws Exception {
    String token = signToken("admin-reinvite");

    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/users"))
            .withQueryParam("q", matching("aspenIdentityId:.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(
                aResponse()
                    .withStatus(201)
                    .withHeader(
                        "Location", "http://localhost/admin/realms/aspen/users/kc-reinvite-1")));
    keycloakServer.stubFor(
        WireMock.put(
                urlPathEqualTo("/admin/realms/aspen/users/kc-reinvite-1/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    String payload =
        "{\"email\":\"reinvite@example.com\",\"firstName\":\"Re\",\"lastName\":\"Invite\"}";

    MvcResult first =
        mockMvc
            .perform(
                post("/api/v1/identities")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
            .andExpect(status().isCreated())
            .andReturn();
    UUID identityId =
        UUID.fromString(
            objectMapper.readTree(first.getResponse().getContentAsString()).get("id").asText());

    MvcResult second =
        mockMvc
            .perform(
                post("/api/v1/identities")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
            .andExpect(status().isCreated())
            .andReturn();
    UUID secondId =
        UUID.fromString(
            objectMapper.readTree(second.getResponse().getContentAsString()).get("id").asText());

    assertThat(secondId).isEqualTo(identityId);
    assertThat(
            userIdentityRepository.findAll().stream()
                .filter(u -> "reinvite@example.com".equals(u.getEmail()))
                .toList())
        .hasSize(1);
    // No duplicate Keycloak user was provisioned on re-invitation
    keycloakServer.verify(1, postRequestedFor(urlEqualTo("/admin/realms/aspen/users")));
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

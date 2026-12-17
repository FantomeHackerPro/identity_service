package fr.ece.identity_service.account.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import fr.ece.identity_service.account.entities.AccountLifecycleHistory;
import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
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

@SpringBootTest
@AutoConfigureMockMvc
class AdminLifecycleAndQueryIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserSessionRepository userSessionRepository;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i4-test-kid").generate();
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
                    .withBody("{\"access_token\":\"kc-admin-token\",\"expires_in\":300}")));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));
  }

  @AfterEach
  void cleanSessionTables() {
    sessionEventRepository.deleteAll();
    userSessionRepository.deleteAll();
  }

  @Test
  void adminListAndThirdPartyReadShouldEnforcePermissionsFiltersAndBoundedPagination()
      throws Exception {
    Instant now = Instant.now();
    UserIdentity alice =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-alice")
                .email("alice@aspen.dev")
                .username("alice")
                .emailVerified(true)
                .firstName("Alice")
                .lastName("Martin")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-bob")
            .email("bob.admin@aspen.dev")
            .username("bob.admin")
            .emailVerified(false)
            .firstName("Bob")
            .lastName("Admin")
            .status(AccountStatus.SUSPENDED)
            .accountType(AccountType.ADMIN)
            .createdAt(now.plusSeconds(1))
            .updatedAt(now.plusSeconds(1))
            .build());

    String adminToken = signToken("admin-sub");

    // Filtered list + server-side size clamping (size=500 -> clamped to 100)
    mockMvc
        .perform(
            get("/api/v1/admin/identities")
                .param("status", "SUSPENDED")
                .param("accountType", "ADMIN")
                .param("email", "bob")
                .param("size", "500")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].email").value("bob.admin@aspen.dev"));

    // Third-party read allowed
    mockMvc
        .perform(
            get("/api/v1/identities/{id}", alice.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("alice@aspen.dev"))
        .andExpect(jsonPath("$.keycloakUserId").doesNotExist());

    // Permission denied -> 403
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("identity.read")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/identities/{id}", alice.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
  }

  @Test
  void lifecycleSuspendReactivateDisableAndSafeDeleteShouldSyncKeycloakAndBlockAccess()
      throws Exception {
    Instant now = Instant.now();
    UserIdentity target =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-lifecycle-1")
                .email("target@aspen.dev")
                .username("target")
                .emailVerified(true)
                .firstName("Target")
                .lastName("User")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    UUID id = target.getId();
    String adminToken = signToken("admin-sub");
    String userToken = signToken("kc-lifecycle-1");

    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-lifecycle-1"))
            .willReturn(aResponse().withStatus(204)));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-lifecycle-1/logout"))
            .willReturn(aResponse().withStatus(204)));

    // 1. Suspend without reason -> 400
    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/suspension", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\" \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

    // 2. Suspend nominal -> SUSPENDED + Keycloak disabled + sessions revoked + /me blocked
    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/suspension", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Security investigation\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SUSPENDED"))
        .andExpect(jsonPath("$.operationId").isNotEmpty());

    keycloakServer.verify(
        1,
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-lifecycle-1"))
            .withRequestBody(matchingJsonPath("$.enabled", equalTo("false"))));
    keycloakServer.verify(
        1, postRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-lifecycle-1/logout")));

    mockMvc
        .perform(
            get("/api/v1/identities/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    // 3. Reactivate -> ACTIVE + Keycloak enabled + /me accessible
    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/reactivation", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    keycloakServer.verify(
        1,
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-lifecycle-1"))
            .withRequestBody(matchingJsonPath("$.enabled", equalTo("true"))));

    mockMvc
        .perform(
            get("/api/v1/identities/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    // 4. Disable -> DISABLED + blocked
    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/disable", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Offboarding\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DISABLED"));

    // 5. SAFE DELETE -> DELETED, row still exists in PostgreSQL with deletedAt != null
    mockMvc
        .perform(
            delete("/api/v1/admin/identities/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"User departure\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELETED"));

    UserIdentity afterSafeDelete = userIdentityRepository.findById(id).orElseThrow();
    assertThat(afterSafeDelete.getStatus()).isEqualTo(AccountStatus.DELETED);
    assertThat(afterSafeDelete.getDeletedAt()).isNotNull();

    // 6. Reactivate within grace period clears deletedAt
    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/reactivation", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    assertThat(userIdentityRepository.findById(id).orElseThrow().getDeletedAt()).isNull();

    List<AccountLifecycleHistory> history =
        accountLifecycleHistoryRepository.findByUserIdOrderByChangedAtAsc(id);
    assertThat(history).hasSize(5);
  }

  @Test
  void shouldRecordRecoverableOperationWhenKeycloakSessionRevocationFails() throws Exception {
    Instant now = Instant.now();
    UserIdentity target =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-revoke-fail")
                .email("revokefail@aspen.dev")
                .username("revokefail")
                .emailVerified(true)
                .firstName("Revoke")
                .lastName("Fail")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-revoke-fail"))
            .willReturn(aResponse().withStatus(204)));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-revoke-fail/logout"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/suspension", target.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("admin-sub"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Incident\"}"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    List<AccountOperation> ops =
        accountOperationRepository.findByUserIdOrderByCreatedAtAsc(target.getId());
    assertThat(ops).hasSize(1);
    assertThat(ops.getFirst().getOperationType()).isEqualTo(OperationType.DISABLE_KEYCLOAK);
    assertThat(ops.getFirst().getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(ops.getFirst().getNextRetryAt()).isNotNull();
    // Security-First (ASP-ID-INC-12-010, WP-ID-032) : la restriction durable locale est
    // appliquée AVANT la révocation distante — même en cas d'échec Keycloak, le compte
    // reste suspendu (bloqué côté Identity) et l'opération FAILED est rejouable.
    assertThat(userIdentityRepository.findById(target.getId()).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.SUSPENDED);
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

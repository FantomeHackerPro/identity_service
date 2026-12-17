package fr.ece.identity_service.account.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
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
import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.entities.AuditEntry;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.AuditResult;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class AdminAccountOperationIntegrationTest extends AbstractPostgresIntegrationTest {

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
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserSessionRepository userSessionRepository;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i5-test-kid").generate();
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
  void adminOperationsListAndPermissionsShouldEnforceFiltersAndBoundedPagination()
      throws Exception {
    String adminToken = signToken("admin-sub");

    // 1. Trigger a failed creation operation (Keycloak 503) to produce both FAILED op & FAILURE
    // audit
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
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .header("Idempotency-Key", "idem-op-list-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"op@aspen.dev\",\"firstName\":\"Op\",\"lastName\":\"User\"}"))
        .andExpect(status().isServiceUnavailable());

    UserIdentity created = userIdentityRepository.findByEmail("op@aspen.dev").orElseThrow();
    List<AuditEntry> failureAudits =
        auditEntryRepository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
            "USER_IDENTITY", created.getId().toString());
    assertThat(failureAudits).hasSize(1);
    assertThat(failureAudits.getFirst().getResult()).isEqualTo(AuditResult.FAILURE);

    // 2. Query admin operations with filters + oversized page size
    mockMvc
        .perform(
            get("/api/v1/admin/account-operations")
                .param("status", "FAILED")
                .param("operationType", "CREATE_IDENTITY")
                .param("size", "500")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].status").value("FAILED"))
        .andExpect(jsonPath("$.content[0].operationType").value("CREATE_IDENTITY"));

    // 3. Permission denied -> 403
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("identity.operation.read")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/admin/account-operations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
  }

  @Test
  void concurrentRetryShouldAllowOnlyOneExecutionAndAuditSuccess() throws Exception {
    String adminToken = signToken("admin-sub");
    Instant now = Instant.now();

    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .email("concurrent@aspen.dev")
                .username("concurrent")
                .emailVerified(false)
                .firstName("Con")
                .lastName("Current")
                .status(AccountStatus.PENDING_VERIFICATION)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    AccountOperation failedOp =
        accountOperationRepository.saveAndFlush(
            AccountOperation.builder()
                .userId(identity.getId())
                .operationType(OperationType.CREATE_IDENTITY)
                .targetSystem(fr.ece.identity_service.enums.TargetSystem.KEYCLOAK)
                .targetStatus(AccountStatus.PENDING_VERIFICATION)
                .status(OperationStatus.FAILED)
                .attemptCount(1)
                .idempotencyKey("idem-concurrent-retry")
                .correlationId("corr-init")
                .lastErrorCode("KEYCLOAK_HTTP_503")
                .nextRetryAt(now.plusSeconds(1))
                .createdAt(now)
                .updatedAt(now)
                .build());

    keycloakServer.stubFor(
        WireMock.get(urlPathEqualTo("/admin/realms/aspen/users"))
            .withQueryParam("q", matching("aspenIdentityId:.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(
                aResponse()
                    .withFixedDelay(250)
                    .withStatus(201)
                    .withHeader(
                        "Location", "http://localhost/admin/realms/aspen/users/kc-concurrent-1")));
    keycloakServer.stubFor(
        WireMock.put(
                urlPathEqualTo("/admin/realms/aspen/users/kc-concurrent-1/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    List<Integer> statuses = new ArrayList<>();
    try {
      Callable<Integer> task =
          () -> {
            ready.countDown();
            start.await();
            return mockMvc
                .perform(
                    post("/api/v1/admin/account-operations/{id}/retry", failedOp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andReturn()
                .getResponse()
                .getStatus();
          };
      Future<Integer> f1 = pool.submit(task);
      Future<Integer> f2 = pool.submit(task);
      ready.await();
      start.countDown();
      statuses.add(f1.get());
      statuses.add(f2.get());
    } finally {
      pool.shutdownNow();
    }

    assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    keycloakServer.verify(1, postRequestedFor(urlEqualTo("/admin/realms/aspen/users")));

    AccountOperation completed =
        accountOperationRepository.findById(failedOp.getId()).orElseThrow();
    assertThat(completed.getStatus()).isEqualTo(OperationStatus.COMPLETED);
    assertThat(completed.getAttemptCount()).isEqualTo(2);

    // Retrying an already COMPLETED operation returns 409
    mockMvc
        .perform(
            post("/api/v1/admin/account-operations/{id}/retry", failedOp.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
  }

  @Test
  void shouldRetryFailedLifecycleOperationAndCompleteTransitionWithAudit() throws Exception {
    String adminToken = signToken("admin-sub");
    Instant now = Instant.now();

    UserIdentity activeUser =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-life-retry")
                .email("liferetry@aspen.dev")
                .username("liferetry")
                .emailVerified(true)
                .firstName("Life")
                .lastName("Retry")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    // 1. Suspension fails because Keycloak logout returns 503
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-life-retry"))
            .willReturn(aResponse().withStatus(204)));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-life-retry/logout"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            post("/api/v1/admin/identities/{id}/suspension", activeUser.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Incident\"}"))
        .andExpect(status().isServiceUnavailable());

    UUID opId =
        accountOperationRepository
            .findByUserIdOrderByCreatedAtAsc(activeUser.getId())
            .getFirst()
            .getId();

    // 2. Keycloak recovers -> admin retries operation -> identity transitions to SUSPENDED + audit
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-life-retry/logout"))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            post("/api/v1/admin/account-operations/{id}/retry", opId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.targetStatus").value("SUSPENDED"));

    assertThat(userIdentityRepository.findById(activeUser.getId()).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.SUSPENDED);

    List<AuditEntry> opAudits =
        auditEntryRepository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
            "ACCOUNT_OPERATION", opId.toString());
    assertThat(opAudits).hasSize(1);
    assertThat(opAudits.getFirst().getAction()).isEqualTo("OPERATION_RETRY");
    assertThat(opAudits.getFirst().getResult()).isEqualTo(AuditResult.SUCCESS);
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

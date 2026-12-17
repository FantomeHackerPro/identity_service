package fr.ece.identity_service.configs;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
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
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.configs.security.EndpointSecurityCatalog;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.services.SessionSyncService;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ObservabilityAndOpenApiIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private MeterRegistry meterRegistry;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;
  @Autowired private SessionSyncService sessionSyncService;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i6-test-kid").generate();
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
  static void configureProperties(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        () -> keycloakServer.baseUrl() + "/realms/aspen/protocol/openid-connect/certs");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
    registry.add("aspen.security.jwt.audience", () -> AUDIENCE);
    registry.add("aspen.integrations.keycloak.base-url", () -> keycloakServer.baseUrl());
    registry.add("aspen.integrations.security-service.base-url", () -> securityServer.baseUrl());
  }

  @BeforeEach
  void setUp() {
    keycloakServer.resetAll();
    securityServer.resetAll();
    auditTestCleaner.deleteAll();
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();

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
  }

  @Test
  void shouldExposeCompleteOpenApiSpecificationWhenAuthenticated() throws Exception {
    String token = signToken("admin-openapi");

    mockMvc
        .perform(get("/api-docs").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("ASPEN Identity Service API"))
        .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
        .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Identities")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Admin Account Lifecycle")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Admin Account Operations")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Sessions")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Preferences")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Professional")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Storage")))
        .andExpect(jsonPath("$.tags[*].name", hasItem("Directory")))
        .andExpect(jsonPath("$.paths['/api/v1/identities']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/identities/me']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/identities/me/email']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/identities/me/email/confirmation']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/identities/me/contacts']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/identities/{id}']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/identities/{id}/email-verification/confirmation']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/identities']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/identities/{id}/suspension']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/identities/{id}/reactivation']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/identities/{id}/disable']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/identities/{id}']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/account-operations']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/admin/account-operations/{id}/retry']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/sessions/me']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/sessions/me/current']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/sessions/me/history']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/sessions/users/{userId}']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/preferences/me']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/preferences/me/visibility']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/preferences/me/visibility/{fieldKey}']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/preferences/users/{userId}']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/professional/me']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/professional/me/skills']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/professional/me/certifications']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/professional/me/availability']").exists())
        .andExpect(
            jsonPath(
                    "$.paths['/api/v1/professional/users/{userId}/certifications/{certificationId}/verification']")
                .exists())
        .andExpect(jsonPath("$.paths['/api/v1/profile-files/uploads']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/profile-files/{fileId}/complete']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/profile-files/me']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/profile-files/{fileId}/download']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/directory/users']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/directory/users/{userId}']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/directory/users/{userId}/professional-profile']").exists());
  }

  @Test
  void shouldExposeEveryCataloguedRouteInOpenApi() throws Exception {
    // ASP-ID-INC-18-012 / WP-ID-058 : détection de rupture de contrat au niveau route —
    // tout endpoint retiré ou non documenté fait échouer ce test (le catalogue
    // EndpointSecurityCatalog est lui-même gardé par EndpointClassificationGateTest).
    String token = signToken("admin-openapi-contract");

    MvcResult result =
        mockMvc
            .perform(get("/api-docs").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();

    JsonNode paths =
        new ObjectMapper().readTree(result.getResponse().getContentAsString()).get("paths");
    assertThat(paths).isNotNull();

    Set<String> documented = new HashSet<>();
    paths.properties().forEach(entry -> documented.add(entry.getKey()));

    List<String> missing =
        EndpointSecurityCatalog.REST_ENDPOINTS.stream()
            .map(entry -> entry.pathPattern())
            .distinct()
            .filter(path -> !documented.contains(path))
            .toList();

    assertThat(missing)
        .as("Routes du catalogue absentes de /api-docs (rupture de contrat potentielle)")
        .isEmpty();
  }

  @Test
  void shouldProtectPrometheusAndRecordBusinessAndIntegrationMetrics() throws Exception {
    mockMvc
        .perform(get("/actuator/prometheus"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));
    keycloakServer.stubFor(
        WireMock.get(WireMock.urlPathEqualTo("/admin/realms/aspen/users"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    String kcUserId = UUID.randomUUID().toString();
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users"))
            .willReturn(
                aResponse()
                    .withStatus(201)
                    .withHeader(
                        "Location",
                        keycloakServer.baseUrl() + "/admin/realms/aspen/users/" + kcUserId)));
    keycloakServer.stubFor(
        WireMock.put(
                WireMock.urlPathEqualTo(
                    "/admin/realms/aspen/users/" + kcUserId + "/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    String adminToken = signToken("admin-metrics");
    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "email": "metrics.user@aspen.example",
                      "firstName": "Alice",
                      "lastName": "Metrics",
                      "accountType": "STANDARD"
                    }
                    """))
        .andExpect(status().isCreated());

    assertThat(meterRegistry.counter("aspen.identity.creations", "outcome", "success").count())
        .isGreaterThanOrEqualTo(1.0d);
    assertThat(
            meterRegistry
                .timer(
                    "aspen.security.authorization.checks",
                    "permission",
                    "identity.create",
                    "outcome",
                    "allowed")
                .count())
        .isGreaterThanOrEqualTo(1L);
    assertThat(
            meterRegistry
                .timer("aspen.keycloak.calls", "operation", "create_user", "outcome", "success")
                .count())
        .isGreaterThanOrEqualTo(1L);

    // ASP-ID-INC-09-016 / WP-ID-071 : la jauge Inbox n'est enregistrée qu'au premier passage
    // du worker — on force un drain pour l'exposer au scrape.
    sessionSyncService.processDueInboxEvents();

    MvcResult prometheusResult =
        mockMvc
            .perform(
                get("/actuator/prometheus")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andReturn();
    String scrape = prometheusResult.getResponse().getContentAsString();
    assertThat(scrape)
        .contains("aspen_identity_creations_total")
        .contains("aspen_security_authorization_checks_seconds")
        .contains("aspen_keycloak_calls_seconds")
        .contains("aspen_operations_backlog")
        .contains("aspen_session_inbox_backlog")
        .contains("hikaricp_connections");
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

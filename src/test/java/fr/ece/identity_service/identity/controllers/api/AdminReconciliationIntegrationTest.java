package fr.ece.identity_service.identity.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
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
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.ReconciliationDivergenceRepository;
import fr.ece.identity_service.identity.repository.ReconciliationRunRepository;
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

/**
 * IT {@code LOT-ID-11} phase 1 ({@code ASP-ID-INC-11-001..014}) : moteur de réconciliation Identity
 * ↔ Keycloak — exécution ciblée, détection/classification des divergences, correction automatique
 * bornée, résolution humaine et garde {@code @PreAuthorize} fail-closed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminReconciliationIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private ReconciliationRunRepository reconciliationRunRepository;
  @Autowired private ReconciliationDivergenceRepository reconciliationDivergenceRepository;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i11-test-kid").generate();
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
    registry.add("aspen.reconciliation.scheduling-enabled", () -> "false");
  }

  @BeforeEach
  void resetState() {
    reconciliationDivergenceRepository.deleteAll();
    reconciliationRunRepository.deleteAll();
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

  @Test
  void shouldRunTargetedReconciliationAutoFixNamesAndQueueEmailForHuman() throws Exception {
    String adminToken = signToken("admin-sub");
    Instant now = Instant.now();

    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-it-1")
                .email("alice@example.com")
                .username("alice")
                .emailVerified(true)
                .firstName("Alice")
                .lastName("Doe")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    // Réplique Keycloak divergente : prénom + email différents
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-it-1"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {"id":"kc-it-1","username":"alice","email":"other@example.com","enabled":true,
                         "emailVerified":true,"firstName":"Alicia","lastName":"Doe","attributes":{}}
                        """)));
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-it-1"))
            .willReturn(aResponse().withStatus(204)));

    // 1. Exécution ciblée : run COMPLETED + compteurs
    MvcResult runResult =
        mockMvc
            .perform(
                post("/api/v1/admin/reconciliation/runs")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"runType":"TARGETED","identityId":"%s"}
                        """
                            .formatted(identity.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.runType").value("TARGETED"))
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.identitiesScanned").value(1))
            .andExpect(jsonPath("$.divergencesDetected").value(2))
            .andExpect(jsonPath("$.divergencesAutoResolved").value(1))
            .andExpect(jsonPath("$.divergencesPendingHuman").value(1))
            .andReturn();

    JsonNode run = objectMapper.readTree(runResult.getResponse().getContentAsString());
    UUID runId = UUID.fromString(run.get("id").asText());

    // 2. Correction auto des noms poussée vers Keycloak (premier PUT = noms)
    keycloakServer.verify(
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-it-1"))
            .withRequestBody(matchingJsonPath("$.firstName", equalTo("Alice"))));

    // 3. Divergences persistées : firstName AUTO_RESOLVED, email PENDING_HUMAN
    MvcResult divs =
        mockMvc
            .perform(
                get("/api/v1/admin/reconciliation/divergences")
                    .param("runId", runId.toString())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andReturn();

    JsonNode first = objectMapper.readTree(divs.getResponse().getContentAsString());
    UUID emailDivId = null;
    UUID nameDivId = null;
    for (JsonNode d : first.get("content")) {
      if ("email".equals(d.get("attribute").asText())) {
        emailDivId = UUID.fromString(d.get("id").asText());
        assertThat(d.get("status").asText()).isEqualTo("PENDING_HUMAN");
        assertThat(d.get("severity").asText()).isEqualTo("CRITICAL");
      } else if ("firstName".equals(d.get("attribute").asText())) {
        nameDivId = UUID.fromString(d.get("id").asText());
        assertThat(d.get("status").asText()).isEqualTo("AUTO_RESOLVED");
      }
    }
    assertThat(emailDivId).isNotNull();
    assertThat(nameDivId).isNotNull();

    // 4. Résolution humaine IGNORE sur la divergence email
    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/divergences/{id}/resolve", emailDivId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"IGNORE\",\"note\":\"accepted divergence\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("RESOLVED"))
        .andExpect(jsonPath("$.resolution").value("IGNORE"))
        .andExpect(jsonPath("$.resolvedBy").value("admin-sub"));

    // 5. La divergence AUTO_RESOLVED n'est plus résolvable → 409
    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/divergences/{id}/resolve", nameDivId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"IGNORE\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

    // 6. Liste des runs
    mockMvc
        .perform(
            get("/api/v1/admin/reconciliation/runs")
                .param("type", "TARGETED")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(runId.toString()));
  }

  @Test
  void shouldDenyReconciliationAdministrationWithoutPermission() throws Exception {
    String adminToken = signToken("admin-sub");
    Instant now = Instant.now();
    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-it-deny")
                .email("deny@example.com")
                .username("denyuser")
                .firstName("Deny")
                .lastName("User")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", equalTo("identity.reconciliation.read")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/admin/reconciliation/runs")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", equalTo("identity.reconciliation.resolve")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/divergences/{id}/resolve", UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"IGNORE\"}"))
        .andExpect(status().isForbidden());

    securityServer.verify(
        postRequestedFor(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", equalTo("identity.reconciliation.resolve"))));
    assertThat(identity.getId()).isNotNull();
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

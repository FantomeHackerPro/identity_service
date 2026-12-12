package fr.ece.identity_service.integration.security;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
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
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.identity.entities.UserIdentity;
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
import org.springframework.test.web.servlet.ResultActions;

/**
 * Matrice « fail closed » de l'intégration Security au niveau endpoint (PRD d'intégration §8, §11,
 * §16 ; SEC-INT-F-006/007/008, NF-001).
 *
 * <p>Chaque scénario pilote une opération protégée réelle (lecture tierce {@code USER_READ} ou
 * suspension admin {@code USER_SUSPEND}) et vérifie que <b>seul</b> {@code 200 + decision=ALLOW}
 * autorise la poursuite :
 *
 * <ul>
 *   <li>IT-001 : ALLOW ⇒ opération exécutée, en-tête {@code Authorization} transmis à l'identique.
 *   <li>IT-002 : DENY ⇒ {@code 403} et <b>aucune mutation</b> (ni statut, ni historique, ni
 *       opération, ni appel Keycloak).
 *   <li>IT-005 : indisponibilité (5xx / 429) ⇒ fail closed ({@code 503}).
 *   <li>IT-011 : JSON invalide / réponse vide / décision inconnue ⇒ fail closed.
 *   <li>§6 (compléments) : {@code 400/401/403/404} renvoyés par Security ⇒ fail closed ; token
 *       absent ⇒ {@code 401} ; audience erronée ⇒ token rejeté.
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityDecisionFailClosedIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";
  private static final String DECISIONS_PATH = "/api/v1/authorization/decisions";
  private static final String SUSPENSION_PATH = "/api/v1/admin/identities/%s/suspension";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("failclosed-kid").generate();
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
  void resetState() {
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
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
  }

  /** IT-001 — une décision ALLOW exécute l'opération et transmet le JWT tel quel. */
  @Test
  void allowedDecisionExecutesProtectedOperationAndForwardsTokenUnchanged() throws Exception {
    UUID targetId = seedActiveIdentity("kc-allow", "allow@aspen.dev").getId();
    stubDecision(200, "{\"decision\":\"ALLOW\",\"decisionId\":\"dec-allow\"}");

    String token = signToken("admin-sub", AUDIENCE);

    mockMvc
        .perform(
            get("/api/v1/identities/{id}", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("allow@aspen.dev"));

    securityServer.verify(
        postRequestedFor(urlEqualTo(DECISIONS_PATH))
            .withHeader(HttpHeaders.AUTHORIZATION, equalTo("Bearer " + token)));
  }

  /** IT-002 — un DENY renvoie 403 et n'exécute aucune mutation métier. */
  @Test
  void deniedDecisionOnMutatingOperationReturns403WithoutSideEffect() throws Exception {
    UUID targetId = seedActiveIdentity("kc-deny", "deny@aspen.dev").getId();
    stubDecision(200, "{\"decision\":\"DENY\",\"reasonCode\":\"MISSING_PERMISSION\"}");

    attemptSuspension(targetId, signToken("admin-sub", AUDIENCE))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    assertThat(userIdentityRepository.findById(targetId).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.ACTIVE);
    assertThat(accountLifecycleHistoryRepository.findByUserIdOrderByChangedAtAsc(targetId))
        .isEmpty();
    assertThat(accountOperationRepository.findByUserIdOrderByCreatedAtAsc(targetId)).isEmpty();
    keycloakServer.verify(0, putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-deny")));
  }

  /** IT-011 — réponse illisible, vide ou décision inconnue ⇒ fail closed (503), jamais d'ALLOW. */
  @Test
  void unreadableEmptyOrUnknownDecisionFailsClosed() throws Exception {
    UUID targetId = seedActiveIdentity("kc-unreadable", "unreadable@aspen.dev").getId();
    String token = signToken("admin-sub", AUDIENCE);

    stubDecision(200, "{\"decision\":");
    assertFailClosed(token, targetId);

    stubDecision(200, "");
    assertFailClosed(token, targetId);

    stubDecision(200, "{\"decision\":\"MAYBE\"}");
    assertFailClosed(token, targetId);

    assertThat(userIdentityRepository.findById(targetId).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.ACTIVE);
  }

  /** §6 — Security renvoie 4xx (400/401/403/404) ⇒ fail closed (503). */
  @Test
  void securityClientErrorStatusesFailClosed() throws Exception {
    UUID targetId = seedActiveIdentity("kc-4xx", "client-errors@aspen.dev").getId();
    String token = signToken("admin-sub", AUDIENCE);

    for (int clientStatus : new int[] {400, 401, 403, 404}) {
      stubDecision(clientStatus, "{\"decision\":\"ALLOW\"}");
      assertFailClosed(token, targetId);
    }
  }

  /** IT-005 — indisponibilité Security (5xx) ou limitation (429) ⇒ fail closed (503). */
  @Test
  void securityServerErrorAndRateLimitFailClosed() throws Exception {
    UUID targetId = seedActiveIdentity("kc-5xx", "server-errors@aspen.dev").getId();
    String token = signToken("admin-sub", AUDIENCE);

    for (int serverStatus : new int[] {500, 503, 429}) {
      stubDecision(serverStatus, "");
      assertFailClosed(token, targetId);
    }
  }

  /** IT-003 / IT-004 — token absent ou audience erronée ⇒ 401, aucun droit accordé. */
  @Test
  void missingOrWrongAudienceTokenIsRejected() throws Exception {
    UUID targetId = seedActiveIdentity("kc-token", "token@aspen.dev").getId();

    mockMvc.perform(get("/api/v1/identities/{id}", targetId)).andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            get("/api/v1/identities/{id}", targetId)
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + signToken("admin-sub", "another-service")))
        .andExpect(status().isUnauthorized());

    securityServer.verify(0, postRequestedFor(urlEqualTo(DECISIONS_PATH)));
  }

  private void assertFailClosed(String token, UUID targetId) throws Exception {
    attemptSuspension(targetId, token)
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
    assertThat(userIdentityRepository.findById(targetId).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.ACTIVE);
  }

  private ResultActions attemptSuspension(UUID targetId, String token) throws Exception {
    return mockMvc.perform(
        post(String.format(SUSPENSION_PATH, targetId))
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reason\":\"Security review\"}"));
  }

  private void stubDecision(int status, String body) {
    securityServer.resetAll();
    var response = aResponse().withStatus(status).withHeader("Content-Type", "application/json");
    if (!body.isEmpty()) {
      response = response.withBody(body);
    }
    securityServer.stubFor(WireMock.post(urlEqualTo(DECISIONS_PATH)).willReturn(response));
  }

  private UserIdentity seedActiveIdentity(String keycloakUserId, String email) {
    Instant now = Instant.now();
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(keycloakUserId)
            .email(email)
            .emailVerified(true)
            .firstName("Fail")
            .lastName("Closed")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
  }

  private String signToken(String subject, String audience) throws Exception {
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject(subject)
            .issuer(ISSUER)
            .audience(List.of(audience))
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

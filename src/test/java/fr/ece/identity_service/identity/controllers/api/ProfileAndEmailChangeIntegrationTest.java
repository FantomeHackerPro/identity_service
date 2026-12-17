package fr.ece.identity_service.identity.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ProfileAndEmailChangeIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;

  @BeforeAll
  static void startServer() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i3-test-kid").generate();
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
    registry.add("aspen.integrations.keycloak.base-url", () -> keycloakServer.baseUrl());
  }

  @BeforeEach
  void resetState() {
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
    keycloakServer.resetAll();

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

    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-me-1"))
            .willReturn(aResponse().withStatus(204)));
  }

  @Test
  void patchMeShouldUpdateAllowedFieldsPartiallyAndIgnoreForbiddenFields() throws Exception {
    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-me-1")
            .email("me@example.com")
            .username("user-me")
            .emailVerified(true)
            .firstName("Alice")
            .lastName("OldLast")
            .phoneNumber("+33600000001")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());

    String token = signToken("kc-me-1");

    mockMvc
        .perform(
            patch("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "firstName": " Alice-Updated ",
                      "displayName": "  Alice  the  Brave ",
                      "email": "hijack@example.com",
                      "status": "SUSPENDED",
                      "keycloakUserId": "hijack-kc",
                      "accountType": "ADMIN"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.firstName").value("Alice-Updated"))
        .andExpect(jsonPath("$.displayName").value("Alice the Brave"))
        .andExpect(jsonPath("$.keycloakSyncStatus").value("SYNCED"))
        .andExpect(jsonPath("$.keycloakProfileSyncedAt").exists())
        .andExpect(jsonPath("$.lastName").value("OldLast"))
        .andExpect(jsonPath("$.phoneNumber").value("+33600000001"))
        .andExpect(jsonPath("$.email").value("me@example.com"))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.accountType").value("STANDARD"));

    // ID-S01 : displayName est purement local — jamais répliqué vers Keycloak.
    keycloakServer.verify(
        1,
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-me-1"))
            .withRequestBody(WireMock.notMatching(".*displayName.*")));

    // Clear phoneNumber with empty string, reject blank firstName
    mockMvc
        .perform(
            patch("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phoneNumber\":\"\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phoneNumber").doesNotExist());

    // Clear displayName with empty string
    mockMvc
        .perform(
            patch("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").doesNotExist());

    mockMvc
        .perform(
            patch("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"   \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
  }

  @Test
  void contactsEndpointsShouldEnforceOwnerIsolation() throws Exception {
    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-owner-a")
            .email("a@example.com")
            .username("user-a")
            .emailVerified(true)
            .firstName("OwnerA")
            .lastName("Test")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-owner-b")
            .email("b@example.com")
            .username("user-b")
            .emailVerified(true)
            .firstName("OwnerB")
            .lastName("Test")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());

    String tokenA = signToken("kc-owner-a");
    String tokenB = signToken("kc-owner-b");

    MvcResult created =
        mockMvc
            .perform(
                post("/api/v1/identities/me/contacts")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"contactType":"ALTERNATE_EMAIL","contactValue":"  Backup@Example.COM ","primary":false}
                        """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.contactValue").value("backup@example.com"))
            .andReturn();

    String contactId =
        objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

    mockMvc
        .perform(
            get("/api/v1/identities/me/contacts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));

    // Owner B cannot see or delete Owner A's contact
    mockMvc
        .perform(
            get("/api/v1/identities/me/contacts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));

    mockMvc
        .perform(
            delete("/api/v1/identities/me/contacts/{id}", contactId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

    mockMvc
        .perform(
            delete("/api/v1/identities/me/contacts/{id}", contactId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isNoContent());
  }

  @Test
  void emailChangeShouldKeepCurrentEmailUntilVerifiedInKeycloak() throws Exception {
    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-email-user")
            .email("old@example.com")
            .username("old")
            .emailVerified(true)
            .firstName("Email")
            .lastName("User")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-other-user")
            .email("taken@example.com")
            .username("taken")
            .emailVerified(true)
            .firstName("Other")
            .lastName("User")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());

    String token = signToken("kc-email-user");

    // Existing email owned by someone else -> 409
    mockMvc
        .perform(
            patch("/api/v1/identities/me/email")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newEmail\":\"TAKEN@example.com\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));

    // Keycloak unavailable -> 503 and active email unchanged
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-email-user"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            patch("/api/v1/identities/me/email")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newEmail\":\"  New.Mail@Example.COM  \"}"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    // Keycloak succeeds -> pendingEmail stored, active email still old@example.com
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-email-user"))
            .withRequestBody(matchingJsonPath("$.email", equalTo("new.mail@example.com")))
            .withRequestBody(matchingJsonPath("$.emailVerified", equalTo("false")))
            .withRequestBody(WireMock.notMatching(".*username.*"))
            .willReturn(aResponse().withStatus(204)));
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/kc-email-user/send-verify-email"))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            patch("/api/v1/identities/me/email")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newEmail\":\"  New.Mail@Example.COM  \"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("old@example.com"))
        .andExpect(jsonPath("$.pendingEmail").value("new.mail@example.com"))
        .andExpect(jsonPath("$.operationId").isNotEmpty());

    keycloakServer.verify(
        1,
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-email-user/send-verify-email")));
    keycloakServer.verify(
        0,
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-email-user"))
            .withRequestBody(matching(".*username.*")));

    UserIdentity pending =
        userIdentityRepository.findByKeycloakUserId("kc-email-user").orElseThrow();
    assertThat(pending.getPendingEmail()).isEqualTo("new.mail@example.com");
    assertThat(pending.getPendingEmailExpiresAt()).isNotNull();
    assertThat(pending.getPendingEmailExpiresAt()).isAfter(Instant.now());

    // Confirm before Keycloak verifies -> 409
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-email-user"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"id\":\"kc-email-user\",\"email\":\"new.mail@example.com\",\"emailVerified\":false,\"enabled\":true}")));

    mockMvc
        .perform(
            post("/api/v1/identities/me/email/confirmation")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

    // Confirm after Keycloak verifies -> email updated & pendingEmail cleared
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/kc-email-user"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"id\":\"kc-email-user\",\"email\":\"new.mail@example.com\",\"emailVerified\":true,\"enabled\":true}")));
    keycloakServer.stubFor(
        WireMock.post(urlEqualTo("/admin/realms/aspen/users/kc-email-user/logout"))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            post("/api/v1/identities/me/email/confirmation")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("new.mail@example.com"))
        .andExpect(jsonPath("$.pendingEmail").doesNotExist())
        .andExpect(jsonPath("$.emailVerified").value(true));

    UserIdentity updated =
        userIdentityRepository.findByKeycloakUserId("kc-email-user").orElseThrow();
    assertThat(updated.getEmail()).isEqualTo("new.mail@example.com");
    assertThat(updated.getPendingEmail()).isNull();
    assertThat(updated.getPendingEmailExpiresAt()).isNull();

    keycloakServer.verify(
        1, postRequestedFor(urlEqualTo("/admin/realms/aspen/users/kc-email-user/logout")));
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

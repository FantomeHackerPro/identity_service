package fr.ece.identity_service.identity.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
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
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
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

@SpringBootTest
@AutoConfigureMockMvc
class UserIdentityRestControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;

  @BeforeAll
  static void startWireMockServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("identity-test-kid").generate();

    keycloakServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    keycloakServer.start();

    securityServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    securityServer.start();
  }

  @AfterAll
  static void stopWireMockServers() {
    if (keycloakServer != null) {
      keycloakServer.stop();
    }
    if (securityServer != null) {
      securityServer.stop();
    }
  }

  @DynamicPropertySource
  static void registerIntegrationProperties(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        () -> keycloakServer.baseUrl() + "/realms/aspen/protocol/openid-connect/certs");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
    registry.add("aspen.security.jwt.audience", () -> AUDIENCE);
    registry.add("aspen.integrations.keycloak.base-url", () -> keycloakServer.baseUrl());
    registry.add("aspen.integrations.security-service.base-url", () -> securityServer.baseUrl());
  }

  @BeforeEach
  void resetStateAndStubs() {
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
                        "Location",
                        "http://localhost/admin/realms/aspen/users/kc-created-user-1")));

    keycloakServer.stubFor(
        WireMock.put(
                urlPathEqualTo("/admin/realms/aspen/users/kc-created-user-1/execute-actions-email"))
            .willReturn(aResponse().withStatus(204)));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\",\"reasonCode\":\"ALLOWED\"}")));
  }

  @Test
  void createIdentityRequiresAuthentication() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/identities")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"alice@example.com","firstName":"Alice","lastName":"Doe"}
                    """))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
  }

  @Test
  void createIdentityNormalizesEmailIgnoresForbiddenFieldsAndRejectsDuplicates() throws Exception {
    String token = signToken("admin-sub");

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-create-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "email": "  Alice.Doe@Example.COM ",
                      "firstName": " Alice ",
                      "lastName": " Doe ",
                      "phoneNumber": "+33 6 12 34 56 78",
                      "keycloakUserId": "attacker-kc-id",
                      "status": "ACTIVE",
                      "emailVerified": true,
                      "roles": ["SUPER_ADMIN"]
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.operationId").isNotEmpty())
        .andExpect(jsonPath("$.email").value("alice.doe@example.com"))
        .andExpect(jsonPath("$.emailVerified").value(false))
        .andExpect(jsonPath("$.firstName").value("Alice"))
        .andExpect(jsonPath("$.lastName").value("Doe"))
        .andExpect(jsonPath("$.phoneNumber").value("+33612345678"))
        .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
        .andExpect(jsonPath("$.accountType").value("STANDARD"))
        .andExpect(jsonPath("$.keycloakUserId").doesNotExist())
        .andExpect(jsonPath("$.deletedAt").doesNotExist())
        .andExpect(jsonPath("$.anonymizedAt").doesNotExist());

    UserIdentity persisted =
        userIdentityRepository.findByEmail("alice.doe@example.com").orElseThrow();
    assertThat(persisted.getKeycloakUserId()).isEqualTo("kc-created-user-1");
    assertThat(persisted.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
    assertThat(persisted.isEmailVerified()).isFalse();

    // Active l'identité : le renvoi d'activation ne s'applique qu'aux identités encore
    // PENDING_VERIFICATION (ASP-ID-INC-07-015), un email déjà rattaché à un compte actif reste
    // rejeté (EMAIL_ALREADY_EXISTS).
    persisted.setStatus(AccountStatus.ACTIVE);
    userIdentityRepository.saveAndFlush(persisted);

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-create-dup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "email": "ALICE.DOE@example.com",
                      "firstName": "Alice",
                      "lastName": "Doe"
                    }
                    """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"))
        .andExpect(jsonPath("$.traceId").value("corr-create-dup"));
  }

  @Test
  void createIdentityRejectsInvalidInputWithValidationError() throws Exception {
    String token = signToken("admin-sub");

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "email": "not-an-email",
                      "firstName": "",
                      "lastName": "Doe",
                      "phoneNumber": "invalid-phone!!!"
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
  }

  @Test
  void getMeRequiresAuthenticationAndResolvesActiveIdentityBySubject() throws Exception {
    mockMvc
        .perform(get("/api/v1/identities/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    String missingToken = signToken("kc-missing");
    mockMvc
        .perform(
            get("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + missingToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("IDENTITY_NOT_FOUND"));

    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-active-1")
            .email("active@example.com")
            .username("active")
            .emailVerified(true)
            .firstName("Active")
            .lastName("User")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());

    String activeToken = signToken("kc-active-1");
    mockMvc
        .perform(
            get("/api/v1/identities/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + activeToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("active@example.com"))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.keycloakUserId").doesNotExist())
        .andExpect(jsonPath("$.operationId").doesNotExist());
  }

  @Test
  void getMeAndProtectedEndpointsBlockNonActiveAccounts() throws Exception {
    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-pending-1")
            .email("pending@example.com")
            .username("pending")
            .emailVerified(false)
            .firstName("Pending")
            .lastName("User")
            .status(AccountStatus.PENDING_VERIFICATION)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-suspended-1")
            .email("suspended@example.com")
            .username("suspended")
            .emailVerified(true)
            .firstName("Suspended")
            .lastName("User")
            .status(AccountStatus.SUSPENDED)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());

    mockMvc
        .perform(
            get("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("kc-pending-1")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    mockMvc
        .perform(
            get("/api/v1/identities/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("kc-suspended-1")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    mockMvc
        .perform(
            post("/api/v1/identities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("kc-suspended-1"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"other@example.com","firstName":"Other","lastName":"User"}
                    """))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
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

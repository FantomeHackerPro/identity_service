package fr.ece.identity_service.account.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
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

/**
 * Test de bout en bout de {@code POST /api/v1/internal/permissions} : token service ({@code azp}) →
 * résolution sujet → fusion de l'attribut Keycloak {@code permissions}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InternalPermissionsControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";
  private static final String KC_USER_ID = "kc-user-77";

  private static WireMockServer keycloakServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;

  @BeforeAll
  static void startServer() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("perm-test-kid").generate();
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
    registry.add("aspen.security.internal.allowed-client-ids", () -> "aspen-security-service");
    registry.add("aspen.integrations.security-service.base-url", () -> keycloakServer.baseUrl());
  }

  @BeforeEach
  void resetState() {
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

    Instant now = Instant.now();
    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(KC_USER_ID)
            .email("perm@aspen.dev")
            .username("perm")
            .emailVerified(true)
            .firstName("Perm")
            .lastName("User")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
  }

  @Test
  void allowedServiceClientPublishesPermissionsAttribute() throws Exception {
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/admin/realms/aspen/users/" + KC_USER_ID))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "id": "%s",
                          "username": "perm@aspen.dev",
                          "attributes": {"aspenIdentityId": ["abc-123"]}
                        }
                        """
                            .formatted(KC_USER_ID))));
    keycloakServer.stubFor(
        WireMock.put(urlEqualTo("/admin/realms/aspen/users/" + KC_USER_ID))
            .willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            post("/api/v1/internal/permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-security-service"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"subject\":\"%s\",\"permissions\":[\"security.role.read\",\"security.role.read\",\"identity.read\"]}"
                        .formatted(KC_USER_ID)))
        .andExpect(status().isNoContent());

    keycloakServer.verify(
        putRequestedFor(urlEqualTo("/admin/realms/aspen/users/" + KC_USER_ID))
            .withRequestBody(
                matchingJsonPath("$.attributes.aspenIdentityId[0]", equalTo("abc-123")))
            .withRequestBody(
                matchingJsonPath("$.attributes.permissions[0]", equalTo("security.role.read")))
            .withRequestBody(
                matchingJsonPath("$.attributes.permissions[1]", equalTo("identity.read"))));

    keycloakServer.verify(0, postRequestedFor(urlEqualTo("/api/v1/authorization/decisions")));
  }

  @Test
  void unknownServiceClientIsForbidden() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/internal/permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("other-client"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"subject\":\"%s\",\"permissions\":[\"x.y\"]}".formatted(KC_USER_ID)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
  }

  @Test
  void unknownSubjectReturns404() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/internal/permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-security-service"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"subject\":\"no-such-sub\",\"permissions\":[\"x.y\"]}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("IDENTITY_NOT_FOUND"));
  }

  @Test
  void invalidPayloadReturns400() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/internal/permissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signToken("aspen-security-service"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"subject\":\"%s\",\"permissions\":[\"bad code!\"]}".formatted(KC_USER_ID)))
        .andExpect(status().isBadRequest());
  }

  private String signToken(String clientId) throws Exception {
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject("service-account-sub")
            .issuer(ISSUER)
            .audience(List.of(AUDIENCE))
            .claim("azp", clientId)
            .claim("client_id", clientId)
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

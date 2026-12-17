package fr.ece.identity_service.configs;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Import(SecurityFoundationTest.TestProbeControllerConfig.class)
class SecurityFoundationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer jwksServer;
  private static RSAKey rsaKey;
  private static RSAKey rogueRsaKey;

  @Autowired private MockMvc mockMvc;

  @BeforeAll
  static void startJwksServer() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("test-kid").generate();
    rogueRsaKey = new RSAKeyGenerator(2048).keyID("test-kid").generate();

    jwksServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    jwksServer.start();
    stubJwks(rsaKey);
  }

  @AfterAll
  static void stopJwksServer() {
    if (jwksServer != null) {
      jwksServer.stop();
    }
  }

  private static void stubJwks(RSAKey key) {
    jwksServer.stubFor(
        WireMock.get(urlEqualTo("/realms/aspen/protocol/openid-connect/certs"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(new JWKSet(key.toPublicJWK()).toString())));
  }

  @DynamicPropertySource
  static void registerJwtProperties(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        () -> jwksServer.baseUrl() + "/realms/aspen/protocol/openid-connect/certs");
    registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
    registry.add("aspen.security.jwt.audience", () -> AUDIENCE);
  }

  @Test
  void healthEndpointIsPublicWithoutDetailsAndPropagatesCorrelationId() throws Exception {
    mockMvc
        .perform(
            get("/actuator/health").header(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-123"))
        .andExpect(status().isOk())
        .andExpect(header().string(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-123"))
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components").doesNotExist());
  }

  @Test
  void protectedActuatorMetricsRequiresAuthentication() throws Exception {
    mockMvc
        .perform(
            get("/actuator/metrics").header(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-401"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
        .andExpect(jsonPath("$.path").value("/actuator/metrics"))
        .andExpect(jsonPath("$.traceId").value("corr-401"))
        .andExpect(jsonPath("$.timestamp").isNotEmpty());
  }

  @Test
  void swaggerIsProtectedInTestProfile() throws Exception {
    mockMvc
        .perform(get("/api-docs"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
  }

  @Test
  void validJwtAllowsProtectedEndpointAccess() throws Exception {
    String token = signToken(rsaKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));

    mockMvc
        .perform(
            get("/api/v1/test-probe/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ok"));
  }

  @Test
  void invalidSignatureExpiredWrongIssuerAndWrongAudienceReturn401() throws Exception {
    String badSig =
        signToken(rogueRsaKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));
    String expired = signToken(rsaKey, ISSUER, List.of(AUDIENCE), Instant.now().minusSeconds(120));
    String wrongIssuer =
        signToken(
            rsaKey,
            "http://evil-issuer/realms/other",
            List.of(AUDIENCE),
            Instant.now().plusSeconds(300));
    String wrongAudience =
        signToken(rsaKey, ISSUER, List.of("other-client"), Instant.now().plusSeconds(300));

    for (String badToken : List.of(badSig, expired, wrongIssuer, wrongAudience, "not-a-jwt")) {
      mockMvc
          .perform(
              get("/api/v1/test-probe/ping")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + badToken))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.status").value(401))
          .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
          .andExpect(jsonPath("$.message").value("Authentication is required"));
    }
  }

  @Test
  void jwksKeyRotationAcceptsNewKidAndRejectsRetiredKid() throws Exception {
    RSAKey rotatedKey = new RSAKeyGenerator(2048).keyID("rotated-kid").generate();
    try {
      jwksServer.stubFor(
          WireMock.get(urlEqualTo("/realms/aspen/protocol/openid-connect/certs"))
              .willReturn(
                  aResponse()
                      .withHeader("Content-Type", "application/json")
                      .withBody(new JWKSet(rotatedKey.toPublicJWK()).toString())));

      String rotatedToken =
          signToken(rotatedKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));
      String retiredToken =
          signToken(rsaKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));

      mockMvc
          .perform(
              get("/api/v1/test-probe/ping")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + rotatedToken))
          .andExpect(status().isOk());

      mockMvc
          .perform(
              get("/api/v1/test-probe/ping")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + retiredToken))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    } finally {
      stubJwks(rsaKey);
    }
  }

  @Test
  void jwksUnavailableRejectsUnverifiableToken() throws Exception {
    RSAKey unknownKey = new RSAKeyGenerator(2048).keyID("unknown-kid").generate();
    try {
      jwksServer.stubFor(
          WireMock.get(urlEqualTo("/realms/aspen/protocol/openid-connect/certs"))
              .willReturn(aResponse().withStatus(500)));

      String token =
          signToken(unknownKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));

      mockMvc
          .perform(
              get("/api/v1/test-probe/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.status").value(401))
          .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    } finally {
      stubJwks(rsaKey);
    }
  }

  @Test
  void googleIssuerTokenIsRejected() throws Exception {
    String googleToken =
        signToken(
            rsaKey,
            "https://accounts.google.com",
            List.of("google-client-id"),
            Instant.now().plusSeconds(300));

    mockMvc
        .perform(
            get("/api/v1/test-probe/ping")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + googleToken))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
  }

  @Test
  void logsDoNotExposeBearerTokenOrSecrets(CapturedOutput output) throws Exception {
    String token = signToken(rsaKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));

    mockMvc
        .perform(
            get("/api/v1/test-probe/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());

    assertThat(output.getAll())
        .doesNotContain(token)
        .doesNotContain("Bearer ")
        .doesNotContain("test-admin-secret");
  }

  @Test
  void forbiddenOperationReturnsNormalized403Json() throws Exception {
    String token = signToken(rsaKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));

    mockMvc
        .perform(
            get("/api/v1/test-probe/forbidden")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-403"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"))
        .andExpect(jsonPath("$.path").value("/api/v1/test-probe/forbidden"))
        .andExpect(jsonPath("$.traceId").value("corr-403"));
  }

  @Test
  void validationErrorAndInternalErrorFollowContractWithoutLeakingDetails() throws Exception {
    String token = signToken(rsaKey, ISSUER, List.of(AUDIENCE), Instant.now().plusSeconds(300));

    mockMvc
        .perform(
            post("/api/v1/test-probe/validate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.message", containsString("name")));

    mockMvc
        .perform(
            get("/api/v1/test-probe/boom").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.status").value(500))
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.message", not(containsString("secret-internal-detail"))));
  }

  @Test
  void corsAllowsConfiguredOriginAndRejectsUnknownOrigin() throws Exception {
    mockMvc
        .perform(
            options("/api/v1/test-probe/ping")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
        .andExpect(status().isOk())
        .andExpect(
            header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));

    mockMvc
        .perform(
            options("/api/v1/test-probe/ping")
                .header(HttpHeaders.ORIGIN, "https://untrusted.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
        .andExpect(status().isForbidden());
  }

  @Test
  void tokenWithoutAudienceOrNotYetValidIsRejected() throws Exception {
    String noAudience = signToken(rsaKey, ISSUER, List.of(), Instant.now().plusSeconds(300));
    String notYetValid =
        signToken(
            rsaKey,
            ISSUER,
            List.of(AUDIENCE),
            Instant.now().plusSeconds(600),
            Instant.now().plusSeconds(300));

    for (String badToken : List.of(noAudience, notYetValid)) {
      mockMvc
          .perform(
              get("/api/v1/test-probe/ping")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + badToken))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.status").value(401))
          .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }
  }

  @Test
  void idTokenPresentedAsAccessTokenAndTokenWithoutSubjectAreRejected() throws Exception {
    String idToken =
        signToken(
            new JWTClaimsSet.Builder()
                .subject("keycloak-user-1")
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .claim("typ", "ID")
                .issueTime(Date.from(Instant.now().minusSeconds(10)))
                .expirationTime(Date.from(Instant.now().plusSeconds(300))));
    String noSubject =
        signToken(
            new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .issueTime(Date.from(Instant.now().minusSeconds(10)))
                .expirationTime(Date.from(Instant.now().plusSeconds(300))));

    for (String badToken : List.of(idToken, noSubject)) {
      mockMvc
          .perform(
              get("/api/v1/test-probe/ping")
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + badToken))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.status").value(401))
          .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }
  }

  private String signToken(JWTClaimsSet.Builder claimsBuilder) throws Exception {
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(rsaKey.getKeyID())
            .type(JOSEObjectType.JWT)
            .build();
    SignedJWT signedJwt = new SignedJWT(header, claimsBuilder.build());
    signedJwt.sign(new RSASSASigner(rsaKey));
    return signedJwt.serialize();
  }

  private String signToken(
      RSAKey signingKey, String issuer, List<String> audience, Instant expiresAt) throws Exception {
    return signToken(signingKey, issuer, audience, expiresAt, null);
  }

  private String signToken(
      RSAKey signingKey, String issuer, List<String> audience, Instant expiresAt, Instant notBefore)
      throws Exception {
    JWTClaimsSet.Builder claimsBuilder =
        new JWTClaimsSet.Builder()
            .subject("keycloak-user-1")
            .issuer(issuer)
            .audience(audience)
            .issueTime(Date.from(Instant.now().minusSeconds(10)))
            .expirationTime(Date.from(expiresAt));
    if (notBefore != null) {
      claimsBuilder.notBeforeTime(Date.from(notBefore));
    }
    JWTClaimsSet claims = claimsBuilder.build();
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(signingKey.getKeyID())
            .type(JOSEObjectType.JWT)
            .build();
    SignedJWT signedJwt = new SignedJWT(header, claims);
    signedJwt.sign(new RSASSASigner(signingKey));
    return signedJwt.serialize();
  }

  @TestConfiguration
  static class TestProbeControllerConfig {

    @RestController
    @RequestMapping("/api/v1/test-probe")
    static class TestProbeRestController {

      @GetMapping("/ping")
      Map<String, String> ping() {
        return Map.of("status", "ok");
      }

      @GetMapping("/forbidden")
      @PreAuthorize("denyAll()")
      Map<String, String> forbidden() {
        return Map.of("status", "never");
      }

      @PostMapping("/validate")
      Map<String, String> validate(@Valid @RequestBody ProbeRequest request) {
        return Map.of("name", request.name());
      }

      @GetMapping("/boom")
      Map<String, String> boom() {
        throw new IllegalStateException("secret-internal-detail");
      }
    }

    record ProbeRequest(@NotBlank String name) {}
  }
}

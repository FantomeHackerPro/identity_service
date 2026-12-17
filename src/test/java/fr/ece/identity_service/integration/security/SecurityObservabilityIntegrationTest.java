package fr.ece.identity_service.integration.security;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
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
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Observabilité et hygiène des secrets de l'intégration Security.
 *
 * <ul>
 *   <li>le {@code correlationId} entrant est propagé à l'identique vers Security Service.
 *   <li>aucun bearer token ni en-tête {@code Authorization} n'apparaît dans les logs applicatifs, y
 *       compris sur les chemins de refus et d'erreur technique.
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityObservabilityIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";
  private static final String DECISIONS_PATH = "/api/v1/authorization/decisions";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;
  private static Logger appLogger;
  private static ListAppender<ILoggingEvent> logAppender;

  @Autowired private MockMvc mockMvc;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("obs-test-kid").generate();
    keycloakServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    keycloakServer.start();
    securityServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    securityServer.start();

    appLogger = (Logger) LoggerFactory.getLogger("fr.ece.identity_service");
    logAppender = new ListAppender<>();
    logAppender.start();
    appLogger.addAppender(logAppender);
  }

  @AfterAll
  static void stopServers() {
    appLogger.detachAppender(logAppender);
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
    registry.add("aspen.integrations.security-service.base-url", () -> securityServer.baseUrl());
  }

  @BeforeEach
  void setUp() {
    keycloakServer.resetAll();
    securityServer.resetAll();
    logAppender.list.clear();
    appLogger.setLevel(Level.INFO);
    keycloakServer.stubFor(
        WireMock.get(urlEqualTo("/realms/aspen/protocol/openid-connect/certs"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(new JWKSet(rsaKey.toPublicJWK()).toString())));
  }

  @Test
  void shouldPropagateCorrelationIdAndLogDecisionWithoutLeakingToken() throws Exception {
    securityServer.stubFor(
        WireMock.post(urlEqualTo(DECISIONS_PATH))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"decision\":\"DENY\",\"decisionId\":\"dec-777\","
                            + "\"reasonCode\":\"MISSING_PERMISSION\"}")));

    String token = signToken("actor-corr-012");

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Correlation-Id", "it-corr-012"))
        .andExpect(status().isForbidden());

    securityServer.verify(
        postRequestedFor(urlEqualTo(DECISIONS_PATH))
            .withHeader("X-Correlation-Id", equalTo("it-corr-012"))
            .withHeader(HttpHeaders.AUTHORIZATION, equalTo("Bearer " + token)));

    String logs = capturedLogs();
    assertThat(logs)
        .contains("security.decision")
        .contains("decision=DENY")
        .contains("decisionId=dec-777")
        .contains("correlationId=it-corr-012")
        .doesNotContain(token)
        .doesNotContain("Bearer ");
  }

  @Test
  void shouldPropagateServerDerivedContextInDecisionRequestBody() throws Exception {
    securityServer.stubFor(
        WireMock.post(urlEqualTo(DECISIONS_PATH))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        "{\"decision\":\"DENY\",\"decisionId\":\"dec-ctx\","
                            + "\"reasonCode\":\"MISSING_PERMISSION\"}")));

    String token = signToken("actor-ctx-014");

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Correlation-Id", "it-corr-014"))
        .andExpect(status().isForbidden());

    securityServer.verify(
        postRequestedFor(urlEqualTo(DECISIONS_PATH))
            .withRequestBody(matchingJsonPath("$.context.correlationId", equalTo("it-corr-014")))
            .withRequestBody(matchingJsonPath("$.context.tokenIssuedAt"))
            .withRequestBody(matchingJsonPath("$.context.tokenAgeSeconds")));
  }

  @Test
  void shouldNotLeakTokenWhenSecurityServiceFails() throws Exception {
    securityServer.stubFor(
        WireMock.post(urlEqualTo(DECISIONS_PATH)).willReturn(aResponse().withStatus(500)));

    String token = signToken("actor-error-013");

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Correlation-Id", "it-corr-013"))
        .andExpect(status().isServiceUnavailable());

    String logs = capturedLogs();
    assertThat(logs).doesNotContain(token).doesNotContain("Bearer ");
  }

  private String capturedLogs() {
    return logAppender.list.stream()
        .map(ILoggingEvent::getFormattedMessage)
        .collect(Collectors.joining("\n"));
  }

  private String signToken(String subject) throws Exception {
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject(subject)
            .issuer(ISSUER)
            .audience(List.of(AUDIENCE))
            .issueTime(Date.from(java.time.Instant.now().minusSeconds(10)))
            .expirationTime(Date.from(java.time.Instant.now().plusSeconds(300)))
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

package fr.ece.identity_service.preferences.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.entities.AuditEntry;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.AuditResult;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.preferences.repository.UserFieldVisibilityRepository;
import fr.ece.identity_service.preferences.repository.UserPreferencesRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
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
class PreferencesRestControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private UserPreferencesRepository userPreferencesRepository;
  @Autowired private UserFieldVisibilityRepository userFieldVisibilityRepository;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserSessionRepository userSessionRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;

  private ListAppender<ILoggingEvent> logAppender;

  @BeforeAll
  static void startServers() throws Exception {
    rsaKey = new RSAKeyGenerator(2048).keyID("i8-preferences-kid").generate();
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
    userFieldVisibilityRepository.deleteAll();
    userPreferencesRepository.deleteAll();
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
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));

    Logger appLogger = (Logger) LoggerFactory.getLogger("fr.ece.identity_service");
    logAppender = new ListAppender<>();
    logAppender.start();
    appLogger.addAppender(logAppender);
  }

  @AfterEach
  void cleanupAfter() {
    userFieldVisibilityRepository.deleteAll();
    userPreferencesRepository.deleteAll();
  }

  @Test
  void shouldManageOwnPreferencesAndVisibilityWithDefaultsAndMandatorySecurityRule()
      throws Exception {
    Instant now = Instant.now();
    UserIdentity alice =
        saveUser("kc-alice-pref", "alice.pref@aspen.dev", AccountStatus.ACTIVE, now);
    String aliceToken = signToken("kc-alice-pref");

    mockMvc
        .perform(
            get("/api/v1/preferences/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userId").value(alice.getId().toString()))
        .andExpect(jsonPath("$.preferredLocale").value("fr"))
        .andExpect(jsonPath("$.notificationSettings.SECURITY_ALERTS.EMAIL").value(true))
        .andExpect(jsonPath("$.notificationSettings.PRODUCT_UPDATES.EMAIL").value(false));

    mockMvc
        .perform(
            patch("/api/v1/preferences/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "preferredLocale": "EN",
                      "notificationSettings": {
                        "ACCOUNT_ACTIVITY": {
                          "EMAIL": true
                        }
                      }
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.preferredLocale").value("en"))
        .andExpect(jsonPath("$.notificationSettings.ACCOUNT_ACTIVITY.EMAIL").value(true))
        .andExpect(jsonPath("$.notificationSettings.SECURITY_ALERTS.EMAIL").value(true));

    mockMvc
        .perform(
            patch("/api/v1/preferences/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "notificationSettings": {
                        "SECURITY_ALERTS": {
                          "EMAIL": false
                        }
                      }
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

    mockMvc
        .perform(
            get("/api/v1/preferences/me/visibility")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.overallVisibility").value("PRIVATE"))
        .andExpect(jsonPath("$.effectiveRules.SKILLS").value("PRIVATE"));

    mockMvc
        .perform(
            put("/api/v1/preferences/me/visibility")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "rules": [
                        {"fieldKey": "PROFILE_OVERALL", "visibility": "ORGANIZATION"},
                        {"fieldKey": "SKILLS", "visibility": "PROJECT"}
                      ]
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.overallVisibility").value("ORGANIZATION"))
        .andExpect(jsonPath("$.effectiveRules.SKILLS").value("PROJECT"))
        .andExpect(jsonPath("$.effectiveRules.EMAIL").value("PRIVATE"));

    mockMvc
        .perform(
            patch("/api/v1/preferences/me/visibility/CERTIFICATIONS")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"ORGANIZATION\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fieldKey").value("CERTIFICATIONS"))
        .andExpect(jsonPath("$.visibility").value("ORGANIZATION"))
        .andExpect(jsonPath("$.defaultApplied").value(false));

    List<AuditEntry> audits = auditEntryRepository.findAll();
    assertThat(audits)
        .extracting(AuditEntry::getAction)
        .contains("PREFERENCES_UPDATED", "VISIBILITY_RULES_REPLACED", "VISIBILITY_FIELD_UPDATED");
    assertThat(audits).allMatch(entry -> entry.getResult() == AuditResult.SUCCESS);

    List<String> loggedMessages =
        logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    assertThat(loggedMessages).noneMatch(msg -> msg.contains(aliceToken));
  }

  @Test
  void shouldEnforcePermissionsAccountStatusAdminAuditAndFailClosedBehavior() throws Exception {
    Instant now = Instant.now();
    UserIdentity target =
        saveUser("kc-target-pref", "target.pref@aspen.dev", AccountStatus.ACTIVE, now);
    saveUser("kc-suspended-pref", "suspended.pref@aspen.dev", AccountStatus.SUSPENDED, now);

    String adminToken = signToken("kc-admin-pref");
    String suspendedToken = signToken("kc-suspended-pref");

    mockMvc
        .perform(get("/api/v1/preferences/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            get("/api/v1/preferences/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + suspendedToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("PREFERENCES_READ_USER")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/preferences/users/" + target.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("PREFERENCES_READ_USER")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));

    mockMvc
        .perform(
            get("/api/v1/preferences/users/" + target.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.preferences.userId").value(target.getId().toString()))
        .andExpect(jsonPath("$.visibility.overallVisibility").value("PRIVATE"));

    securityServer.verify(
        postRequestedFor(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("PREFERENCES_READ_USER")))
            .withRequestBody(
                matchingJsonPath("$.resourceId", WireMock.equalTo(target.getId().toString()))));
    assertThat(auditEntryRepository.findAll())
        .extracting(AuditEntry::getAction)
        .contains("ADMIN_PREFERENCES_READ");

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            get("/api/v1/preferences/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
  }

  private UserIdentity saveUser(String kcSub, String email, AccountStatus status, Instant now) {
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(kcSub)
            .email(email)
            .username(email.substring(0, email.indexOf('@')).toLowerCase())
            .emailVerified(true)
            .firstName("Test")
            .lastName("User")
            .status(status)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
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

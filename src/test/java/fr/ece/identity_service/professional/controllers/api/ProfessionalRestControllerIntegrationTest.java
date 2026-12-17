package fr.ece.identity_service.professional.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.preferences.repository.UserFieldVisibilityRepository;
import fr.ece.identity_service.preferences.repository.UserPreferencesRepository;
import fr.ece.identity_service.professional.entities.Skill;
import fr.ece.identity_service.professional.repository.CertificationRepository;
import fr.ece.identity_service.professional.repository.SkillRepository;
import fr.ece.identity_service.professional.repository.UserAvailabilityHistoryRepository;
import fr.ece.identity_service.professional.repository.UserEducationRepository;
import fr.ece.identity_service.professional.repository.UserLanguageRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalExperienceRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalLinkRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalProfileRepository;
import fr.ece.identity_service.professional.repository.UserSkillRepository;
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
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ProfessionalRestControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserSkillRepository userSkillRepository;
  @Autowired private UserLanguageRepository userLanguageRepository;
  @Autowired private UserProfessionalExperienceRepository experienceRepository;
  @Autowired private CertificationRepository certificationRepository;
  @Autowired private UserEducationRepository educationRepository;
  @Autowired private UserAvailabilityHistoryRepository availabilityRepository;
  @Autowired private UserProfessionalLinkRepository linkRepository;
  @Autowired private UserProfessionalProfileRepository profileRepository;
  @Autowired private SkillRepository skillRepository;
  @Autowired private UserFieldVisibilityRepository userFieldVisibilityRepository;
  @Autowired private UserPreferencesRepository userPreferencesRepository;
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
    rsaKey = new RSAKeyGenerator(2048).keyID("i9-professional-kid").generate();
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
  @AfterEach
  void resetAndClean() {
    userSkillRepository.deleteAll();
    userLanguageRepository.deleteAll();
    experienceRepository.deleteAll();
    certificationRepository.deleteAll();
    educationRepository.deleteAll();
    availabilityRepository.deleteAll();
    linkRepository.deleteAll();
    profileRepository.deleteAll();
    skillRepository.deleteAll(skillRepository.findAll().stream().filter(Skill::isCustom).toList());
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

  @Test
  void shouldManageProfessionalProfileCatalogsAvailabilityAndSoftDeletes() throws Exception {
    Instant now = Instant.now();
    UserIdentity alice = saveUser("kc-alice-pro", "alice.pro@aspen.dev", AccountStatus.ACTIVE, now);
    String token = signToken("kc-alice-pro");

    mockMvc
        .perform(
            put("/api/v1/professional/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "headline": "Principal Backend Architect",
                      "yearsOfExperience": 9,
                      "city": "Paris",
                      "country": "France"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userId").value(alice.getId().toString()))
        .andExpect(jsonPath("$.visibility").value("PRIVATE"))
        .andExpect(jsonPath("$.city").value("Paris"));

    mockMvc
        .perform(
            get("/api/v1/professional/catalog/skills")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].code").isNotEmpty());

    MvcResult skillRes =
        mockMvc
            .perform(
                post("/api/v1/professional/me/skills")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "skillCode": "JAVA",
                          "level": "EXPERT",
                          "yearsOfExperience": 8,
                          "visibility": "ORGANIZATION"
                        }
                        """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.skillCode").value("JAVA"))
            .andExpect(jsonPath("$.customSkill").value(false))
            .andReturn();
    String javaSkillId =
        objectMapper.readTree(skillRes.getResponse().getContentAsString()).get("skillId").asText();

    mockMvc
        .perform(
            post("/api/v1/professional/me/skills")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "customSkillName": "Event Sourcing",
                      "customSkillCategory": "ARCHITECTURE",
                      "level": "ADVANCED",
                      "visibility": "PROJECT"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.skillCode").value("EVENT_SOURCING"))
        .andExpect(jsonPath("$.customSkill").value(true));

    mockMvc
        .perform(
            patch("/api/v1/professional/me/skills/" + javaSkillId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"archived\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.archived").value(true));

    mockMvc
        .perform(
            get("/api/v1/professional/me/skills")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));

    mockMvc
        .perform(
            get("/api/v1/professional/me/skills?includeArchived=true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    mockMvc
        .perform(
            delete("/api/v1/professional/me/skills/" + javaSkillId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get("/api/v1/professional/me/skills?includeArchived=true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));

    mockMvc
        .perform(
            post("/api/v1/professional/me/experiences")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "employer": "ASPEN Tech",
                      "jobTitle": "Staff Engineer",
                      "startDate": "2023-01-01",
                      "currentRole": true,
                      "location": "Paris"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.currentRole").value(true));

    mockMvc
        .perform(
            post("/api/v1/professional/me/educations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "institution": "ECE Paris",
                      "degree": "Ingénieur Cybersécurité",
                      "startDate": "2018-09-01",
                      "endDate": "2023-06-30",
                      "status": "COMPLETED"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("COMPLETED"));

    mockMvc
        .perform(
            post("/api/v1/professional/me/languages")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "isoCode": "en",
                      "proficiency": "C1",
                      "visibility": "ORGANIZATION"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.isoCode").value("en"))
        .andExpect(jsonPath("$.proficiency").value("C1"));

    mockMvc
        .perform(
            post("/api/v1/professional/me/links")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "linkType": "GITHUB",
                      "label": "GitHub",
                      "url": "https://github.com/alice-aspen"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.linkType").value("GITHUB"));

    mockMvc
        .perform(
            put("/api/v1/professional/me/availability")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "status": "BUSY",
                      "startDate": "2026-10-01",
                      "allocationPercent": 100
                    }
                    """))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            put("/api/v1/professional/me/availability")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "status": "PARTIALLY_AVAILABLE",
                      "startDate": "2026-12-01",
                      "allocationPercent": 50,
                      "visibility": "ORGANIZATION"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentEntry").value(true));

    mockMvc
        .perform(
            get("/api/v1/professional/me/availability/history")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    mockMvc
        .perform(
            get("/api/v1/professional/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.skills.length()").value(1))
        .andExpect(jsonPath("$.experiences.length()").value(1))
        .andExpect(jsonPath("$.educations.length()").value(1))
        .andExpect(jsonPath("$.languages.length()").value(1))
        .andExpect(jsonPath("$.links.length()").value(1))
        .andExpect(jsonPath("$.currentAvailability.status").value("PARTIALLY_AVAILABLE"));

    List<String> loggedMessages =
        logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    assertThat(loggedMessages).noneMatch(msg -> msg.contains(token));
  }

  @Test
  void shouldEnforcePermissionsAdminCertificationVerificationValidationAndFailClosed()
      throws Exception {
    Instant now = Instant.now();
    UserIdentity owner = saveUser("kc-owner-pro", "owner.pro@aspen.dev", AccountStatus.ACTIVE, now);
    saveUser("kc-admin-pro", "admin.pro@aspen.dev", AccountStatus.ACTIVE, now);
    saveUser("kc-suspended-pro", "susp.pro@aspen.dev", AccountStatus.SUSPENDED, now);

    String ownerToken = signToken("kc-owner-pro");
    String adminToken = signToken("kc-admin-pro");
    String suspendedToken = signToken("kc-suspended-pro");

    mockMvc
        .perform(get("/api/v1/professional/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            get("/api/v1/professional/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + suspendedToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    mockMvc
        .perform(
            post("/api/v1/professional/me/links")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "linkType": "WEBSITE",
                      "url": "javascript:alert(1)"
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

    MvcResult certRes =
        mockMvc
            .perform(
                post("/api/v1/professional/me/certifications")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "name": "CKS",
                          "issuingOrganization": "CNCF",
                          "credentialReference": "LF-CKS-999",
                          "obtainedAt": "2025-11-01",
                          "expiresAt": "2027-11-01",
                          "visibility": "ORGANIZATION"
                        }
                        """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.verificationStatus").value("DECLARED"))
            .andExpect(jsonPath("$.verified").value(false))
            .andReturn();

    JsonNode certJson = objectMapper.readTree(certRes.getResponse().getContentAsString());
    String certId = certJson.get("id").asText();

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", WireMock.equalTo("CERTIFICATION_VERIFY")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            post("/api/v1/professional/users/"
                    + owner.getId()
                    + "/certifications/"
                    + certId
                    + "/verification")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"verificationStatus\":\"VERIFIED\",\"comment\":\"Checked\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", WireMock.equalTo("CERTIFICATION_VERIFY")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));

    mockMvc
        .perform(
            post("/api/v1/professional/users/"
                    + owner.getId()
                    + "/certifications/"
                    + certId
                    + "/verification")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"verificationStatus\":\"VERIFIED\",\"comment\":\"Checked\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"))
        .andExpect(jsonPath("$.verified").value(true))
        .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

    securityServer.verify(
        postRequestedFor(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", WireMock.equalTo("CERTIFICATION_VERIFY")))
            .withRequestBody(matchingJsonPath("$.resourceId", WireMock.equalTo(certId))));

    assertThat(auditEntryRepository.findAll())
        .extracting(AuditEntry::getAction)
        .contains("CERTIFICATION_VERIFICATION_UPDATED");

    // La modification des champs principaux d'une certification réinitialise la vérification à
    // DECLARED
    mockMvc
        .perform(
            patch("/api/v1/professional/me/certifications/" + certId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"credentialReference\":\"LF-CKS-EDITED\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.verificationStatus").value("DECLARED"))
        .andExpect(jsonPath("$.verified").value(false));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            get("/api/v1/professional/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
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
            .firstName("Pro")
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

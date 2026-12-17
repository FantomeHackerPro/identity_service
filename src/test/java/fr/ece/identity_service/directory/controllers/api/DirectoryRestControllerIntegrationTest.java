package fr.ece.identity_service.directory.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.LanguageProficiency;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.enums.SkillLevel;
import fr.ece.identity_service.enums.VerificationStatus;
import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.preferences.entities.UserFieldVisibility;
import fr.ece.identity_service.preferences.repository.UserFieldVisibilityRepository;
import fr.ece.identity_service.preferences.repository.UserPreferencesRepository;
import fr.ece.identity_service.professional.entities.Certification;
import fr.ece.identity_service.professional.entities.Language;
import fr.ece.identity_service.professional.entities.Skill;
import fr.ece.identity_service.professional.entities.UserAvailabilityHistory;
import fr.ece.identity_service.professional.entities.UserLanguage;
import fr.ece.identity_service.professional.entities.UserProfessionalProfile;
import fr.ece.identity_service.professional.entities.UserSkill;
import fr.ece.identity_service.professional.repository.CertificationRepository;
import fr.ece.identity_service.professional.repository.LanguageRepository;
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
import fr.ece.identity_service.storage.entities.ProfileFile;
import fr.ece.identity_service.storage.repository.ProfileFileRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.UUID;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DirectoryRestControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static WireMockServer pmServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private ProfileFileRepository profileFileRepository;
  @Autowired private UserSkillRepository userSkillRepository;
  @Autowired private UserLanguageRepository userLanguageRepository;
  @Autowired private UserProfessionalExperienceRepository experienceRepository;
  @Autowired private CertificationRepository certificationRepository;
  @Autowired private UserEducationRepository educationRepository;
  @Autowired private UserAvailabilityHistoryRepository availabilityRepository;
  @Autowired private UserProfessionalLinkRepository linkRepository;
  @Autowired private UserProfessionalProfileRepository profileRepository;
  @Autowired private SkillRepository skillRepository;
  @Autowired private LanguageRepository languageRepository;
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
    rsaKey = new RSAKeyGenerator(2048).keyID("i11-directory-kid").generate();
    keycloakServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    keycloakServer.start();
    securityServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    securityServer.start();
    pmServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    pmServer.start();
  }

  @AfterAll
  static void stopServers() {
    if (keycloakServer != null) {
      keycloakServer.stop();
    }
    if (securityServer != null) {
      securityServer.stop();
    }
    if (pmServer != null) {
      pmServer.stop();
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
    registry.add(
        "aspen.integrations.project-management-service.base-url", () -> pmServer.baseUrl());
  }

  @BeforeEach
  @AfterEach
  void resetAndClean() {
    profileFileRepository.deleteAll();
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
    pmServer.resetAll();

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
  void shouldSearchByCombinedCriteriaVerifyContextFilterPrivateAndProtectEmailEnumeration()
      throws Exception {
    Instant now = Instant.now();
    UserIdentity alice =
        saveUser(
            "kc-alice-dir", "alice.dir@aspen.dev", "Alice", "Martin", AccountStatus.ACTIVE, now);
    UserIdentity bob =
        saveUser("kc-bob-dir", "bob.dir@aspen.dev", "Bob", "Dupont", AccountStatus.ACTIVE, now);
    saveUser(
        "kc-susp-dir",
        "alice.suspended@aspen.dev",
        "Alice",
        "Suspended",
        AccountStatus.SUSPENDED,
        now);

    // Seed Alice's visibility (ORGANIZATION for skills/languages/availability/avatar/overall,
    // PRIVATE for EMAIL/PHONE)
    for (VisibilityFieldKey key :
        List.of(
            VisibilityFieldKey.PROFILE_OVERALL,
            VisibilityFieldKey.JOB_TITLE,
            VisibilityFieldKey.CITY,
            VisibilityFieldKey.SKILLS,
            VisibilityFieldKey.LANGUAGES,
            VisibilityFieldKey.AVAILABILITY,
            VisibilityFieldKey.CERTIFICATIONS,
            VisibilityFieldKey.AVATAR)) {
      userFieldVisibilityRepository.saveAndFlush(
          UserFieldVisibility.builder()
              .userIdentityId(alice.getId())
              .fieldKey(key)
              .visibility(VisibilityLevel.ORGANIZATION)
              .updatedAt(now)
              .build());
    }

    profileRepository.saveAndFlush(
        UserProfessionalProfile.builder()
            .userIdentityId(alice.getId())
            .headline("Staff Java Architect")
            .summary("Internal confidential summary")
            .yearsOfExperience(10)
            .city("Paris")
            .country("France")
            .visibility(VisibilityLevel.ORGANIZATION)
            .createdAt(now)
            .updatedAt(now)
            .build());

    Skill javaSkill = skillRepository.findByCodeIgnoreCase("JAVA").orElseThrow();
    Skill springSkill = skillRepository.findByCodeIgnoreCase("SPRING_BOOT").orElseThrow();
    userSkillRepository.saveAllAndFlush(
        List.of(
            UserSkill.builder()
                .userIdentityId(alice.getId())
                .skill(javaSkill)
                .level(SkillLevel.EXPERT)
                .visibility(VisibilityLevel.ORGANIZATION)
                .archived(false)
                .createdAt(now)
                .updatedAt(now)
                .build(),
            UserSkill.builder()
                .userIdentityId(alice.getId())
                .skill(springSkill)
                .level(SkillLevel.EXPERT)
                .visibility(VisibilityLevel.PRIVATE)
                .archived(false)
                .createdAt(now)
                .updatedAt(now)
                .build()));

    Language en = languageRepository.findByIsoCodeIgnoreCase("en").orElseThrow();
    userLanguageRepository.saveAndFlush(
        UserLanguage.builder()
            .userIdentityId(alice.getId())
            .language(en)
            .proficiency(LanguageProficiency.C1)
            .visibility(VisibilityLevel.ORGANIZATION)
            .archived(false)
            .createdAt(now)
            .updatedAt(now)
            .build());

    availabilityRepository.saveAndFlush(
        UserAvailabilityHistory.builder()
            .userIdentityId(alice.getId())
            .status(AvailabilityStatus.AVAILABLE)
            .startDate(LocalDate.of(2026, 12, 1))
            .currentEntry(true)
            .visibility(VisibilityLevel.ORGANIZATION)
            .createdAt(now)
            .updatedAt(now)
            .build());

    certificationRepository.saveAndFlush(
        Certification.builder()
            .userIdentityId(alice.getId())
            .name("AWS Architect")
            .issuingOrganization("AWS")
            .obtainedAt(LocalDate.of(2025, 1, 1))
            .verificationStatus(VerificationStatus.VERIFIED)
            .verifiedAt(now)
            .visibility(VisibilityLevel.ORGANIZATION)
            .archived(false)
            .createdAt(now)
            .updatedAt(now)
            .build());

    ProfileFile aliceAvatar =
        profileFileRepository.saveAndFlush(
            ProfileFile.builder()
                .userIdentityId(alice.getId())
                .category(ProfileFileCategory.AVATAR)
                .originalFileName("alice.png")
                .objectKey("users/" + alice.getId() + "/avatar/alice.png")
                .contentType("image/png")
                .sizeBytes(1024L)
                .status(ProfileFileStatus.AVAILABLE)
                .visibility(VisibilityLevel.ORGANIZATION)
                .createdAt(now)
                .updatedAt(now)
                .build());

    UUID orgId = UUID.randomUUID();
    pmServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/memberships/verify"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "member": true,
                          "memberIdentityIds": ["%s", "%s"],
                          "sharedOrganization": true,
                          "sharedProject": false
                        }
                        """
                            .formatted(alice.getId(), bob.getId()))));

    String bobToken = signToken("kc-bob-dir");

    // Combined search finds Alice, exposes visible JAVA & avatar, hides PRIVATE SPRING_BOOT &
    // email, excludes SUSPENDED Alice
    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("q", "Alice Martin")
                .param("skills", "JAVA")
                .param("languages", "en")
                .param("availability", "AVAILABLE")
                .param("organizationId", orgId.toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].userId").value(alice.getId().toString()))
        .andExpect(jsonPath("$.content[0].email").doesNotExist())
        .andExpect(jsonPath("$.content[0].headline").value("Staff Java Architect"))
        .andExpect(jsonPath("$.content[0].city").value("Paris"))
        .andExpect(jsonPath("$.content[0].country").doesNotExist())
        .andExpect(jsonPath("$.content[0].avatarFileId").value(aliceAvatar.getId().toString()))
        .andExpect(jsonPath("$.content[0].visibleSkillCodes[0]").value("JAVA"))
        .andExpect(jsonPath("$.content[0].visibleSkillCodes.length()").value(1))
        .andExpect(jsonPath("$.content[0].verifiedCertificationPresent").value(true));

    // Searching by a PRIVATE skill returns 0 results (no inference leak)
    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("skills", "SPRING_BOOT")
                .param("organizationId", orgId.toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));

    // Detailed profile & professional profile respect PRIVATE rules
    mockMvc
        .perform(
            get("/api/v1/directory/users/" + alice.getId())
                .param("organizationId", orgId.toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").doesNotExist())
        .andExpect(jsonPath("$.phoneNumber").doesNotExist())
        .andExpect(jsonPath("$.professionalProfile.summary").doesNotExist())
        .andExpect(jsonPath("$.professionalProfile.skills.length()").value(1));

    mockMvc
        .perform(
            get("/api/v1/directory/users/" + alice.getId() + "/professional-profile")
                .param("organizationId", orgId.toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.skills[0].skillCode").value("JAVA"))
        .andExpect(jsonPath("$.certifications[0].verified").value(true));

    // Email lookup denied without DIRECTORY_SEARCH_BY_EMAIL
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("DIRECTORY_SEARCH_BY_EMAIL")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("email", "alice.dir@aspen.dev")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    // Email lookup allowed + audited when DIRECTORY_SEARCH_BY_EMAIL granted
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("DIRECTORY_SEARCH_BY_EMAIL")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("email", "alice.dir@aspen.dev")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1));

    assertThat(auditEntryRepository.findAll())
        .extracting(AuditEntry::getAction)
        .contains("DIRECTORY_PROFILE_VIEWED", "DIRECTORY_SEARCH_EXECUTED");

    List<String> loggedMessages =
        logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    assertThat(loggedMessages).noneMatch(msg -> msg.contains(bobToken));
  }

  @Test
  void shouldEnforceAdminInactiveSearchPmFailClosedAndSecurityFailClosed() throws Exception {
    Instant now = Instant.now();
    saveUser("kc-dir-admin", "admin.dir@aspen.dev", "Admin", "User", AccountStatus.ACTIVE, now);
    UserIdentity suspended =
        saveUser(
            "kc-dir-susp", "susp.dir@aspen.dev", "Suspended", "User", AccountStatus.SUSPENDED, now);

    String adminToken = signToken("kc-dir-admin");
    String suspendedToken = signToken("kc-dir-susp");

    mockMvc
        .perform(get("/api/v1/directory/users"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + suspendedToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("DIRECTORY_ADMIN_SEARCH")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"DENY\"}")));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("q", "Suspended")
                .param("includeInactive", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(
                matchingJsonPath("$.action", WireMock.equalTo("DIRECTORY_ADMIN_SEARCH")))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"decision\":\"ALLOW\"}")));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("q", "Suspended")
                .param("includeInactive", "true")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].userId").value(suspended.getId().toString()))
        .andExpect(jsonPath("$.content[0].status").value("SUSPENDED"));

    // PM Service 503 -> fail-closed 503
    pmServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/memberships/verify"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .param("organizationId", UUID.randomUUID().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    // Security Service 503 -> fail-closed 503
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            get("/api/v1/directory/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
  }

  private UserIdentity saveUser(
      String kcSub,
      String email,
      String firstName,
      String lastName,
      AccountStatus status,
      Instant now) {
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(kcSub)
            .email(email)
            .username(email.substring(0, email.indexOf('@')).toLowerCase())
            .emailVerified(true)
            .firstName(firstName)
            .lastName(lastName)
            .phoneNumber("+33611223344")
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

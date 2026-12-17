package fr.ece.identity_service.storage.controllers.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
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
import fr.ece.identity_service.storage.entities.ProfileFile;
import fr.ece.identity_service.storage.repository.ProfileFileRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ProfileFileRestControllerIntegrationTest extends AbstractPostgresIntegrationTest {

  private static final String ISSUER = "http://localhost:8081/realms/aspen";
  private static final String AUDIENCE = "aspen-identity-service";
  private static final String PRESIGNED_UPLOAD_URL =
      "https://object-storage.aspen.internal/upload/secret-presigned-token-xyz";
  private static final String PRESIGNED_DOWNLOAD_URL =
      "https://object-storage.aspen.internal/download/secret-read-token-xyz";

  private static WireMockServer keycloakServer;
  private static WireMockServer securityServer;
  private static WireMockServer objectStorageServer;
  private static RSAKey rsaKey;

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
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
    rsaKey = new RSAKeyGenerator(2048).keyID("i10-storage-kid").generate();
    keycloakServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    keycloakServer.start();
    securityServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    securityServer.start();
    objectStorageServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    objectStorageServer.start();
  }

  @AfterAll
  static void stopServers() {
    if (keycloakServer != null) {
      keycloakServer.stop();
    }
    if (securityServer != null) {
      securityServer.stop();
    }
    if (objectStorageServer != null) {
      objectStorageServer.stop();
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
    registry.add("aspen.integrations.object-storage.base-url", () -> objectStorageServer.baseUrl());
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
    objectStorageServer.resetAll();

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
  void shouldCompletePresignedUploadAttachProofToCertificationDownloadAndDelete() throws Exception {
    Instant now = Instant.now();
    UserIdentity alice = saveUser("kc-alice-sto", "alice.sto@aspen.dev", AccountStatus.ACTIVE, now);
    saveUser("kc-bob-sto", "bob.sto@aspen.dev", AccountStatus.ACTIVE, now);
    saveUser("kc-admin-sto", "admin.sto@aspen.dev", AccountStatus.ACTIVE, now);

    String aliceToken = signToken("kc-alice-sto");
    String bobToken = signToken("kc-bob-sto");
    String adminToken = signToken("kc-admin-sto");

    objectStorageServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/objects/presigned-upload"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "uploadUrl": "%s",
                          "expiresAt": "2026-12-06T08:00:00Z",
                          "requiredHeaders": {"Content-Type": "application/pdf"}
                        }
                        """
                            .formatted(PRESIGNED_UPLOAD_URL))));

    String uploadPayload =
        """
        {
          "category": "CERTIFICATION_PROOF",
          "fileName": "../../aws_saa.pdf",
          "contentType": "application/pdf",
          "sizeBytes": 2048,
          "visibility": "ORGANIZATION"
        }
        """;

    MvcResult initRes =
        mockMvc
            .perform(
                post("/api/v1/profile-files/uploads")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                    .header("Idempotency-Key", "upload-alice-001")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(uploadPayload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.file.status").value("INITIATED"))
            .andExpect(jsonPath("$.file.originalFileName").value("aws_saa.pdf"))
            .andExpect(jsonPath("$.file.objectKey").doesNotExist())
            .andExpect(jsonPath("$.uploadUrl").value(PRESIGNED_UPLOAD_URL))
            .andReturn();

    UUID fileId =
        UUID.fromString(
            objectMapper
                .readTree(initRes.getResponse().getContentAsString())
                .get("file")
                .get("id")
                .asText());

    // Idempotent replay with same Idempotency-Key returns same fileId
    mockMvc
        .perform(
            post("/api/v1/profile-files/uploads")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .header("Idempotency-Key", "upload-alice-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content(uploadPayload))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.file.id").value(fileId.toString()));

    objectStorageServer.stubFor(
        WireMock.get(urlPathEqualTo("/api/v1/objects/metadata"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "exists": true,
                          "detectedContentType": "application/pdf",
                          "sizeBytes": 2048,
                          "checksum": "sha256:abcdef"
                        }
                        """)));

    mockMvc
        .perform(
            post("/api/v1/profile-files/" + fileId + "/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedChecksum\":\"sha256:abcdef\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AVAILABLE"))
        .andExpect(jsonPath("$.objectKey").doesNotExist());

    // Declare certification and attach proof file (Storage -> Professional unidirectional)
    MvcResult certRes =
        mockMvc
            .perform(
                post("/api/v1/professional/me/certifications")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "name": "AWS SAA",
                          "issuingOrganization": "AWS",
                          "obtainedAt": "2026-01-15"
                        }
                        """))
            .andExpect(status().isCreated())
            .andReturn();
    String certId =
        objectMapper.readTree(certRes.getResponse().getContentAsString()).get("id").asText();

    mockMvc
        .perform(
            post("/api/v1/profile-files/" + fileId + "/certifications/" + certId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.proofFileId").value(fileId.toString()))
        .andExpect(jsonPath("$.verificationStatus").value("PENDING_VERIFICATION"));

    objectStorageServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/objects/presigned-download"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "downloadUrl": "%s",
                          "expiresAt": "2026-12-06T08:05:00Z"
                        }
                        """
                            .formatted(PRESIGNED_DOWNLOAD_URL))));

    mockMvc
        .perform(
            get("/api/v1/profile-files/" + fileId + "/download")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.downloadUrl").value(PRESIGNED_DOWNLOAD_URL));

    // Bob cannot access Alice's file
    mockMvc
        .perform(
            get("/api/v1/profile-files/" + fileId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

    // Admin with STORAGE_READ_USER can list Alice's files
    mockMvc
        .perform(
            get("/api/v1/profile-files/users/" + alice.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1));

    // Delete confirmed by Object Storage
    objectStorageServer.stubFor(
        WireMock.delete(urlPathEqualTo("/api/v1/objects")).willReturn(aResponse().withStatus(204)));

    mockMvc
        .perform(
            delete("/api/v1/profile-files/" + fileId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isNoContent());

    ProfileFile deleted = profileFileRepository.findById(fileId).orElseThrow();
    assertThat(deleted.getStatus()).isEqualTo(ProfileFileStatus.DELETED);
    assertThat(deleted.getDeletedAt()).isNotNull();

    // Non-leak check on logs (no objectKey, no presigned URLs, no JWT)
    String internalObjectKey = deleted.getObjectKey();
    List<String> loggedMessages =
        logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    assertThat(loggedMessages)
        .noneMatch(
            msg ->
                msg.contains(internalObjectKey)
                    || msg.contains(PRESIGNED_UPLOAD_URL)
                    || msg.contains(PRESIGNED_DOWNLOAD_URL)
                    || msg.contains(aliceToken));

    assertThat(auditEntryRepository.findAll())
        .extracting(AuditEntry::getAction)
        .contains(
            "FILE_UPLOAD_INITIATED",
            "FILE_UPLOAD_COMPLETED",
            "FILE_DOWNLOAD_REQUESTED",
            "FILE_DELETED");
  }

  @Test
  void shouldFailClosedWhenObjectStorageOrSecurityUnavailableAndPreserveLocalMetadata()
      throws Exception {
    Instant now = Instant.now();
    UserIdentity alice =
        saveUser("kc-alice-sto-err", "alice.err@aspen.dev", AccountStatus.ACTIVE, now);
    saveUser("kc-susp-sto", "susp.sto@aspen.dev", AccountStatus.SUSPENDED, now);

    String aliceToken = signToken("kc-alice-sto-err");
    String suspendedToken = signToken("kc-susp-sto");

    mockMvc
        .perform(get("/api/v1/profile-files/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

    mockMvc
        .perform(
            get("/api/v1/profile-files/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + suspendedToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));

    ProfileFile available =
        profileFileRepository.saveAndFlush(
            ProfileFile.builder()
                .userIdentityId(alice.getId())
                .category(ProfileFileCategory.AVATAR)
                .originalFileName("avatar.png")
                .objectKey("users/" + alice.getId() + "/avatar/avatar.png")
                .contentType("image/png")
                .sizeBytes(1024L)
                .status(ProfileFileStatus.AVAILABLE)
                .visibility(fr.ece.identity_service.enums.VisibilityLevel.PRIVATE)
                .createdAt(now)
                .updatedAt(now)
                .build());

    // Object Storage down during delete -> 503 and file remains AVAILABLE locally
    objectStorageServer.stubFor(
        WireMock.delete(urlPathEqualTo("/api/v1/objects")).willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            delete("/api/v1/profile-files/" + available.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    ProfileFile untouched = profileFileRepository.findById(available.getId()).orElseThrow();
    assertThat(untouched.getStatus()).isEqualTo(ProfileFileStatus.AVAILABLE);
    assertThat(untouched.getDeletedAt()).isNull();

    // Security Service 503 -> fail closed
    securityServer.stubFor(
        WireMock.post(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", WireMock.equalTo("STORAGE_READ_OWN")))
            .willReturn(aResponse().withStatus(503)));

    mockMvc
        .perform(
            get("/api/v1/profile-files/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));

    securityServer.verify(
        postRequestedFor(urlEqualTo("/api/v1/authorization/decisions"))
            .withRequestBody(matchingJsonPath("$.action", WireMock.equalTo("STORAGE_READ_OWN"))));
  }

  private UserIdentity saveUser(String kcSub, String email, AccountStatus status, Instant now) {
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(kcSub)
            .email(email)
            .username(email.substring(0, email.indexOf('@')).toLowerCase())
            .emailVerified(true)
            .firstName("Sto")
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

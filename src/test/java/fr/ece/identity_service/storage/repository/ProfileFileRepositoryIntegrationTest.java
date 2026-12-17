package fr.ece.identity_service.storage.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.enums.VisibilityLevel;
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
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
class ProfileFileRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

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
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private Flyway flyway;

  @BeforeEach
  @AfterEach
  void cleanDatabase() {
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
  }

  @Test
  void flywayV9ShouldApplyStorageTableAndOperationConstraints() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3", "4", "5", "6", "7", "8", "9");

    Instant now = Instant.parse("2026-12-06T06:30:00Z");
    UserIdentity user =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-sto-repo")
                .email("sto.repo@aspen.dev")
                .username("sto.repo")
                .emailVerified(true)
                .firstName("Sto")
                .lastName("Repo")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    ProfileFile saved =
        profileFileRepository.saveAndFlush(
            ProfileFile.builder()
                .userIdentityId(user.getId())
                .category(ProfileFileCategory.CERTIFICATION_PROOF)
                .originalFileName("attestation.pdf")
                .objectKey("users/" + user.getId() + "/certification_proof/attestation.pdf")
                .contentType("application/pdf")
                .sizeBytes(4096L)
                .checksum("sha256:12345")
                .status(ProfileFileStatus.AVAILABLE)
                .visibility(VisibilityLevel.PRIVATE)
                .createdAt(now)
                .updatedAt(now)
                .build());

    assertThat(saved.getId()).isNotNull();
    assertThat(
            profileFileRepository.findAllByUserIdentityIdInAndDeletedAtIsNull(
                List.of(user.getId())))
        .hasSize(1);

    accountOperationRepository.saveAndFlush(
        AccountOperation.builder()
            .userId(user.getId())
            .operationType(OperationType.FILE_UPLOAD_INIT)
            .targetSystem(TargetSystem.OBJECT_STORAGE)
            .status(OperationStatus.COMPLETED)
            .attemptCount(1)
            .idempotencyKey("sto-op-1")
            .createdAt(now)
            .updatedAt(now)
            .completedAt(now)
            .build());

    assertThatThrownBy(
            () ->
                profileFileRepository.saveAndFlush(
                    ProfileFile.builder()
                        .userIdentityId(user.getId())
                        .category(ProfileFileCategory.AVATAR)
                        .originalFileName("bad.png")
                        .objectKey("users/" + user.getId() + "/avatar/bad.png")
                        .contentType("image/png")
                        .sizeBytes(0L)
                        .status(ProfileFileStatus.INITIATED)
                        .visibility(VisibilityLevel.PRIVATE)
                        .createdAt(now)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}

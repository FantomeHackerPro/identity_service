package fr.ece.identity_service.professional.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.SkillLevel;
import fr.ece.identity_service.enums.VerificationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.preferences.repository.UserFieldVisibilityRepository;
import fr.ece.identity_service.preferences.repository.UserPreferencesRepository;
import fr.ece.identity_service.professional.entities.Certification;
import fr.ece.identity_service.professional.entities.Skill;
import fr.ece.identity_service.professional.entities.UserSkill;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
class ProfessionalRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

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
  void flywayV8ShouldSeedCatalogsEnforceConstraintsAndSupportBatchQueries() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3", "4", "5", "6", "7", "8");

    assertThat(skillRepository.findAllByOrderByCategoryAscNameAsc())
        .extracting(Skill::getCode)
        .contains("JAVA", "SPRING_BOOT", "POSTGRESQL", "KEYCLOAK");
    assertThat(languageRepository.findAllByOrderByNameAsc())
        .extracting(lang -> lang.getIsoCode())
        .contains("fr", "en", "es");

    Instant now = Instant.parse("2026-12-06T05:30:00Z");
    UserIdentity user =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-pro-repo")
                .email("pro.repo@aspen.dev")
                .username("pro.repo")
                .emailVerified(true)
                .firstName("Pro")
                .lastName("Repo")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    Skill javaSkill = skillRepository.findByCodeIgnoreCase("JAVA").orElseThrow();
    userSkillRepository.saveAndFlush(
        UserSkill.builder()
            .userIdentityId(user.getId())
            .skill(javaSkill)
            .level(SkillLevel.EXPERT)
            .yearsOfExperience(7)
            .visibility(VisibilityLevel.ORGANIZATION)
            .archived(false)
            .createdAt(now)
            .updatedAt(now)
            .build());

    assertThat(userSkillRepository.findAllActiveByUserIdentityIdIn(List.of(user.getId())))
        .hasSize(1);

    assertThatThrownBy(
            () ->
                userSkillRepository.saveAndFlush(
                    UserSkill.builder()
                        .userIdentityId(user.getId())
                        .skill(javaSkill)
                        .level(SkillLevel.BEGINNER)
                        .visibility(VisibilityLevel.PRIVATE)
                        .archived(false)
                        .createdAt(now)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                certificationRepository.saveAndFlush(
                    Certification.builder()
                        .userIdentityId(user.getId())
                        .name("Invalid")
                        .issuingOrganization("Org")
                        .obtainedAt(LocalDate.of(2026, 5, 1))
                        .expiresAt(LocalDate.of(2025, 1, 1))
                        .verificationStatus(VerificationStatus.DECLARED)
                        .visibility(VisibilityLevel.PRIVATE)
                        .archived(false)
                        .createdAt(now)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}

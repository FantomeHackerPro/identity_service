package fr.ece.identity_service.preferences.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.preferences.entities.UserFieldVisibility;
import fr.ece.identity_service.preferences.entities.UserPreferences;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
class PreferencesRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private UserPreferencesRepository userPreferencesRepository;
  @Autowired private UserFieldVisibilityRepository userFieldVisibilityRepository;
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
  void flywayV7ShouldApplyPreferencesTablesAndEnforceConstraintsAndJsonb() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3", "4", "5", "6", "7");

    Instant now = Instant.parse("2026-12-06T05:00:00Z");
    UserIdentity user1 = saveIdentity("kc-pref-repo-1", "pref1@aspen.dev", now);
    UserIdentity user2 = saveIdentity("kc-pref-repo-2", "pref2@aspen.dev", now);

    UserPreferences savedPrefs =
        userPreferencesRepository.saveAndFlush(
            UserPreferences.builder()
                .userIdentityId(user1.getId())
                .preferredLocale("en")
                .notificationSettings(
                    Map.of(
                        "SECURITY_ALERTS", Map.of("EMAIL", true, "IN_APP", true),
                        "ACCOUNT_ACTIVITY", Map.of("EMAIL", true, "IN_APP", false)))
                .createdAt(now)
                .updatedAt(now)
                .build());

    assertThat(savedPrefs.getId()).isNotNull();
    assertThat(userPreferencesRepository.findByUserIdentityId(user1.getId()))
        .get()
        .satisfies(
            found -> {
              assertThat(found.getPreferredLocale()).isEqualTo("en");
              assertThat(found.getNotificationSettings().get("ACCOUNT_ACTIVITY"))
                  .containsEntry("EMAIL", true)
                  .containsEntry("IN_APP", false);
            });

    assertThatThrownBy(
            () ->
                userPreferencesRepository.saveAndFlush(
                    UserPreferences.builder()
                        .userIdentityId(user1.getId())
                        .preferredLocale("fr")
                        .notificationSettings(Map.of())
                        .createdAt(now)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);

    userFieldVisibilityRepository.saveAllAndFlush(
        List.of(
            UserFieldVisibility.builder()
                .userIdentityId(user1.getId())
                .fieldKey(VisibilityFieldKey.SKILLS)
                .visibility(VisibilityLevel.ORGANIZATION)
                .updatedAt(now)
                .build(),
            UserFieldVisibility.builder()
                .userIdentityId(user2.getId())
                .fieldKey(VisibilityFieldKey.LANGUAGES)
                .visibility(VisibilityLevel.PROJECT)
                .updatedAt(now)
                .build()));

    assertThat(
            userFieldVisibilityRepository.findAllByUserIdentityIdIn(
                List.of(user1.getId(), user2.getId())))
        .hasSize(2);

    assertThatThrownBy(
            () ->
                userFieldVisibilityRepository.saveAndFlush(
                    UserFieldVisibility.builder()
                        .userIdentityId(user1.getId())
                        .fieldKey(VisibilityFieldKey.SKILLS)
                        .visibility(VisibilityLevel.PRIVATE)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private UserIdentity saveIdentity(String kcSub, String email, Instant now) {
    return userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId(kcSub)
            .email(email)
            .username(email.substring(0, email.indexOf('@')).toLowerCase())
            .emailVerified(true)
            .firstName("Pref")
            .lastName("Repo")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());
  }
}

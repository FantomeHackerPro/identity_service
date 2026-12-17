package fr.ece.identity_service.identity.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.ContactType;
import fr.ece.identity_service.identity.entities.UserContact;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class UserContactRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private UserContactRepository userContactRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private Flyway flyway;

  @BeforeEach
  void cleanTables() {
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
  }

  @Test
  void flywayV4ShouldCreateUserContactAndPendingEmailConstraints() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3", "4");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    """
                    INSERT INTO user_identity
                      (id, email, username, pending_email, email_verified, first_name, last_name, status, account_type, created_at, updated_at)
                    VALUES (?, 'ok@example.com', 'validuser', 'NotNormalized@Example.com', true, 'A', 'B', 'ACTIVE', 'STANDARD', NOW(), NOW())
                    """,
                    UUID.randomUUID()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceUniqueUserContactAndForeignKey() {
    Instant now = Instant.parse("2026-12-05T14:00:00Z");
    UserIdentity owner =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .email("contact-owner@example.com")
                .username("contact-owner")
                .emailVerified(true)
                .firstName("Owner")
                .lastName("Test")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    UserContact saved =
        userContactRepository.saveAndFlush(
            UserContact.builder()
                .userId(owner.getId())
                .contactType(ContactType.ALTERNATE_EMAIL)
                .contactValue("backup@example.com")
                .primary(false)
                .createdAt(now)
                .updatedAt(now)
                .build());

    assertThat(saved.getId()).isNotNull();

    UserContact duplicate =
        UserContact.builder()
            .userId(owner.getId())
            .contactType(ContactType.ALTERNATE_EMAIL)
            .contactValue("backup@example.com")
            .primary(false)
            .createdAt(now)
            .updatedAt(now)
            .build();

    assertThatThrownBy(() -> userContactRepository.saveAndFlush(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    """
                    INSERT INTO user_contact
                      (id, user_id, contact_type, contact_value, is_primary, created_at, updated_at)
                    VALUES (?, ?, 'BOGUS_TYPE', 'val', false, NOW(), NOW())
                    """,
                    UUID.randomUUID(),
                    owner.getId()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}

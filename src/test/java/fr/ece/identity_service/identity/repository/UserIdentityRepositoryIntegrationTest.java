package fr.ece.identity_service.identity.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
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
class UserIdentityRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private Flyway flyway;

  @BeforeEach
  void cleanTable() {
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
  }

  @Test
  void flywayV2MigrationShouldCreateUserIdentityTable() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2");
  }

  @Test
  void shouldPersistMultipleNullKeycloakUserIdsAndEnforceEmailUniqueness() {
    Instant now = Instant.parse("2026-12-05T12:00:00Z");

    UserIdentity first =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .email("first@example.com")
                .username("first")
                .emailVerified(false)
                .firstName("First")
                .lastName("User")
                .status(AccountStatus.PENDING_VERIFICATION)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    UserIdentity second =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .email("second@example.com")
                .username("second")
                .emailVerified(false)
                .firstName("Second")
                .lastName("User")
                .status(AccountStatus.PENDING_VERIFICATION)
                .accountType(AccountType.ADMIN)
                .createdAt(now)
                .updatedAt(now)
                .build());

    assertThat(first.getId()).isNotNull();
    assertThat(second.getId()).isNotNull().isNotEqualTo(first.getId());
    assertThat(userIdentityRepository.existsByEmail("first@example.com")).isTrue();
    assertThat(userIdentityRepository.findByEmail("second@example.com")).isPresent();

    UserIdentity duplicateEmail =
        UserIdentity.builder()
            .email("first@example.com")
            .username("first-dup")
            .emailVerified(false)
            .firstName("Dup")
            .lastName("User")
            .status(AccountStatus.PENDING_VERIFICATION)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build();

    assertThatThrownBy(() -> userIdentityRepository.saveAndFlush(duplicateEmail))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceUniqueKeycloakUserIdWhenSet() {
    Instant now = Instant.parse("2026-12-05T12:00:00Z");

    userIdentityRepository.saveAndFlush(
        UserIdentity.builder()
            .keycloakUserId("kc-unique-1")
            .email("u1@example.com")
            .username("user-u1")
            .emailVerified(true)
            .firstName("U1")
            .lastName("Test")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build());

    UserIdentity duplicateKc =
        UserIdentity.builder()
            .keycloakUserId("kc-unique-1")
            .email("u2@example.com")
            .username("user-u2")
            .emailVerified(true)
            .firstName("U2")
            .lastName("Test")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(now)
            .updatedAt(now)
            .build();

    assertThatThrownBy(() -> userIdentityRepository.saveAndFlush(duplicateKc))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceCheckConstraintsOnEmailNormalizationStatusAndAccountType() {
    String sql =
        """
        INSERT INTO user_identity
          (id, email, username, email_verified, first_name, last_name, status, account_type, created_at, updated_at)
        VALUES (?, ?, 'validuser', false, 'Test', 'User', ?, ?, NOW(), NOW())
        """;

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    sql,
                    UUID.randomUUID(),
                    "UpperCase@Example.com",
                    "PENDING_VERIFICATION",
                    "STANDARD"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    sql, UUID.randomUUID(), "valid@example.com", "EXPIRED", "STANDARD"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    sql,
                    UUID.randomUUID(),
                    "valid2@example.com",
                    "PENDING_VERIFICATION",
                    "SUPER_ROOT"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}

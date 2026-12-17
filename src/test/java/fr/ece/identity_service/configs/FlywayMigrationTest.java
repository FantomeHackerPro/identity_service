package fr.ece.identity_service.configs;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class FlywayMigrationTest extends AbstractPostgresIntegrationTest {

  private static final List<String> EXPECTED_TABLES =
      List.of(
          "user_identity",
          "user_contact",
          "account_lifecycle_history",
          "account_operation",
          "audit_entry",
          "user_session",
          "session_event",
          "user_preferences",
          "user_field_visibility",
          "user_professional_profile",
          "skill",
          "user_skill",
          "user_professional_experience",
          "certification",
          "user_education",
          "language",
          "user_language",
          "user_availability_history",
          "user_professional_link",
          "profile_file",
          "inbox_event",
          "session_poll_checkpoint",
          "reconciliation_run",
          "reconciliation_divergence");

  private static final List<String> EXPECTED_COLUMNS =
      List.of(
          "user_identity.username",
          "user_identity.version",
          "user_identity.keycloak_sync_status",
          "user_identity.keycloak_profile_synced_at",
          "user_identity.pending_email_expires_at",
          "user_identity.display_name",
          "user_contact.version",
          "inbox_event.payload",
          "inbox_event.next_attempt_at",
          "user_session.last_event_at",
          "reconciliation_run.run_type",
          "reconciliation_divergence.status");

  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void flywayBaselineMigrationIsAppliedCleanly() {
    assertThat(flyway.info().applied()).hasSizeGreaterThanOrEqualTo(1);
    assertThat(flyway.info().applied()[0].getVersion().getVersion()).isEqualTo("1");

    List<String> extensions =
        jdbcTemplate.queryForList(
            "SELECT extname FROM pg_extension WHERE extname = 'pgcrypto'", String.class);
    assertThat(extensions).containsExactly("pgcrypto");
  }

  @Test
  void allMigrationsAppliedInOrderWithoutFailure() {
    MigrationInfo[] applied = flyway.info().applied();

    assertThat(applied).hasSize(23);
    assertThat(applied)
        .extracting(info -> info.getVersion().getVersion())
        .containsExactly(
            "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16",
            "17", "18", "19", "20", "21", "22", "23");
    assertThat(applied)
        .allSatisfy(info -> assertThat(info.getState()).isEqualTo(MigrationState.SUCCESS));
  }

  @Test
  void allBusinessTablesExist() {
    List<String> tables =
        jdbcTemplate.queryForList(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
            String.class);

    assertThat(tables).containsAll(EXPECTED_TABLES);
  }

  @Test
  void keyColumnsAndConstraintsFromEvolutionMigrationsExist() {
    for (String qualified : EXPECTED_COLUMNS) {
      String[] parts = qualified.split("\\.");
      Integer count =
          jdbcTemplate.queryForObject(
              "SELECT COUNT(*) FROM information_schema.columns "
                  + "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?",
              Integer.class,
              parts[0],
              parts[1]);
      assertThat(count).as("column %s should exist", qualified).isEqualTo(1);
    }

    List<String> constraints =
        jdbcTemplate.queryForList(
            "SELECT constraint_name FROM information_schema.table_constraints "
                + "WHERE table_schema = 'public' AND constraint_name IN ("
                + "'chk_user_identity_keycloak_sync_status',"
                + "'chk_user_identity_names_normalized',"
                + "'chk_user_identity_phone_normalized',"
                + "'chk_user_contact_value_normalized',"
                + "'chk_user_identity_username_format',"
                + "'uq_user_identity_username',"
                + "'uq_inbox_event_dedup_key',"
                + "'chk_user_session_status')",
            String.class);

    assertThat(constraints)
        .containsExactlyInAnyOrder(
            "chk_user_identity_keycloak_sync_status",
            "chk_user_identity_names_normalized",
            "chk_user_identity_phone_normalized",
            "chk_user_contact_value_normalized",
            "chk_user_identity_username_format",
            "uq_user_identity_username",
            "uq_inbox_event_dedup_key",
            "chk_user_session_status");
  }
}

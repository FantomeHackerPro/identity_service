package fr.ece.security_service.configs;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.security_service.support.AbstractPostgresIntegrationTest;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class FlywayMigrationTest extends AbstractPostgresIntegrationTest {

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
}

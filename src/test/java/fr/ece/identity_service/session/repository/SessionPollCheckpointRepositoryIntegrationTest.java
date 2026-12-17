package fr.ece.identity_service.session.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.session.entities.SessionPollCheckpoint;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

/** Tests d'intégration PostgreSQL (Testcontainers) de {@code session_poll_checkpoint} (V13). */
@SpringBootTest
class SessionPollCheckpointRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private SessionPollCheckpointRepository checkpointRepository;
  @Autowired private Flyway flyway;

  private final Instant now = Instant.parse("2026-12-16T02:00:00Z");

  @BeforeEach
  void cleanCheckpoints() {
    checkpointRepository.deleteAll();
  }

  @Test
  void flywayV13ShouldApplyCheckpointTableWithConstraints() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("13");

    SessionPollCheckpoint saved =
        checkpointRepository.saveAndFlush(
            SessionPollCheckpoint.builder()
                .checkpointKey("KEYCLOAK_EVENTS")
                .windowFrom(LocalDate.of(2026, 12, 15))
                .windowTo(LocalDate.of(2026, 12, 16))
                .maxEventTime(now)
                .eventsSeen(42)
                .scanComplete(true)
                .createdAt(now)
                .updatedAt(now)
                .build());

    assertThat(checkpointRepository.findByCheckpointKey("KEYCLOAK_EVENTS"))
        .hasValueSatisfying(
            found -> {
              assertThat(found.getCheckpointKey()).isEqualTo(saved.getCheckpointKey());
              assertThat(found.isScanComplete()).isTrue();
              assertThat(found.getEventsSeen()).isEqualTo(42);
            });
  }

  @Test
  void shouldRejectInvertedWindowAndNegativeEventsSeen() {
    assertThatThrownBy(
            () ->
                checkpointRepository.saveAndFlush(
                    SessionPollCheckpoint.builder()
                        .checkpointKey("BAD_WINDOW")
                        .windowFrom(LocalDate.of(2026, 12, 16))
                        .windowTo(LocalDate.of(2026, 12, 15))
                        .eventsSeen(0)
                        .scanComplete(false)
                        .createdAt(now)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                checkpointRepository.saveAndFlush(
                    SessionPollCheckpoint.builder()
                        .checkpointKey("NEG_SEEN")
                        .windowFrom(LocalDate.of(2026, 12, 15))
                        .windowTo(LocalDate.of(2026, 12, 16))
                        .eventsSeen(-1)
                        .scanComplete(false)
                        .createdAt(now)
                        .updatedAt(now)
                        .build()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}

package fr.ece.identity_service.session.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.session.entities.InboxEvent;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

/** Tests d'intégration PostgreSQL (Testcontainers) de la table {@code inbox_event} (V12). */
@SpringBootTest
class InboxEventRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private InboxEventRepository inboxEventRepository;
  @Autowired private Flyway flyway;

  private final Instant now = Instant.parse("2026-12-16T02:00:00Z");

  @BeforeEach
  void cleanInboxEvents() {
    inboxEventRepository.deleteAll();
  }

  @AfterEach
  void cleanInboxEventsAfter() {
    inboxEventRepository.deleteAll();
  }

  @Test
  void flywayV12ShouldApplyInboxEventTableWithDedupAndStatusConstraints() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("12");

    InboxEvent saved = inboxEventRepository.saveAndFlush(inboxEvent(now, "evt-1"));

    assertThat(inboxEventRepository.findByDedupKey("evt-1"))
        .hasValueSatisfying(found -> assertThat(found.getId()).isEqualTo(saved.getId()));
    assertThat(saved.getStatus()).isEqualTo(InboxEventStatus.RECEIVED);
    assertThat(saved.getAttemptCount()).isZero();

    assertThatThrownBy(() -> inboxEventRepository.saveAndFlush(inboxEvent(now, "evt-1")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldRejectInvalidStatusAndTrackProcessingLifecycle() {
    InboxEvent inbox = inboxEvent(now, "evt-2");
    inbox.setStatus(InboxEventStatus.FAILED);
    inbox.setAttemptCount(3);
    inbox.setLastErrorCode("UNKNOWN_IDENTITY");
    inbox.setLastErrorMessage("No identity for Keycloak subject");
    InboxEvent saved = inboxEventRepository.saveAndFlush(inbox);

    assertThat(inboxEventRepository.findByDedupKey("evt-2")).isPresent();

    InboxEvent invalid = inboxEvent(now, "evt-3");
    invalid.setAttemptCount(-1);
    assertThatThrownBy(() -> inboxEventRepository.saveAndFlush(invalid))
        .isInstanceOf(DataIntegrityViolationException.class);

    saved.setStatus(InboxEventStatus.PROCESSED);
    saved.setProcessedAt(now.plusSeconds(5));
    saved.setUpdatedAt(now.plusSeconds(5));
    InboxEvent processed = inboxEventRepository.saveAndFlush(saved);
    assertThat(processed.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(processed.getProcessedAt()).isEqualTo(now.plusSeconds(5));
  }

  @Test
  void shouldKeepSingleInboxRowUnderConcurrentSameDedupKeyInserts() throws Exception {
    // ASP-ID-INC-10-008 / WP-ID-033 : deux réceptions concurrentes de la même dedup_key —
    // la contrainte UNIQUE garantit une seule ligne inbox_event.
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch gate = new CountDownLatch(1);
    try {
      Future<?> first =
          pool.submit(
              () -> {
                try {
                  gate.await();
                  inboxEventRepository.saveAndFlush(inboxEvent(now, "evt-race"));
                  return null;
                } catch (Exception ex) {
                  return ex;
                }
              });
      Future<?> second =
          pool.submit(
              () -> {
                try {
                  gate.await();
                  inboxEventRepository.saveAndFlush(inboxEvent(now, "evt-race"));
                  return null;
                } catch (Exception ex) {
                  return ex;
                }
              });
      gate.countDown();

      List<Throwable> outcomes =
          java.util.Arrays.asList(
              (Throwable) first.get(30, TimeUnit.SECONDS),
              (Throwable) second.get(30, TimeUnit.SECONDS));
      long successes = outcomes.stream().filter(t -> t == null).count();
      long conflicts =
          outcomes.stream().filter(t -> t instanceof DataIntegrityViolationException).count();

      assertThat(successes).isEqualTo(1);
      assertThat(conflicts).isEqualTo(1);
      assertThat(inboxEventRepository.findAll())
          .extracting(InboxEvent::getDedupKey)
          .containsExactly("evt-race");
    } finally {
      pool.shutdownNow();
    }
  }

  private InboxEvent inboxEvent(Instant timestamp, String dedupKey) {
    return InboxEvent.builder()
        .dedupKey(dedupKey)
        .source(SessionEventSource.KEYCLOAK)
        .eventType("LOGIN")
        .status(InboxEventStatus.RECEIVED)
        .attemptCount(0)
        .receivedAt(timestamp)
        .createdAt(timestamp)
        .updatedAt(timestamp)
        .build();
  }
}

package fr.ece.identity_service.session.repository;

import fr.ece.identity_service.session.entities.InboxEvent;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository Spring Data JPA de la boîte de réception des événements ({@code inbox_event}). */
public interface InboxEventRepository
    extends JpaRepository<InboxEvent, UUID>, JpaSpecificationExecutor<InboxEvent> {

  Optional<InboxEvent> findByDedupKey(String dedupKey);

  /**
   * Lecture verrouillée d'un événement Inbox pour rejeu administrateur ({@code ASP-ID-INC-10-016},
   * {@code WP-ID-031}) — {@code FOR UPDATE SKIP LOCKED} : un rejeu concurrent ou un worker est
   * ignoré plutôt que bloqué.
   */
  @Query(
      value = "SELECT * FROM inbox_event WHERE id = :id FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  Optional<InboxEvent> findByIdForUpdateSkipLocked(@Param("id") UUID id);

  /**
   * Identifiants des événements Inbox éligibles au worker de reprise ({@code
   * ASP-ID-INC-10-009/010}, {@code V18}) : {@code RECEIVED} (jamais acquittés) ou {@code FAILED}
   * sous le plafond de tentatives et dont le backoff {@code next_attempt_at} est échu — {@code FOR
   * UPDATE SKIP LOCKED}, tri {@code received_at}, lot borné. Les lignes sans {@code payload}
   * (antérieures à V15) ne sont pas rejouables et sont exclues.
   */
  @Query(
      value =
          "SELECT id FROM inbox_event WHERE payload IS NOT NULL"
              + " AND (status = 'RECEIVED'"
              + "      OR (status = 'FAILED' AND attempt_count < :maxAttempts))"
              + " AND (next_attempt_at IS NULL OR next_attempt_at <= :now)"
              + " ORDER BY received_at LIMIT :batch FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  List<UUID> findDueIdsForUpdateSkipLocked(
      @Param("now") Instant now, @Param("batch") int batch, @Param("maxAttempts") int maxAttempts);

  /**
   * Backlog Inbox ({@code ASP-ID-INC-09-016}, {@code WP-ID-070}) : événements {@code RECEIVED} ou
   * {@code FAILED} sous le plafond de tentatives et échus à {@code now} — file réelle en attente du
   * worker.
   */
  @Query(
      value =
          "SELECT COUNT(*) FROM inbox_event WHERE payload IS NOT NULL"
              + " AND (status = 'RECEIVED'"
              + "      OR (status = 'FAILED' AND attempt_count < :maxAttempts))"
              + " AND (next_attempt_at IS NULL OR next_attempt_at <= :now)",
      nativeQuery = true)
  long countDueEvents(@Param("now") Instant now, @Param("maxAttempts") int maxAttempts);

  /**
   * Purge bornée des événements Inbox {@code PROCESSED} plus vieux que {@code cutoff} ({@code
   * ASP-ID-INC-09-015}, {@code WP-ID-069}) : les {@code RECEIVED}/{@code FAILED} sont conservés
   * (file de reprise et administration des échecs).
   */
  @Modifying
  @Query(
      value =
          "DELETE FROM inbox_event WHERE id IN ("
              + " SELECT id FROM inbox_event"
              + " WHERE status = 'PROCESSED' AND processed_at < :cutoff"
              + " ORDER BY processed_at ASC LIMIT :batch)",
      nativeQuery = true)
  int deleteProcessedOlderThan(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}

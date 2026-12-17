package fr.ece.identity_service.audit.repository;

import fr.ece.identity_service.audit.entities.AuditEntry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository Spring Data JPA propre au module {@code audit}. */
public interface AuditEntryRepository extends JpaRepository<AuditEntry, UUID> {

  List<AuditEntry> findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
      String targetType, String targetId);

  /** Verrou consultatif de purge ({@code WP-ID-069}) — une seule instance purge à la fois. */
  @Query(value = "SELECT pg_try_advisory_xact_lock(:lockKey)", nativeQuery = true)
  Boolean tryAdvisoryXactLock(@Param("lockKey") long lockKey);

  /**
   * Purge bornée des entrées d'audit plus vieilles que {@code cutoff} ({@code ASP-ID-INC-09-015},
   * {@code WP-ID-069}) selon {@code aspen.audit.retention}.
   */
  @Modifying
  @Query(
      value =
          "DELETE FROM audit_entry WHERE id IN ("
              + " SELECT id FROM audit_entry"
              + " WHERE created_at < :cutoff"
              + " ORDER BY created_at ASC LIMIT :batch)",
      nativeQuery = true)
  int deleteEntriesOlderThan(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}

package fr.ece.identity_service.account.repository;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.enums.OperationType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository Spring Data JPA des opérations interservices ({@code account_operation}). */
public interface AccountOperationRepository
    extends JpaRepository<AccountOperation, UUID>, JpaSpecificationExecutor<AccountOperation> {

  Optional<AccountOperation> findByOperationTypeAndIdempotencyKey(
      OperationType operationType, String idempotencyKey);

  /**
   * Lecture verrouillée d'une opération par {@code (type, idempotency_key)} — primitive de
   * déduplication {@code FOR UPDATE SKIP LOCKED} ({@code ASP-ID-INC-09-011}, {@code WP-ID-028}) :
   * un démarrage concurrent ne peut pas doubler l'exécution distante.
   */
  @Query(
      value =
          "SELECT * FROM account_operation"
              + " WHERE operation_type = :operationType AND idempotency_key = :idempotencyKey"
              + " FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  Optional<AccountOperation> findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked(
      @Param("operationType") String operationType, @Param("idempotencyKey") String idempotencyKey);

  List<AccountOperation> findByUserIdOrderByCreatedAtAsc(UUID userId);

  @Query(
      value = "SELECT * FROM account_operation WHERE id = :id FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  Optional<AccountOperation> findByIdForUpdateSkipLocked(@Param("id") UUID id);

  /**
   * Réserve les opérations {@code FAILED} dont le {@code next_retry_at} est échu, pour un
   * traitement concurrent sûr par plusieurs instances ({@code ASP-ID-INC-09-007/008}, {@code FOR
   * UPDATE SKIP LOCKED}).
   */
  @Query(
      value =
          "SELECT * FROM account_operation"
              + " WHERE status = 'FAILED' AND next_retry_at IS NOT NULL AND next_retry_at <= :now"
              + " ORDER BY next_retry_at ASC"
              + " LIMIT :limit"
              + " FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  List<AccountOperation> findDueFailedOperationsForUpdateSkipLocked(
      @Param("now") Instant now, @Param("limit") int limit);

  /**
   * Réserve les opérations bloquées en {@code PROCESSING} au-delà de la lease (worker mort ou crash
   * entre claim et exécution), pour récupération en {@code FAILED} rejouable ({@code
   * ASP-ID-INC-09-008}, {@code WP-ID-029}).
   */
  @Query(
      value =
          "SELECT * FROM account_operation"
              + " WHERE status = 'PROCESSING' AND updated_at < :staleBefore"
              + " ORDER BY updated_at ASC"
              + " LIMIT :limit"
              + " FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  List<AccountOperation> findStaleProcessingOperationsForUpdateSkipLocked(
      @Param("staleBefore") Instant staleBefore, @Param("limit") int limit);

  /**
   * Backlog Outbox ({@code ASP-ID-INC-09-016}, {@code WP-ID-070}) : opérations {@code FAILED} dont
   * la reprise est échue à {@code now} — file réelle en attente de traitement.
   */
  @Query(
      value =
          "SELECT COUNT(*) FROM account_operation"
              + " WHERE status = 'FAILED' AND next_retry_at IS NOT NULL AND next_retry_at <= :now",
      nativeQuery = true)
  long countDueFailedOperations(@Param("now") Instant now);

  /** Verrou consultatif de purge ({@code WP-ID-069}) — une seule instance purge à la fois. */
  @Query(value = "SELECT pg_try_advisory_xact_lock(:lockKey)", nativeQuery = true)
  Boolean tryAdvisoryXactLock(@Param("lockKey") long lockKey);

  /**
   * Purge bornée des opérations terminales ({@code COMPLETED}/{@code CANCELLED}) plus vieilles que
   * {@code cutoff} ({@code ASP-ID-INC-09-015}, {@code WP-ID-069}) : les {@code FAILED}/ {@code
   * PENDING}/{@code PROCESSING} sont conservées (file de reprise et administration).
   */
  @Modifying
  @Query(
      value =
          "DELETE FROM account_operation WHERE id IN ("
              + " SELECT id FROM account_operation"
              + " WHERE status IN ('COMPLETED','CANCELLED') AND updated_at < :cutoff"
              + " ORDER BY updated_at ASC LIMIT :batch)",
      nativeQuery = true)
  int deleteTerminalOperationsOlderThan(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}

package fr.ece.identity_service.identity.repository;

import fr.ece.identity_service.identity.entities.ReconciliationRun;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository des exécutions de réconciliation. */
public interface ReconciliationRunRepository
    extends JpaRepository<ReconciliationRun, UUID>, JpaSpecificationExecutor<ReconciliationRun> {

  Optional<ReconciliationRun> findTopByOrderByStartedAtDesc();

  @Query("SELECT r.id FROM ReconciliationRun r WHERE r.startedAt < :cutoff ORDER BY r.startedAt")
  List<UUID> findIdsStartedBefore(@Param("cutoff") Instant cutoff, Pageable pageable);
}

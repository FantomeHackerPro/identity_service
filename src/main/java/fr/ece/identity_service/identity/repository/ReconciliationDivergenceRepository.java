package fr.ece.identity_service.identity.repository;

import fr.ece.identity_service.enums.ReconciliationDivergenceStatus;
import fr.ece.identity_service.identity.entities.ReconciliationDivergence;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository des divergences de réconciliation. */
public interface ReconciliationDivergenceRepository
    extends JpaRepository<ReconciliationDivergence, UUID>,
        JpaSpecificationExecutor<ReconciliationDivergence> {

  Page<ReconciliationDivergence> findByRunId(UUID runId, Pageable pageable);

  Optional<ReconciliationDivergence> findByIdAndRunId(UUID id, UUID runId);

  long countByRunIdAndStatus(UUID runId, ReconciliationDivergenceStatus status);

  @Query(
      "SELECT d.status, COUNT(d) FROM ReconciliationDivergence d WHERE d.run.id = :runId "
          + "GROUP BY d.status")
  List<Object[]> countByRunIdGroupByStatus(@Param("runId") UUID runId);

  @Modifying
  @Query("DELETE FROM ReconciliationDivergence d WHERE d.run.id IN :runIds")
  int deleteByRunIdIn(@Param("runIds") List<UUID> runIds);
}

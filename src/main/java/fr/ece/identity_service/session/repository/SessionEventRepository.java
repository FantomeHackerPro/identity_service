package fr.ece.identity_service.session.repository;

import fr.ece.identity_service.session.entities.SessionEvent;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository Spring Data JPA de l'historique des événements de session ({@code session_event}). */
public interface SessionEventRepository
    extends JpaRepository<SessionEvent, UUID>, JpaSpecificationExecutor<SessionEvent> {

  boolean existsByExternalEventId(String externalEventId);

  @Modifying
  @Query("DELETE FROM SessionEvent e WHERE e.occurredAt < :cutoff")
  int deleteEventsOlderThan(@Param("cutoff") Instant cutoff);
}

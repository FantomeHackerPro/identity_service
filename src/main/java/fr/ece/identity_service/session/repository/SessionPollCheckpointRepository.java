package fr.ece.identity_service.session.repository;

import fr.ece.identity_service.session.entities.SessionPollCheckpoint;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository du checkpoint de polling {@code session_poll_checkpoint}. */
@Repository
public interface SessionPollCheckpointRepository
    extends JpaRepository<SessionPollCheckpoint, String> {

  Optional<SessionPollCheckpoint> findByCheckpointKey(String checkpointKey);
}

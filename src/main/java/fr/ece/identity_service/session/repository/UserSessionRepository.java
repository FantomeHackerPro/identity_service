package fr.ece.identity_service.session.repository;

import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository Spring Data JPA propre au module {@code session} ({@code user_session}). */
public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

  Optional<UserSession> findByKeycloakSessionId(String keycloakSessionId);

  Optional<UserSession> findByIdAndUserIdentityId(UUID id, UUID userIdentityId);

  List<UserSession> findByUserIdentityIdAndStatus(UUID userIdentityId, SessionStatus status);

  List<UserSession> findByUserIdentityIdAndStatusIn(
      UUID userIdentityId, Collection<SessionStatus> statuses);

  Page<UserSession> findByUserIdentityIdAndStatusOrderByLastSeenAtDesc(
      UUID userIdentityId, SessionStatus status, Pageable pageable);

  @Query("SELECT DISTINCT s.userIdentityId FROM UserSession s WHERE s.status IN :statuses")
  List<UUID> findDistinctUserIdentityIdsByStatusIn(
      @Param("statuses") Collection<SessionStatus> statuses);

  @Modifying
  @Query(
      """
      DELETE FROM UserSession s
      WHERE s.status <> fr.ece.identity_service.session.entities.SessionStatus.ACTIVE
        AND COALESCE(s.endedAt, s.updatedAt) < :cutoff
      """)
  int deleteInactiveSessionsOlderThan(@Param("cutoff") Instant cutoff);

  @Query(value = "SELECT pg_try_advisory_xact_lock(:lockKey)", nativeQuery = true)
  Boolean tryAdvisoryXactLock(@Param("lockKey") long lockKey);
}

package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.professional.entities.UserAvailabilityHistory;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link UserAvailabilityHistory}. */
public interface UserAvailabilityHistoryRepository
    extends JpaRepository<UserAvailabilityHistory, UUID> {

  Optional<UserAvailabilityHistory> findByUserIdentityIdAndCurrentEntryTrue(UUID userIdentityId);

  List<UserAvailabilityHistory> findAllByUserIdentityIdOrderByStartDateDescCreatedAtDesc(
      UUID userIdentityId);

  List<UserAvailabilityHistory> findAllByUserIdentityIdInAndCurrentEntryTrue(
      Collection<UUID> userIdentityIds);

  @Query(
      "SELECT DISTINCT a.userIdentityId FROM UserAvailabilityHistory a "
          + "WHERE a.currentEntry = true AND a.status = :status "
          + "AND a.visibility IN :allowedVisibilities")
  List<UUID> findUserIdsWithCurrentAvailability(
      @Param("status") AvailabilityStatus status,
      @Param("allowedVisibilities") Collection<VisibilityLevel> allowedVisibilities);
}

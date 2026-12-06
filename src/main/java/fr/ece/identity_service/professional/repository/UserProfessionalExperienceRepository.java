package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.professional.entities.UserProfessionalExperience;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link UserProfessionalExperience}. */
public interface UserProfessionalExperienceRepository
    extends JpaRepository<UserProfessionalExperience, UUID> {

  @Query(
      "SELECT e FROM UserProfessionalExperience e WHERE e.userIdentityId = :userIdentityId "
          + "AND e.deletedAt IS NULL AND (:includeArchived = true OR e.archived = false) "
          + "ORDER BY e.startDate DESC, e.createdAt DESC")
  List<UserProfessionalExperience> findByIdentity(
      @Param("userIdentityId") UUID userIdentityId,
      @Param("includeArchived") boolean includeArchived);

  Optional<UserProfessionalExperience> findByIdAndUserIdentityId(UUID id, UUID userIdentityId);

  List<UserProfessionalExperience>
      findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalseOrderByStartDateDesc(
          Collection<UUID> userIdentityIds);
}

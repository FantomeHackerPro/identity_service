package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.professional.entities.UserEducation;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link UserEducation}. */
public interface UserEducationRepository extends JpaRepository<UserEducation, UUID> {

  @Query(
      "SELECT ed FROM UserEducation ed WHERE ed.userIdentityId = :userIdentityId "
          + "AND ed.deletedAt IS NULL AND (:includeArchived = true OR ed.archived = false) "
          + "ORDER BY ed.startDate DESC, ed.createdAt DESC")
  List<UserEducation> findByIdentity(
      @Param("userIdentityId") UUID userIdentityId,
      @Param("includeArchived") boolean includeArchived);

  Optional<UserEducation> findByIdAndUserIdentityId(UUID id, UUID userIdentityId);

  List<UserEducation>
      findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalseOrderByStartDateDesc(
          Collection<UUID> userIdentityIds);

  @Query(
      "SELECT DISTINCT ed.userIdentityId FROM UserEducation ed "
          + "WHERE ed.deletedAt IS NULL AND ed.archived = false "
          + "AND ed.visibility IN :allowedVisibilities "
          + "AND (LOWER(ed.degree) LIKE :pattern ESCAPE '\\' OR LOWER(ed.institution) LIKE :pattern ESCAPE '\\')")
  List<UUID> findUserIdsMatchingEducation(
      @Param("pattern") String pattern,
      @Param("allowedVisibilities") Collection<VisibilityLevel> allowedVisibilities);
}

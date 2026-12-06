package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.professional.entities.Certification;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link Certification}. */
public interface CertificationRepository extends JpaRepository<Certification, UUID> {

  @Query(
      "SELECT c FROM Certification c WHERE c.userIdentityId = :userIdentityId "
          + "AND c.deletedAt IS NULL AND (:includeArchived = true OR c.archived = false) "
          + "ORDER BY c.obtainedAt DESC, c.createdAt DESC")
  List<Certification> findByIdentity(
      @Param("userIdentityId") UUID userIdentityId,
      @Param("includeArchived") boolean includeArchived);

  Optional<Certification> findByIdAndUserIdentityId(UUID id, UUID userIdentityId);

  List<Certification>
      findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalseOrderByObtainedAtDesc(
          Collection<UUID> userIdentityIds);

  @Query(
      "SELECT DISTINCT c.userIdentityId FROM Certification c "
          + "WHERE c.deletedAt IS NULL AND c.archived = false "
          + "AND c.visibility IN :allowedVisibilities "
          + "AND LOWER(c.name) LIKE :pattern ESCAPE '\\'")
  List<UUID> findUserIdsMatchingCertificationName(
      @Param("pattern") String pattern,
      @Param("allowedVisibilities") Collection<VisibilityLevel> allowedVisibilities);
}

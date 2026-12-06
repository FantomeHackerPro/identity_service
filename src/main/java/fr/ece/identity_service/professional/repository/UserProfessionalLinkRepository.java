package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.professional.entities.UserProfessionalLink;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link UserProfessionalLink}. */
public interface UserProfessionalLinkRepository extends JpaRepository<UserProfessionalLink, UUID> {

  @Query(
      "SELECT l FROM UserProfessionalLink l WHERE l.userIdentityId = :userIdentityId "
          + "AND l.deletedAt IS NULL AND (:includeArchived = true OR l.archived = false) "
          + "ORDER BY l.createdAt DESC")
  List<UserProfessionalLink> findByIdentity(
      @Param("userIdentityId") UUID userIdentityId,
      @Param("includeArchived") boolean includeArchived);

  Optional<UserProfessionalLink> findByIdAndUserIdentityId(UUID id, UUID userIdentityId);

  List<UserProfessionalLink> findAllByUserIdentityIdInAndDeletedAtIsNullAndArchivedFalse(
      Collection<UUID> userIdentityIds);
}

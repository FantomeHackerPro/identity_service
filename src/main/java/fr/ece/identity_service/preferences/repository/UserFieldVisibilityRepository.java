package fr.ece.identity_service.preferences.repository;

import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.preferences.entities.UserFieldVisibility;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès persistance pour {@link UserFieldVisibility}. */
public interface UserFieldVisibilityRepository extends JpaRepository<UserFieldVisibility, UUID> {

  List<UserFieldVisibility> findAllByUserIdentityId(UUID userIdentityId);

  Optional<UserFieldVisibility> findByUserIdentityIdAndFieldKey(
      UUID userIdentityId, VisibilityFieldKey fieldKey);

  List<UserFieldVisibility> findAllByUserIdentityIdIn(Collection<UUID> userIdentityIds);
}

package fr.ece.identity_service.preferences.repository;

import fr.ece.identity_service.preferences.entities.UserPreferences;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès persistance pour {@link UserPreferences}. */
public interface UserPreferencesRepository extends JpaRepository<UserPreferences, UUID> {

  Optional<UserPreferences> findByUserIdentityId(UUID userIdentityId);

  List<UserPreferences> findAllByUserIdentityIdIn(Collection<UUID> userIdentityIds);
}

package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.professional.entities.UserProfessionalProfile;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès persistance pour {@link UserProfessionalProfile}. */
public interface UserProfessionalProfileRepository
    extends JpaRepository<UserProfessionalProfile, UUID> {

  Optional<UserProfessionalProfile> findByUserIdentityId(UUID userIdentityId);

  List<UserProfessionalProfile> findAllByUserIdentityIdIn(Collection<UUID> userIdentityIds);
}

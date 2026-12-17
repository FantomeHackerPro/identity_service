package fr.ece.identity_service.identity.repository;

import fr.ece.identity_service.identity.entities.UserIdentity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Repository Spring Data JPA propre au module {@code identity}. */
public interface UserIdentityRepository
    extends JpaRepository<UserIdentity, UUID>, JpaSpecificationExecutor<UserIdentity> {

  boolean existsByEmail(String email);

  boolean existsByUsername(String username);

  Optional<UserIdentity> findByEmail(String email);

  Optional<UserIdentity> findByKeycloakUserId(String keycloakUserId);

  /** Nombre d'identités liées à un compte Keycloak (détection remote-only, {@code INC-20-054}). */
  long countByKeycloakUserIdIsNotNull();
}

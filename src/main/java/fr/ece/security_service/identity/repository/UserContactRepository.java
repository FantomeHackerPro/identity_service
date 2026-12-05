package fr.ece.security_service.identity.repository;

import fr.ece.security_service.identity.entities.UserContact;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repository Spring Data JPA des coordonnées complémentaires ({@code user_contact}). */
public interface UserContactRepository extends JpaRepository<UserContact, UUID> {

  List<UserContact> findByUserIdOrderByCreatedAtAsc(UUID userId);

  Optional<UserContact> findByIdAndUserId(UUID id, UUID userId);
}

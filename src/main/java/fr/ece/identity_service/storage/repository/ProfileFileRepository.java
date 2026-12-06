package fr.ece.identity_service.storage.repository;

import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.storage.entities.ProfileFile;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès persistance pour {@link ProfileFile}. */
public interface ProfileFileRepository extends JpaRepository<ProfileFile, UUID> {

  Optional<ProfileFile> findByIdempotencyKey(String idempotencyKey);

  Optional<ProfileFile> findByIdAndDeletedAtIsNull(UUID id);

  Optional<ProfileFile> findByIdAndUserIdentityIdAndDeletedAtIsNull(UUID id, UUID userIdentityId);

  Page<ProfileFile> findByUserIdentityIdAndDeletedAtIsNull(UUID userIdentityId, Pageable pageable);

  Page<ProfileFile> findByUserIdentityIdAndCategoryAndDeletedAtIsNull(
      UUID userIdentityId, ProfileFileCategory category, Pageable pageable);

  List<ProfileFile> findAllByStatusAndExpiresAtBefore(ProfileFileStatus status, Instant cutoff);

  List<ProfileFile> findAllByUserIdentityIdInAndDeletedAtIsNull(Collection<UUID> userIdentityIds);
}

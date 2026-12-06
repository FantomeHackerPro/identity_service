package fr.ece.identity_service.storage.entities;

import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Métadonnées d'un fichier de profil ({@code profile_file}, `STO-001`..`STO-015`). Aucun contenu
 * binaire n'est stocké en PostgreSQL et {@code objectKey} reste strictement interne (`STO-006`).
 */
@Entity
@Table(name = "profile_file")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileFile {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Enumerated(EnumType.STRING)
  @Column(name = "category", length = 40, nullable = false)
  private ProfileFileCategory category;

  @Column(name = "original_file_name", length = 255, nullable = false)
  private String originalFileName;

  @Column(name = "object_key", length = 500, nullable = false, unique = true)
  private String objectKey;

  @Column(name = "content_type", length = 120, nullable = false)
  private String contentType;

  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;

  @Column(name = "checksum", length = 128)
  private String checksum;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private ProfileFileStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", length = 20, nullable = false)
  private VisibilityLevel visibility;

  @Column(name = "idempotency_key", length = 150, unique = true)
  private String idempotencyKey;

  @Column(name = "request_hash", length = 64)
  private String requestHash;

  @Column(name = "expires_at")
  private Instant expiresAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @Version
  @Column(name = "version", nullable = false)
  private long version;
}

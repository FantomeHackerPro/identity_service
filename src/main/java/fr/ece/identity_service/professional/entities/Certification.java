package fr.ece.identity_service.professional.entities;

import fr.ece.identity_service.enums.VerificationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Certification professionnelle (`certification`, `PRO-005`, `PRO-006`, `PRO-013`, `PRO-017`). */
@Entity
@Table(name = "certification")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Certification {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Column(name = "name", length = 160, nullable = false)
  private String name;

  @Column(name = "issuing_organization", length = 160, nullable = false)
  private String issuingOrganization;

  @Column(name = "credential_reference", length = 120)
  private String credentialReference;

  @Column(name = "obtained_at", nullable = false)
  private LocalDate obtainedAt;

  @Column(name = "expires_at")
  private LocalDate expiresAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "verification_status", length = 30, nullable = false)
  private VerificationStatus verificationStatus;

  @Column(name = "verified_at")
  private Instant verifiedAt;

  @Column(name = "verified_by")
  private UUID verifiedBy;

  @Column(name = "proof_file_id")
  private UUID proofFileId;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", length = 20, nullable = false)
  private VisibilityLevel visibility;

  @Column(name = "archived", nullable = false)
  private boolean archived;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

package fr.ece.identity_service.professional.entities;

import fr.ece.identity_service.enums.ProfessionalLinkType;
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
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Lien professionnel externe ({@code user_professional_link}, `PRO-009`). */
@Entity
@Table(name = "user_professional_link")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfessionalLink {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Enumerated(EnumType.STRING)
  @Column(name = "link_type", length = 30, nullable = false)
  private ProfessionalLinkType linkType;

  @Column(name = "label", length = 120)
  private String label;

  @Column(name = "url", length = 500, nullable = false)
  private String url;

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

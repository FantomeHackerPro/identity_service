package fr.ece.identity_service.preferences.entities;

import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Règle de visibilité par champ ou section d'un utilisateur ({@code user_field_visibility},
 * `PRE-003`..`PRE-010`).
 */
@Entity
@Table(
    name = "user_field_visibility",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uq_user_field_visibility_identity_field",
            columnNames = {"user_identity_id", "field_key"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserFieldVisibility {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Enumerated(EnumType.STRING)
  @Column(name = "field_key", length = 64, nullable = false)
  private VisibilityFieldKey fieldKey;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", length = 20, nullable = false)
  private VisibilityLevel visibility;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

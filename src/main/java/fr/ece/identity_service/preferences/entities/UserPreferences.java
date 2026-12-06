package fr.ece.identity_service.preferences.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Préférences générales d'un utilisateur ({@code user_preferences}, `PRE-001`..`PRE-002`). */
@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreferences {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false, unique = true)
  private UUID userIdentityId;

  @Column(name = "preferred_locale", length = 20, nullable = false)
  private String preferredLocale;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "notification_settings", nullable = false, columnDefinition = "jsonb")
  private Map<String, Map<String, Boolean>> notificationSettings;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

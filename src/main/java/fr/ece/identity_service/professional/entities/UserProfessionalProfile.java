package fr.ece.identity_service.professional.entities;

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
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Informations générales du profil professionnel ({@code user_professional_profile}). */
@Entity
@Table(name = "user_professional_profile")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfessionalProfile {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false, unique = true)
  private UUID userIdentityId;

  @Column(name = "headline", length = 160)
  private String headline;

  @Column(name = "summary", length = 2000)
  private String summary;

  @Column(name = "years_of_experience")
  private Integer yearsOfExperience;

  @Column(name = "city", length = 120)
  private String city;

  @Column(name = "country", length = 120)
  private String country;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "presentation_preferences", columnDefinition = "jsonb")
  private Map<String, Object> presentationPreferences;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", length = 20, nullable = false)
  private VisibilityLevel visibility;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

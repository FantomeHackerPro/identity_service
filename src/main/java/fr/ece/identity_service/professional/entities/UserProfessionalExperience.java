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
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Expérience professionnelle d'un utilisateur ({@code user_professional_experience}). */
@Entity
@Table(name = "user_professional_experience")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfessionalExperience {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Column(name = "employer", length = 160, nullable = false)
  private String employer;

  @Column(name = "job_title", length = 160, nullable = false)
  private String jobTitle;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "end_date")
  private LocalDate endDate;

  @Column(name = "is_current_role", nullable = false)
  private boolean currentRole;

  @Column(name = "description", length = 2000)
  private String description;

  @Column(name = "location", length = 160)
  private String location;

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

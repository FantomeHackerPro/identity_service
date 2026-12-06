package fr.ece.identity_service.professional.entities;

import fr.ece.identity_service.enums.AvailabilityStatus;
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

/**
 * Historique et état courant de disponibilité ({@code user_availability_history}, `PRO-011..012`).
 */
@Entity
@Table(name = "user_availability_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserAvailabilityHistory {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 30, nullable = false)
  private AvailabilityStatus status;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "end_date")
  private LocalDate endDate;

  @Column(name = "allocation_percent")
  private Integer allocationPercent;

  @Column(name = "note", length = 500)
  private String note;

  @Column(name = "current_entry", nullable = false)
  private boolean currentEntry;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", length = 20, nullable = false)
  private VisibilityLevel visibility;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

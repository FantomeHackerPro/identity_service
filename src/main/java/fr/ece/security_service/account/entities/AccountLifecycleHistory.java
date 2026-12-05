package fr.ece.security_service.account.entities;

import fr.ece.security_service.enums.AccountStatus;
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

/**
 * Entité JPA traçant chaque transition de statut d'une identité dans {@code
 * account_lifecycle_history}.
 */
@Entity
@Table(name = "account_lifecycle_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountLifecycleHistory {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @Column(name = "previous_status", length = 30)
  private AccountStatus previousStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "new_status", length = 30, nullable = false)
  private AccountStatus newStatus;

  @Column(name = "reason", length = 500)
  private String reason;

  @Column(name = "changed_by", length = 150, nullable = false)
  private String changedBy;

  @Column(name = "changed_at", nullable = false, updatable = false)
  private Instant changedAt;

  @Column(name = "correlation_id", length = 100)
  private String correlationId;
}

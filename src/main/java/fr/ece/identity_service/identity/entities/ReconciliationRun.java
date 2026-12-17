package fr.ece.identity_service.identity.entities;

import fr.ece.identity_service.enums.ReconciliationRunStatus;
import fr.ece.identity_service.enums.ReconciliationRunType;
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
 * Exécution d'un moteur de réconciliation Identity ↔ Keycloak ({@code reconciliation_run} — {@code
 * ASP-ID-INC-11-001/002/003/011}).
 */
@Entity
@Table(name = "reconciliation_run")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReconciliationRun {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Enumerated(EnumType.STRING)
  @Column(name = "run_type", length = 20, nullable = false)
  private ReconciliationRunType runType;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private ReconciliationRunStatus status;

  @Column(name = "triggered_by", length = 200)
  private String triggeredBy;

  @Column(name = "window_start")
  private Instant windowStart;

  @Column(name = "window_end")
  private Instant windowEnd;

  @Column(name = "identities_scanned", nullable = false)
  private int identitiesScanned;

  @Column(name = "divergences_detected", nullable = false)
  private int divergencesDetected;

  @Column(name = "divergences_auto_resolved", nullable = false)
  private int divergencesAutoResolved;

  @Column(name = "divergences_pending_human", nullable = false)
  private int divergencesPendingHuman;

  @Column(name = "divergences_escalated", nullable = false)
  private int divergencesEscalated;

  @Column(name = "divergences_blocked", nullable = false)
  private int divergencesBlocked;

  @Column(name = "error_message", columnDefinition = "TEXT")
  private String errorMessage;

  @Column(name = "started_at", nullable = false, updatable = false)
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;
}

package fr.ece.identity_service.identity.entities;

import fr.ece.identity_service.enums.ReconciliationDecision;
import fr.ece.identity_service.enums.ReconciliationDivergenceStatus;
import fr.ece.identity_service.enums.ReconciliationPolicy;
import fr.ece.identity_service.enums.ReconciliationSeverity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Divergence détectée entre une identité ASPEN et sa réplique Keycloak ({@code
 * reconciliation_divergence} — {@code ASP-ID-INC-11-005..013}). Valeurs locales/distantes assainies
 * : uniquement des attributs du catalogue (noms, email, username), jamais de secret.
 */
@Entity
@Table(name = "reconciliation_divergence")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReconciliationDivergence {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "run_id", nullable = false)
  private ReconciliationRun run;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Column(name = "attribute", length = 60, nullable = false)
  private String attribute;

  @Column(name = "local_value", columnDefinition = "TEXT")
  private String localValue;

  @Column(name = "remote_value", columnDefinition = "TEXT")
  private String remoteValue;

  @Enumerated(EnumType.STRING)
  @Column(name = "severity", length = 10, nullable = false)
  private ReconciliationSeverity severity;

  @Enumerated(EnumType.STRING)
  @Column(name = "policy", length = 40, nullable = false)
  private ReconciliationPolicy policy;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private ReconciliationDivergenceStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "resolution", length = 40)
  private ReconciliationDecision resolution;

  @Column(name = "resolution_note", columnDefinition = "TEXT")
  private String resolutionNote;

  @Column(name = "resolved_by", length = 200)
  private String resolvedBy;

  @Column(name = "resolved_at")
  private Instant resolvedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
}

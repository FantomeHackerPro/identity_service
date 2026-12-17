package fr.ece.identity_service.session.entities;

import fr.ece.identity_service.enums.InboxEventStatus;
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

/**
 * Réception persistante d'un événement entrant avant traitement ({@code inbox_event}) — pattern
 * Inbox ({@code ASP-ID-INC-10-007/008}) : durable avant acquittement, dédupliquée par {@code
 * dedupKey}.
 */
@Entity
@Table(name = "inbox_event")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InboxEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "dedup_key", length = 200, nullable = false, unique = true)
  private String dedupKey;

  @Enumerated(EnumType.STRING)
  @Column(name = "source", length = 30, nullable = false)
  private SessionEventSource source;

  @Column(name = "event_type", length = 60)
  private String eventType;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private InboxEventStatus status;

  @Column(name = "attempt_count", nullable = false)
  private int attemptCount;

  @Column(name = "last_error_code", length = 100)
  private String lastErrorCode;

  @Column(name = "last_error_message", length = 500)
  private String lastErrorMessage;

  @Column(name = "received_at", nullable = false)
  private Instant receivedAt;

  @Column(name = "processed_at")
  private Instant processedAt;

  /**
   * Prochaine tentative éligible du worker Inbox ({@code ASP-ID-INC-10-010}, {@code V18}) : {@code
   * null} = immédiatement éligible ; après un échec, backoff exponentiel borné ({@code
   * aspen.session.inbox-backoff-*}).
   */
  @Column(name = "next_attempt_at")
  private Instant nextAttemptAt;

  /**
   * Snapshot normalisé de l'événement au moment de la réception ({@code ASP-ID-INC-10-016}, {@code
   * WP-ID-031}) — champs sûrs du contrat {@code evenements-keycloak-v1.2} (type, userId Keycloak,
   * sessionId, occurredAt, ip, userAgent, result, métadonnées bornées) ; {@code null} pour les
   * réceptions antérieures à {@code V15}, non rejouables.
   */
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "payload", columnDefinition = "jsonb")
  private Map<String, Object> payload;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

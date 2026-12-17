package fr.ece.identity_service.session.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Checkpoint persistant du polling des événements Keycloak ({@code session_poll_checkpoint}, {@code
 * ASP-ID-INC-10-012/013}, {@code WP-ID-027}) : curseur durable par source ({@code checkpointKey}),
 * fenêtre balayée, plus ancien {@code maxEventTime} observé et drapeau de complétude du scan. Ne
 * progresse qu'après persistance des événements de la fenêtre ({@code RG-ID-INC-10-010}).
 */
@Entity
@Table(name = "session_poll_checkpoint")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionPollCheckpoint {

  /** Clé de la source pollée (ex. {@code KEYCLOAK_EVENTS}). */
  @Id
  @Column(name = "checkpoint_key", length = 50, nullable = false, updatable = false)
  private String checkpointKey;

  @Column(name = "window_from", nullable = false)
  private LocalDate windowFrom;

  @Column(name = "window_to", nullable = false)
  private LocalDate windowTo;

  @Column(name = "max_event_time")
  private Instant maxEventTime;

  @Column(name = "events_seen", nullable = false)
  private long eventsSeen;

  @Column(name = "scan_complete", nullable = false)
  private boolean scanComplete;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}

package fr.ece.identity_service.session.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.net.InetAddress;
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

/** Historique append-oriented des événements de session ({@code session_event}, §5.3). */
@Entity
@Table(name = "session_event")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "session_id")
  private UUID sessionId;

  @Column(name = "user_identity_id", nullable = false)
  private UUID userIdentityId;

  @Column(name = "external_event_id", length = 200, unique = true)
  private String externalEventId;

  @Enumerated(EnumType.STRING)
  @Column(name = "event_type", length = 40, nullable = false)
  private SessionEventType eventType;

  @Enumerated(EnumType.STRING)
  @Column(name = "result", length = 20, nullable = false)
  private SessionEventResult result;

  @Column(name = "occurred_at", nullable = false)
  private Instant occurredAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "source", length = 30, nullable = false)
  private SessionEventSource source;

  @Column(name = "actor_identity_id")
  private UUID actorIdentityId;

  @JdbcTypeCode(SqlTypes.INET)
  @Column(name = "ip_address", columnDefinition = "inet")
  private InetAddress ipAddress;

  @Column(name = "user_agent", length = 500)
  private String userAgent;

  @Column(name = "correlation_id", length = 100)
  private String correlationId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "metadata", columnDefinition = "jsonb")
  private Map<String, Object> metadata;
}

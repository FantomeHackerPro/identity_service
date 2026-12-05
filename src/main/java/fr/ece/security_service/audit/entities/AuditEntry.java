package fr.ece.security_service.audit.entities;

import fr.ece.security_service.enums.AuditActorType;
import fr.ece.security_service.enums.AuditResult;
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

/** Entité JPA immuable traçant les actions sensibles dans {@code audit_entry} (PRD §23). */
@Entity
@Table(name = "audit_entry")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "actor_id", length = 150, nullable = false, updatable = false)
  private String actorId;

  @Enumerated(EnumType.STRING)
  @Column(name = "actor_type", length = 30, nullable = false, updatable = false)
  private AuditActorType actorType;

  @Column(name = "action", length = 100, nullable = false, updatable = false)
  private String action;

  @Column(name = "target_type", length = 80, nullable = false, updatable = false)
  private String targetType;

  @Column(name = "target_id", length = 150, nullable = false, updatable = false)
  private String targetId;

  @Enumerated(EnumType.STRING)
  @Column(name = "result", length = 20, nullable = false, updatable = false)
  private AuditResult result;

  @Column(name = "reason", length = 500, updatable = false)
  private String reason;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "before_data", columnDefinition = "jsonb", updatable = false)
  private Map<String, Object> beforeData;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "after_data", columnDefinition = "jsonb", updatable = false)
  private Map<String, Object> afterData;

  @Column(name = "correlation_id", length = 100, updatable = false)
  private String correlationId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
}

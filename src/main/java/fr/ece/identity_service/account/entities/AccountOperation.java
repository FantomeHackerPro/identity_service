package fr.ece.identity_service.account.entities;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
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

/** Entité JPA de suivi des opérations interservices récupérables ({@code account_operation}). */
@Entity
@Table(name = "account_operation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountOperation {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "user_id")
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @Column(name = "operation_type", length = 60, nullable = false)
  private OperationType operationType;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_system", length = 60, nullable = false)
  private TargetSystem targetSystem;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_status", length = 30)
  private AccountStatus targetStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private OperationStatus status;

  @Column(name = "attempt_count", nullable = false)
  private int attemptCount;

  @Column(name = "idempotency_key", length = 150, nullable = false)
  private String idempotencyKey;

  @Column(name = "request_hash", length = 64)
  private String requestHash;

  @Column(name = "correlation_id", length = 100)
  private String correlationId;

  @Column(name = "last_error_code", length = 100)
  private String lastErrorCode;

  @Column(name = "last_error_message", length = 500)
  private String lastErrorMessage;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "next_retry_at")
  private Instant nextRetryAt;

  @Column(name = "completed_at")
  private Instant completedAt;
}

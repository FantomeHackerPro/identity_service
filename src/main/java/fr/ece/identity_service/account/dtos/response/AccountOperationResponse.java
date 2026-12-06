package fr.ece.identity_service.account.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
import java.time.Instant;
import java.util.UUID;

/** DTO de réponse admin pour le suivi des opérations interservices ({@code account_operation}). */
public record AccountOperationResponse(
    UUID id,
    UUID userId,
    OperationType operationType,
    TargetSystem targetSystem,
    AccountStatus targetStatus,
    OperationStatus status,
    int attemptCount,
    String idempotencyKey,
    String correlationId,
    String lastErrorCode,
    String lastErrorMessage,
    Instant createdAt,
    Instant updatedAt,
    Instant nextRetryAt,
    Instant completedAt) {}

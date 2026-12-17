package fr.ece.identity_service.identity.dtos.response;

import fr.ece.identity_service.enums.ReconciliationRunStatus;
import fr.ece.identity_service.enums.ReconciliationRunType;
import java.time.Instant;
import java.util.UUID;

/** Vue d'une exécution de réconciliation ({@code ASP-ID-INC-11-011}). */
public record ReconciliationRunResponse(
    UUID id,
    ReconciliationRunType runType,
    ReconciliationRunStatus status,
    String triggeredBy,
    Instant windowStart,
    Instant windowEnd,
    int identitiesScanned,
    int divergencesDetected,
    int divergencesAutoResolved,
    int divergencesPendingHuman,
    int divergencesEscalated,
    int divergencesBlocked,
    String errorMessage,
    Instant startedAt,
    Instant completedAt) {}

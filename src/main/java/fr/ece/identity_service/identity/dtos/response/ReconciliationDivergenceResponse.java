package fr.ece.identity_service.identity.dtos.response;

import fr.ece.identity_service.enums.ReconciliationDecision;
import fr.ece.identity_service.enums.ReconciliationDivergenceStatus;
import fr.ece.identity_service.enums.ReconciliationPolicy;
import fr.ece.identity_service.enums.ReconciliationSeverity;
import java.time.Instant;
import java.util.UUID;

/** Vue d'une divergence de réconciliation ({@code ASP-ID-INC-11-005/012/013}). */
public record ReconciliationDivergenceResponse(
    UUID id,
    UUID runId,
    UUID userIdentityId,
    String attribute,
    String localValue,
    String remoteValue,
    ReconciliationSeverity severity,
    ReconciliationPolicy policy,
    ReconciliationDivergenceStatus status,
    ReconciliationDecision resolution,
    String resolutionNote,
    String resolvedBy,
    Instant resolvedAt,
    Instant createdAt) {}

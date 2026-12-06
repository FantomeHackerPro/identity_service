package fr.ece.identity_service.session.dtos.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Résumé de confirmation suite à une révocation de session(s) (`SES-005`..`SES-007`, `SES-019`).
 */
public record SessionRevocationResponse(
    UUID userId, int revokedCount, boolean currentPreserved, Instant revokedAt) {}

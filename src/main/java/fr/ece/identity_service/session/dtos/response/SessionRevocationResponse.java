package fr.ece.identity_service.session.dtos.response;

import java.time.Instant;
import java.util.UUID;

/** Résumé de confirmation suite à une révocation de session(s). */
public record SessionRevocationResponse(
    UUID userId, int revokedCount, boolean currentPreserved, Instant revokedAt) {}

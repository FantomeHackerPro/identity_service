package fr.ece.identity_service.session.dtos.response;

import fr.ece.identity_service.session.entities.SessionStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO de réponse non sensible d'une session utilisateur (`SES-003`, `SES-017`, `SES-018`) : aucun
 * secret, jeton ou identifiant technique interne Keycloak exposé.
 */
public record UserSessionResponse(
    UUID id,
    UUID userId,
    boolean current,
    SessionStatus status,
    String clientId,
    String ipAddress,
    String userAgent,
    Instant startedAt,
    Instant lastSeenAt,
    Instant endedAt) {}

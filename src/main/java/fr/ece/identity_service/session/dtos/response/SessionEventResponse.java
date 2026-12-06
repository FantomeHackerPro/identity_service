package fr.ece.identity_service.session.dtos.response;

import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.session.entities.SessionEventType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** DTO de réponse paginée d'un événement de session (`SES-013`, `SES-014`). */
public record SessionEventResponse(
    UUID id,
    UUID sessionId,
    UUID userId,
    SessionEventType eventType,
    SessionEventResult result,
    SessionEventSource source,
    UUID actorIdentityId,
    String ipAddress,
    String userAgent,
    String correlationId,
    Map<String, Object> metadata,
    Instant occurredAt) {}

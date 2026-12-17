package fr.ece.identity_service.session.dtos.response;

import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.session.entities.SessionEventSource;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * DTO de réponse d'un événement Inbox ({@code ASP-ID-INC-10-016}, {@code WP-ID-031}) — consultation
 * administrateur contrôlée ; {@code payload} = snapshot normalisé sans secret.
 */
public record InboxEventResponse(
    UUID id,
    String dedupKey,
    SessionEventSource source,
    String eventType,
    InboxEventStatus status,
    int attemptCount,
    String lastErrorCode,
    String lastErrorMessage,
    Instant receivedAt,
    Instant processedAt,
    Instant createdAt,
    Instant updatedAt,
    Map<String, Object> payload) {}

package fr.ece.identity_service.session.dtos.response;

/**
 * Accusé de réception d'un lot d'événements poussés ({@code POST /api/v1/internal/session-events}).
 * {@code ingested} compte les événements effectivement traités et acquittés ; les doublons et les
 * événements hors catalogue sont reçus mais non comptés.
 */
public record SessionEventsIngestResponse(int received, int ingested) {}

package fr.ece.security_service.configs.exception;

import java.time.Instant;

/**
 * Format centralisé et stable des réponses d'erreur HTTP JSON (PRD §20 et §28).
 *
 * @param timestamp horodatage UTC ISO-8601
 * @param status code HTTP numérique
 * @param code code d'erreur applicatif stable
 * @param message message sûr destiné au client (aucun détail interne ni secret)
 * @param path URI de la requête
 * @param traceId identifiant de corrélation
 */
public record ApiErrorResponse(
    Instant timestamp, int status, String code, String message, String path, String traceId) {}

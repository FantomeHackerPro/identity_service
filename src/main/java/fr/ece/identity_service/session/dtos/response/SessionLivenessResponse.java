package fr.ece.identity_service.session.dtos.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Réponse du sondage de vivacité de session ({@code GET /api/v1/sessions/me/liveness}) : indique si
 * la session Keycloak portée par le {@code sid} du jeton appelant est active localement. Sans
 * donnée sensible — consommée par les autres services ASPEN pour borner la fenêtre JWT résiduelle.
 */
@Schema(description = "État de vivacité de la session courante")
public record SessionLivenessResponse(
    @Schema(description = "true si la session est active (ou dans la grâce de propagation)")
        boolean active) {}

package fr.ece.identity_service.session.dtos.request;

import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Lot d'événements Keycloak poussés par l'Event Listener SPI ({@code ASP-ID-INC-10-003/006}, {@code
 * WP-ID-026}) — même forme que la représentation Admin {@code /events}, contrat {@code
 * evenements-keycloak-v1.2}.
 */
public record SessionEventsIngestRequest(
    @NotEmpty @Size(max = 200) List<KeycloakUserEventRepresentation> events) {}

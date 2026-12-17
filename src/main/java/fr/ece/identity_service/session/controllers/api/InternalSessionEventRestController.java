package fr.ece.identity_service.session.controllers.api;

import fr.ece.identity_service.configs.security.InternalServiceAuthGuard;
import fr.ece.identity_service.session.dtos.request.SessionEventsIngestRequest;
import fr.ece.identity_service.session.dtos.response.SessionEventsIngestResponse;
import fr.ece.identity_service.session.services.SessionSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Interface interne sécurisée de réception des événements Keycloak poussés par l'Event Listener SPI
 * ({@code ASP-ID-INC-10-006}, {@code WP-ID-026}, {@code RG-ID-INC-10-001/002/004/005/006}).
 *
 * <p>Même double barrière que {@code /api/v1/internal/permissions} : JWT technique + allowlist
 * client ({@code aspen.security.internal.allowed-client-ids}) + scopes requis ({@code
 * aspen.security.internal.required-scopes}). Livraison {@code at-least-once} : l'acquittement
 * {@code 202} n'intervient qu'après passage par l'Inbox persistante dédupliquée — les ré-émissions
 * et les doublons polling/SPI sont neutralisés par {@code dedup_key}.
 */
@RestController
@RequestMapping("/api/v1/internal")
@RequiredArgsConstructor
@Tag(name = "Internal", description = "Endpoints internes service-à-service")
public class InternalSessionEventRestController {

  private final SessionSyncService sessionSyncService;
  private final InternalServiceAuthGuard internalServiceAuthGuard;

  @PostMapping("/session-events")
  @Operation(summary = "Recevoir un lot d'événements Keycloak poussés par le listener SPI")
  @ApiResponses({
    @ApiResponse(responseCode = "202", description = "Lot reçu et ingéré via l'Inbox"),
    @ApiResponse(responseCode = "400", description = "Requête invalide"),
    @ApiResponse(responseCode = "403", description = "Client appelant non autorisé")
  })
  public ResponseEntity<SessionEventsIngestResponse> ingestEvents(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SessionEventsIngestRequest request) {
    internalServiceAuthGuard.requireAllowedServiceClient(jwt);
    int ingested = sessionSyncService.ingestPushedEvents(request.events());
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(new SessionEventsIngestResponse(request.events().size(), ingested));
  }
}

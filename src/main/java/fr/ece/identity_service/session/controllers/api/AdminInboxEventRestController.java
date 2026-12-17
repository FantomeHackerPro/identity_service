package fr.ece.identity_service.session.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.session.dtos.response.InboxEventResponse;
import fr.ece.identity_service.session.services.SessionSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin d'administration contrôlée des événements Inbox en échec ({@code
 * /api/v1/admin/inbox-events} — {@code ASP-ID-INC-10-016}, {@code RG-ID-INC-10-013}).
 */
@RestController
@RequestMapping("/api/v1/admin/inbox-events")
@RequiredArgsConstructor
@Tag(
    name = "Admin Inbox Events",
    description = "Consultation et rejeu contrôlé des événements Inbox en échec")
public class AdminInboxEventRestController {

  private final SessionSyncService sessionSyncService;

  @GetMapping
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).INBOX_EVENT_READ)")
  @Operation(summary = "Lister et filtrer les événements Inbox (pagination bornée)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page d'événements Inbox"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission INBOX_EVENT_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<InboxEventResponse>> listInboxEvents(
      @RequestParam(required = false) InboxEventStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    return ResponseEntity.ok(
        sessionSyncService.searchInboxEvents(
            status != null ? status.name() : null, from, to, page, size, sort));
  }

  @GetMapping("/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).INBOX_EVENT_READ)")
  @Operation(summary = "Consulter le détail d'un événement Inbox (payload normalisé inclus)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Événement Inbox trouvé"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission INBOX_EVENT_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Événement Inbox introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<InboxEventResponse> getInboxEvent(@PathVariable UUID id) {
    return ResponseEntity.ok(sessionSyncService.getInboxEvent(id));
  }

  @PostMapping("/{id}/retry")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).INBOX_EVENT_RETRY, #id.toString())")
  @Operation(summary = "Rejouer un événement Inbox en échec à partir de son snapshot persisté")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Événement rejoué (statut final retourné)"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission INBOX_EVENT_RETRY refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Événement Inbox introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Événement non rejouable (non FAILED, verrouillé ou payload absent)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<InboxEventResponse> retryInboxEvent(
      @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, HttpServletRequest httpRequest) {
    String actorSubject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(sessionSyncService.retryInboxEvent(id, actorSubject, traceId));
  }
}

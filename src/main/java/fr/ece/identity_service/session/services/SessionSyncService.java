package fr.ece.identity_service.session.services;

import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.session.dtos.response.InboxEventResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Contrat de synchronisation, réconciliation et purge du module {@code session}. */
public interface SessionSyncService {

  int pollKeycloakEvents();

  int reconcileActiveSessions();

  int purgeExpiredSessionData();

  /**
   * Ingère un lot d'événements Keycloak poussés par l'Event Listener SPI ({@code
   * ASP-ID-INC-10-006}, {@code WP-ID-026}) via le même pipeline Inbox dédupliqué que le polling
   * ({@code RG-ID-INC-10-006} : doublons SPI/polling neutralisés par {@code dedup_key}).
   *
   * @return nombre d'événements effectivement ingérés et acquittés
   */
  int ingestPushedEvents(List<KeycloakUserEventRepresentation> events);

  /**
   * Draine les événements Inbox éligibles ({@code RECEIVED} non acquittés et {@code FAILED} sous le
   * plafond de tentatives dont le backoff {@code next_attempt_at} est échu) — worker dédié {@code
   * ASP-ID-INC-10-009/010}, lot borné, {@code FOR UPDATE SKIP LOCKED}.
   *
   * @return nombre d'événements effectivement acquittés {@code PROCESSED}
   */
  int processDueInboxEvents();

  /**
   * Recherche paginée et filtrée des événements Inbox ({@code ASP-ID-INC-10-016}, {@code
   * RG-ID-INC-10-013} — consultables), tri borné côté serveur.
   */
  PageResponse<InboxEventResponse> searchInboxEvents(
      String status, Instant from, Instant to, int page, int size, String sort);

  /** Détail d'un événement Inbox (payload normalisé inclus). */
  InboxEventResponse getInboxEvent(UUID id);

  /**
   * Rejeu contrôlé d'un événement Inbox en échec ({@code ASP-ID-INC-10-016}, {@code
   * RG-ID-INC-10-013} — récupérables) : re-traite le snapshot {@code payload} persisté en {@code
   * V15} sans rappeler Keycloak ; audité ({@code actorId}/{@code correlationId}).
   *
   * @throws fr.ece.identity_service.configs.exception.ApiException {@code 404} introuvable, {@code
   *     409} non rejouable ({@code FAILED} requis, payload absent ou illisible)
   */
  InboxEventResponse retryInboxEvent(UUID id, String actorSubject, String correlationId);
}

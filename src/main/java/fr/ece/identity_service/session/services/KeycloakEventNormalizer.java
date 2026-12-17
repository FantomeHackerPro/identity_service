package fr.ece.identity_service.session.services;

import fr.ece.identity_service.configs.idempotency.IdempotencySupport;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventType;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Normaliseur d'événements Keycloak ({@code ASP-ID-INC-10-001/002}, {@code WP-ID-025}) : convertit
 * la représentation Admin {@code /events} en événement normalisé {@link NormalizedEvent} selon le
 * catalogue {@link KeycloakEventCatalogue} (contrat {@code evenements-keycloak-v1.1}). Retourne
 * {@code null} pour les événements non consommés ou incomplets (type inconnu, {@code userId}
 * absent) — l'appelant les ignore sans les persister.
 */
@Component
@RequiredArgsConstructor
public class KeycloakEventNormalizer {

  private final Clock clock;

  /**
   * Normalise un événement Keycloak brut. {@code null} si le type n'est pas dans le catalogue ou si
   * {@code userId} est absent — jamais d'événement partiellement normalisé.
   */
  public NormalizedEvent normalize(KeycloakUserEventRepresentation event) {
    if (event == null) {
      return null;
    }
    SessionEventType type = mapType(event.type());
    if (type == null || event.userId() == null || event.userId().isBlank()) {
      return null;
    }
    Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : Instant.now(clock);
    return new NormalizedEvent(
        event.type() != null
            ? truncate(event.type().strip(), KeycloakEventCatalogue.RAW_TYPE_MAX_LENGTH)
            : null,
        type,
        resolveExternalEventId(event),
        event.userId().strip(),
        event.sessionId() != null && !event.sessionId().isBlank()
            ? event.sessionId().strip()
            : null,
        event.clientId() != null && !event.clientId().isBlank() ? event.clientId().strip() : null,
        occurredAt,
        event.ipAddress(),
        extractSafeUserAgent(event.details()),
        event.error() == null || event.error().isBlank()
            ? SessionEventResult.SUCCESS
            : SessionEventResult.FAILURE,
        event.clientId() != null && !event.clientId().isBlank()
            ? Map.of("clientId", event.clientId().strip())
            : null);
  }

  private static SessionEventType mapType(String rawType) {
    if (rawType == null || rawType.isBlank()) {
      return null;
    }
    return KeycloakEventCatalogue.KEYCLOAK_TYPE_TO_SESSION_EVENT_TYPE.get(
        rawType.strip().toUpperCase(Locale.ROOT));
  }

  /**
   * Clé de déduplication externe : {@code id} Keycloak si présent, sinon empreinte SHA-256 du tuple
   * canonique (type|userId|sessionId|time|clientId|ipAddress) — préfixe {@code hash:}. Convention
   * inchangée depuis {@code WP-ID-024} (régression interdite).
   */
  private static String resolveExternalEventId(KeycloakUserEventRepresentation event) {
    if (event.id() != null && !event.id().isBlank()) {
      return truncate(event.id().strip(), KeycloakEventCatalogue.EXTERNAL_EVENT_ID_MAX_LENGTH);
    }
    String canonical =
        String.join(
            "|",
            nullToEmpty(event.type()),
            nullToEmpty(event.userId()),
            nullToEmpty(event.sessionId()),
            event.time() != null ? event.time().toString() : "",
            nullToEmpty(event.clientId()),
            nullToEmpty(event.ipAddress()));
    return "hash:" + IdempotencySupport.sha256Hex(canonical);
  }

  private static String extractSafeUserAgent(Map<String, String> details) {
    if (details == null || details.isEmpty()) {
      return null;
    }
    String raw = details.get("user_agent");
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return truncate(raw.strip(), 500);
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value.strip();
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }

  /**
   * Événement Keycloak normalisé selon {@code evenements-keycloak-v1.1}. {@code ipAddress} reste
   * brute (parsing {@code InetAddress} laissé à l'appelant).
   */
  public record NormalizedEvent(
      String rawType,
      SessionEventType type,
      String externalEventId,
      String userId,
      String sessionId,
      String clientId,
      Instant occurredAt,
      String ipAddress,
      String userAgent,
      SessionEventResult result,
      Map<String, Object> metadata) {}
}

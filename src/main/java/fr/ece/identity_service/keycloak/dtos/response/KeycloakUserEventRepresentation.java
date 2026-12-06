package fr.ece.identity_service.keycloak.dtos.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.Map;

/** Représentation d'un événement retourné par Keycloak Admin API ({@code /events}). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KeycloakUserEventRepresentation(
    String id,
    Long time,
    String type,
    String realmId,
    String clientId,
    String userId,
    String sessionId,
    String ipAddress,
    String error,
    Map<String, String> details) {

  public Instant occurredAt() {
    return time != null && time > 0 ? Instant.ofEpochMilli(time) : null;
  }
}

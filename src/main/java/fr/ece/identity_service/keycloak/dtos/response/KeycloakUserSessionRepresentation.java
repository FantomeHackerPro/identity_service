package fr.ece.identity_service.keycloak.dtos.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.Map;

/**
 * Représentation d'une session active retournée par Keycloak Admin API ({@code
 * /users/{id}/sessions}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KeycloakUserSessionRepresentation(
    String id,
    String username,
    String userId,
    String ipAddress,
    Long start,
    Long lastAccess,
    Map<String, String> clients,
    Boolean rememberMe) {

  public Instant startedAt() {
    return start != null && start > 0 ? Instant.ofEpochMilli(start) : null;
  }

  public Instant lastAccessedAt() {
    return lastAccess != null && lastAccess > 0 ? Instant.ofEpochMilli(lastAccess) : null;
  }

  public String primaryClientId() {
    if (clients == null || clients.isEmpty()) {
      return null;
    }
    return clients.values().stream()
        .filter(v -> v != null && !v.isBlank())
        .findFirst()
        .orElse(null);
  }
}

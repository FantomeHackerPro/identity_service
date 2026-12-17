package fr.ece.identity_service.keycloak.dtos.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

/**
 * Représentation d'un événement d'administration retourné par Keycloak Admin API ({@code
 * /admin-events}).
 *
 * <p>Contrairement aux événements utilisateur ({@code /events}), les admin events décrivent des
 * <b>opérations</b> ({@code operationType} + {@code resourceType} + {@code resourcePath}) : logout
 * global, suppression d'utilisateur ou de session, réinitialisation de mot de passe, etc.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KeycloakAdminEventRepresentation(
    String id,
    Long time,
    String operationType,
    String resourceType,
    String resourcePath,
    KeycloakAdminEventAuthDetails authDetails) {

  public Instant occurredAt() {
    return time != null && time > 0 ? Instant.ofEpochMilli(time) : null;
  }

  /** Détails d'authentification de l'acteur ayant produit l'opération. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record KeycloakAdminEventAuthDetails(
      String realmId, String clientId, String userId, String ipAddress) {}
}

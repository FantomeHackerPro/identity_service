package fr.ece.identity_service.keycloak.dtos.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Représentation partielle d'un utilisateur retourné par Keycloak Admin API. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KeycloakUserRepresentation(
    String id,
    String username,
    String email,
    Boolean emailVerified,
    Boolean enabled,
    String firstName,
    String lastName,
    Map<String, List<String>> attributes) {

  public boolean isEmailVerified() {
    return Boolean.TRUE.equals(emailVerified);
  }

  public boolean isEnabled() {
    return Boolean.TRUE.equals(enabled);
  }

  public Optional<String> aspenIdentityId() {
    if (attributes == null) {
      return Optional.empty();
    }
    List<String> values = attributes.get("aspenIdentityId");
    if (values == null || values.isEmpty()) {
      return Optional.empty();
    }
    String first = values.getFirst();
    return first != null && !first.isBlank() ? Optional.of(first.strip()) : Optional.empty();
  }
}

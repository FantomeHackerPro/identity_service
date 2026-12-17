package fr.ece.identity_service.account.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Requête interne de republication des codes de permission d'un sujet (appelée par le Security
 * Service). {@code subject} est le {@code sub} Keycloak de l'utilisateur.
 */
public record PermissionsSyncRequest(
    @NotBlank @Size(max = 64) String subject,
    @NotNull @Size(max = 200)
        List<@NotBlank @Size(max = 128) @Pattern(regexp = "^[A-Za-z0-9_.:\\-]+$") String>
            permissions) {

  public PermissionsSyncRequest {
    subject = subject != null ? subject.strip() : null;
    if (permissions != null) {
      Set<String> deduplicated = new LinkedHashSet<>();
      permissions.stream()
          .filter(p -> p != null && !p.isBlank())
          .map(String::strip)
          .forEach(deduplicated::add);
      permissions = List.copyOf(deduplicated);
    }
  }
}

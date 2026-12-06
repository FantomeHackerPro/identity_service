package fr.ece.identity_service.identity.dtos.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Requête d'initiation de changement d'email via workflow Keycloak distinct (`IDM-FR-012`). */
public record UserIdentityEmailChangeRequest(
    @NotBlank(message = "New email is required")
        @Email(message = "New email format is invalid")
        @Size(max = 320, message = "New email must not exceed 320 characters")
        String newEmail) {

  public UserIdentityEmailChangeRequest {
    if (newEmail != null) {
      newEmail = newEmail.strip();
    }
  }
}

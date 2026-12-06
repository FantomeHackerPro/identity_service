package fr.ece.identity_service.identity.dtos.request;

import fr.ece.identity_service.enums.AccountType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Requête de création d'identité ASPEN (sans champs techniques anti mass-assignment : {@code
 * keycloakUserId}, {@code status}, {@code createdAt} ou rôles sont exclus).
 */
public record UserIdentityCreateRequest(
    @NotBlank(message = "Email is required")
        @Email(message = "Email format is invalid")
        @Size(max = 320, message = "Email must not exceed 320 characters")
        String email,
    @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name must not exceed 100 characters")
        String firstName,
    @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name must not exceed 100 characters")
        String lastName,
    @Size(max = 30, message = "Phone number must not exceed 30 characters")
        @Pattern(regexp = "^$|^[+0-9().\\-\\s]{6,30}$", message = "Phone number format is invalid")
        String phoneNumber,
    AccountType accountType) {

  public UserIdentityCreateRequest {
    if (email != null) {
      email = email.strip();
    }
  }
}

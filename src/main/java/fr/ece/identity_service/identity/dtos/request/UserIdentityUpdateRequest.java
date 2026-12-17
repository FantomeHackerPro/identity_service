package fr.ece.identity_service.identity.dtos.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Requête de modification partielle ({@code PATCH /api/v1/identities/me}) limitée aux champs
 * personnels autorisés : prénom, nom, téléphone et nom d'affichage. Tout champ technique (email,
 * statut, keycloakUserId, rôles) est exclu pour prévenir le mass assignment.
 */
public record UserIdentityUpdateRequest(
    @Size(max = 100, message = "First name must not exceed 100 characters")
        @Pattern(regexp = ".*\\S.*", message = "First name must not be blank")
        String firstName,
    @Size(max = 100, message = "Last name must not exceed 100 characters")
        @Pattern(regexp = ".*\\S.*", message = "Last name must not be blank")
        String lastName,
    @Size(max = 30, message = "Phone number must not exceed 30 characters")
        @Pattern(regexp = "^$|^[+0-9().\\-\\s]{6,30}$", message = "Phone number format is invalid")
        String phoneNumber,
    @Size(max = 150, message = "Display name must not exceed 150 characters")
        @Pattern(regexp = "^$|.*\\S.*", message = "Display name must not be blank")
        String displayName) {}

package fr.ece.security_service.identity.dtos.request;

import fr.ece.security_service.enums.ContactType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Requête d'ajout d'une coordonnée complémentaire sur le profil authentifié. */
public record UserContactCreateRequest(
    @NotNull(message = "Contact type is required") ContactType contactType,
    @NotBlank(message = "Contact value is required")
        @Size(max = 320, message = "Contact value must not exceed 320 characters")
        String contactValue,
    Boolean primary) {}

package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.ProfessionalLinkType;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Ajout d'un lien professionnel externe (`PRO-009`). */
public record UserProfessionalLinkCreateRequest(
    @NotNull ProfessionalLinkType linkType,
    @Size(max = 120) String label,
    @NotBlank @Size(max = 500) String url,
    VisibilityLevel visibility) {}

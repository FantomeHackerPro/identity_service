package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.ProfessionalLinkType;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Size;

/** Modification partielle ou archivage d'un lien professionnel (`PRO-009`, `PRO-014`). */
public record UserProfessionalLinkUpdateRequest(
    ProfessionalLinkType linkType,
    @Size(max = 120) String label,
    @Size(max = 500) String url,
    VisibilityLevel visibility,
    Boolean archived) {}

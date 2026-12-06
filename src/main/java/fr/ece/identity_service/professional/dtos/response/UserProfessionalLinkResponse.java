package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.ProfessionalLinkType;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.util.UUID;

/** Lien professionnel externe (`PRO-009`). */
public record UserProfessionalLinkResponse(
    UUID id,
    ProfessionalLinkType linkType,
    String label,
    String url,
    VisibilityLevel visibility,
    boolean archived,
    Instant createdAt,
    Instant updatedAt) {}

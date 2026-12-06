package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Modification partielle ou archivage d'une certification déclarée par son propriétaire. */
public record CertificationUpdateRequest(
    @Size(max = 160) String name,
    @Size(max = 160) String issuingOrganization,
    @Size(max = 120) String credentialReference,
    LocalDate obtainedAt,
    LocalDate expiresAt,
    VisibilityLevel visibility,
    Boolean archived) {}

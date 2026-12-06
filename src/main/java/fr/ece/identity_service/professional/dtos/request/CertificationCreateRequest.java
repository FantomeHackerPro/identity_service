package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Déclaration d'une certification par le propriétaire (`PRO-005`). Aucun champ de vérification
 * (`verificationStatus`, `verifiedBy`, `proofFileId`) n'est accepté (`PRO-017`).
 */
public record CertificationCreateRequest(
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 160) String issuingOrganization,
    @Size(max = 120) String credentialReference,
    @NotNull LocalDate obtainedAt,
    LocalDate expiresAt,
    VisibilityLevel visibility) {}

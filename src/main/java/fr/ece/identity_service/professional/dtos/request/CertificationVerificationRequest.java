package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.VerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Décision administrative de vérification d'une certification (`CERTIFICATION_VERIFY`, `PRO-013`).
 */
public record CertificationVerificationRequest(
    @NotNull VerificationStatus verificationStatus, @Size(max = 500) String comment) {}

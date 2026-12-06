package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.VerificationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Certification professionnelle distinguant explicitement l'état déclaré de l'état vérifié
 * (`PRO-006`, `PRO-017`).
 */
public record CertificationResponse(
    UUID id,
    String name,
    String issuingOrganization,
    String credentialReference,
    LocalDate obtainedAt,
    LocalDate expiresAt,
    VerificationStatus verificationStatus,
    boolean verified,
    Instant verifiedAt,
    UUID verifiedBy,
    UUID proofFileId,
    VisibilityLevel visibility,
    boolean archived,
    Instant createdAt,
    Instant updatedAt) {}

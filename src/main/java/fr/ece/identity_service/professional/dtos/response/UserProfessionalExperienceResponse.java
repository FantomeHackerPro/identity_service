package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Expérience professionnelle d'un utilisateur (`PRO-004`). */
public record UserProfessionalExperienceResponse(
    UUID id,
    String employer,
    String jobTitle,
    LocalDate startDate,
    LocalDate endDate,
    boolean currentRole,
    String description,
    String location,
    VisibilityLevel visibility,
    boolean archived,
    Instant createdAt,
    Instant updatedAt) {}

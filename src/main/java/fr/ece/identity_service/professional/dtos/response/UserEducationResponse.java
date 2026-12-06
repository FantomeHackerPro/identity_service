package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.EducationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Diplôme ou formation d'un utilisateur (`PRO-007`). */
public record UserEducationResponse(
    UUID id,
    String institution,
    String degree,
    String fieldOfStudy,
    LocalDate startDate,
    LocalDate endDate,
    EducationStatus status,
    VisibilityLevel visibility,
    boolean archived,
    Instant createdAt,
    Instant updatedAt) {}

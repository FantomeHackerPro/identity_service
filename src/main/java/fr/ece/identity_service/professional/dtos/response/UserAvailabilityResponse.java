package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Période de disponibilité professionnelle (`PRO-011`, `PRO-012`). */
public record UserAvailabilityResponse(
    UUID id,
    AvailabilityStatus status,
    LocalDate startDate,
    LocalDate endDate,
    Integer allocationPercent,
    String note,
    boolean currentEntry,
    VisibilityLevel visibility,
    Instant createdAt,
    Instant updatedAt) {}

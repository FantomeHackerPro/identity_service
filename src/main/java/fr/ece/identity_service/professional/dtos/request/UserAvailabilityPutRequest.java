package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Déclaration ou mise à jour de disponibilité professionnelle (`PUT /availability`, `PRO-011`). */
public record UserAvailabilityPutRequest(
    @NotNull AvailabilityStatus status,
    @NotNull LocalDate startDate,
    LocalDate endDate,
    @Min(0) @Max(100) Integer allocationPercent,
    @Size(max = 500) String note,
    VisibilityLevel visibility) {}

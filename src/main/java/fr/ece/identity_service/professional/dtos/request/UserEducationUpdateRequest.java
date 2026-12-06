package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.EducationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Modification partielle ou archivage d'une formation (`PRO-007`, `PRO-014`). */
public record UserEducationUpdateRequest(
    @Size(max = 160) String institution,
    @Size(max = 160) String degree,
    @Size(max = 160) String fieldOfStudy,
    LocalDate startDate,
    LocalDate endDate,
    EducationStatus status,
    VisibilityLevel visibility,
    Boolean archived) {}

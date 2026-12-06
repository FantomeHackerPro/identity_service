package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.EducationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Création d'un diplôme ou d'une formation (`PRO-007`). */
public record UserEducationCreateRequest(
    @NotBlank @Size(max = 160) String institution,
    @NotBlank @Size(max = 160) String degree,
    @Size(max = 160) String fieldOfStudy,
    @NotNull LocalDate startDate,
    LocalDate endDate,
    @NotNull EducationStatus status,
    VisibilityLevel visibility) {}

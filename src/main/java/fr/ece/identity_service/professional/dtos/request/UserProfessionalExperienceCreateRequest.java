package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Création d'une expérience professionnelle (`PRO-004`). */
public record UserProfessionalExperienceCreateRequest(
    @NotBlank @Size(max = 160) String employer,
    @NotBlank @Size(max = 160) String jobTitle,
    @NotNull LocalDate startDate,
    LocalDate endDate,
    Boolean currentRole,
    @Size(max = 2000) String description,
    @Size(max = 160) String location,
    VisibilityLevel visibility) {}

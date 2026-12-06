package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Modification partielle ou archivage d'une expérience professionnelle (`PRO-004`, `PRO-014`). */
public record UserProfessionalExperienceUpdateRequest(
    @Size(max = 160) String employer,
    @Size(max = 160) String jobTitle,
    LocalDate startDate,
    LocalDate endDate,
    Boolean currentRole,
    @Size(max = 2000) String description,
    @Size(max = 160) String location,
    VisibilityLevel visibility,
    Boolean archived) {}

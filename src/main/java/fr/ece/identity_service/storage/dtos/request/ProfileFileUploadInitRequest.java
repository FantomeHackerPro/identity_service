package fr.ece.identity_service.storage.dtos.request;

import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Requête d'initialisation d'un dépôt de fichier (`POST /api/v1/profile-files/uploads`). */
public record ProfileFileUploadInitRequest(
    @NotNull ProfileFileCategory category,
    @NotBlank @Size(max = 255) String fileName,
    @NotBlank @Size(max = 120) String contentType,
    @NotNull @Positive Long sizeBytes,
    VisibilityLevel visibility) {}

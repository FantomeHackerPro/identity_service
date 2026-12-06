package fr.ece.identity_service.storage.services;

import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.storage.dtos.request.ProfileFileCompleteRequest;
import fr.ece.identity_service.storage.dtos.request.ProfileFileUploadInitRequest;
import fr.ece.identity_service.storage.dtos.response.ProfileFileDownloadResponse;
import fr.ece.identity_service.storage.dtos.response.ProfileFileResponse;
import fr.ece.identity_service.storage.dtos.response.ProfileFileUploadInitResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Contrat métier du module {@code storage} (`STO-001`..`STO-015`). */
public interface ProfileFileService {

  ProfileFileUploadInitResponse initiateUpload(
      String keycloakSubject,
      ProfileFileUploadInitRequest request,
      String idempotencyKeyHeader,
      String correlationId);

  ProfileFileResponse completeUpload(
      String keycloakSubject,
      UUID fileId,
      ProfileFileCompleteRequest request,
      String correlationId);

  PageResponse<ProfileFileResponse> listMyFiles(
      String keycloakSubject, ProfileFileCategory category, int page, int size);

  ProfileFileResponse getMyFile(String keycloakSubject, UUID fileId);

  ProfileFileDownloadResponse generateMyDownloadUrl(
      String keycloakSubject, UUID fileId, String correlationId);

  void deleteMyFile(String keycloakSubject, UUID fileId, String correlationId);

  CertificationResponse attachMyFileToCertification(
      String keycloakSubject, UUID fileId, UUID certificationId, String correlationId);

  PageResponse<ProfileFileResponse> listUserFilesForAdmin(
      UUID targetUserId,
      ProfileFileCategory category,
      int page,
      int size,
      String actorSubject,
      String correlationId);

  ProfileFileDownloadResponse generateUserDownloadUrlForAdmin(
      UUID targetUserId, UUID fileId, String actorSubject, String correlationId);

  void deleteUserFileForAdmin(
      UUID targetUserId, UUID fileId, String actorSubject, String correlationId);

  /** Expire les uploads {@code INITIATED} dépassés (`STO-010`). */
  int expireAbandonedUploads();

  /** Lecture batch des fichiers disponibles pour composition future (`I11 directory`). */
  Map<UUID, List<ProfileFileResponse>> getAvailableFilesBatch(Collection<UUID> userIdentityIds);
}

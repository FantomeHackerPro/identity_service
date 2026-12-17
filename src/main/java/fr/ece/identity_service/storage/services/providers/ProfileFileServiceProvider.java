package fr.ece.identity_service.storage.services.providers;

import fr.ece.identity_service.account.services.AccountOperationService;
import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.idempotency.IdempotencySupport;
import fr.ece.identity_service.configs.properties.AspenStorageProperties;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.integration.objectstorage.dtos.request.PresignedUploadRequest;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedDownloadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedUploadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.StoredObjectMetadata;
import fr.ece.identity_service.integration.objectstorage.services.ObjectStorageService;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.professional.services.ProfessionalService;
import fr.ece.identity_service.storage.dtos.request.ProfileFileCompleteRequest;
import fr.ece.identity_service.storage.dtos.request.ProfileFileUploadInitRequest;
import fr.ece.identity_service.storage.dtos.response.ProfileFileDownloadResponse;
import fr.ece.identity_service.storage.dtos.response.ProfileFileResponse;
import fr.ece.identity_service.storage.dtos.response.ProfileFileUploadInitResponse;
import fr.ece.identity_service.storage.entities.ProfileFile;
import fr.ece.identity_service.storage.mapper.ProfileFileMapper;
import fr.ece.identity_service.storage.repository.ProfileFileRepository;
import fr.ece.identity_service.storage.services.ProfileFileService;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Implémentation métier du module {@code storage} : aucun binaire en PostgreSQL, aucune requête
 * HTTP Object Storage dans une transaction SQL, assainissement strict des noms de fichiers et
 * non-exposition d'{@code objectKey}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileFileServiceProvider implements ProfileFileService {

  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int MAX_PAGE_SIZE = 100;

  private final UserIdentityService userIdentityService;
  private final ProfileFileRepository profileFileRepository;
  private final ProfileFileMapper profileFileMapper;
  private final ObjectStorageService objectStorageService;
  private final AccountOperationService accountOperationService;
  private final ProfessionalService professionalService;
  private final AuditService auditService;
  private final AspenStorageProperties storageProperties;
  private final TransactionTemplate transactionTemplate;
  private final MeterRegistry meterRegistry;
  private final Clock clock;

  @Override
  public ProfileFileUploadInitResponse initiateUpload(
      String keycloakSubject,
      ProfileFileUploadInitRequest request,
      String idempotencyKeyHeader,
      String correlationId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    String sanitizedFileName = sanitizeFileName(request.fileName());
    String normalizedContentType = request.contentType().strip().toLowerCase(Locale.ROOT);
    validateUploadRules(
        request.category(), sanitizedFileName, normalizedContentType, request.sizeBytes());

    String requestHash =
        computeInitRequestHash(
            identity.id(),
            request.category(),
            sanitizedFileName,
            normalizedContentType,
            request.sizeBytes());
    String cleanIdempotencyKey = resolveOptionalIdempotencyKey(idempotencyKeyHeader);

    if (cleanIdempotencyKey != null) {
      Optional<ProfileFile> existingOpt =
          profileFileRepository.findByIdempotencyKey(cleanIdempotencyKey);
      if (existingOpt.isPresent()) {
        return handleIdempotentInitReplay(existingOpt.get(), identity.id(), requestHash);
      }
    }

    Instant now = Instant.now(clock);
    Instant expiresAt = now.plus(storageProperties.uploadUrlTtl());
    String objectKey = buildObjectKey(identity.id(), request.category(), sanitizedFileName);

    // ASP-ID-INC-09-002 : modification locale (ProfileFile) et intention de synchronisation
    // (account_operation) sont persistées dans LA MÊME transaction — commit atomique ou rien.
    // L'appel distant (presigned URL) n'intervient qu'après commit (ASP-ID-INC-09-003).
    AtomicReference<UUID> operationIdRef = new AtomicReference<>();
    ProfileFile initiated =
        transactionTemplate.execute(
            status -> {
              ProfileFile saved =
                  profileFileRepository.save(
                      ProfileFile.builder()
                          .userIdentityId(identity.id())
                          .category(request.category())
                          .originalFileName(sanitizedFileName)
                          .objectKey(objectKey)
                          .contentType(normalizedContentType)
                          .sizeBytes(request.sizeBytes())
                          .status(ProfileFileStatus.INITIATED)
                          .visibility(
                              request.visibility() != null
                                  ? request.visibility()
                                  : VisibilityLevel.PRIVATE)
                          .idempotencyKey(cleanIdempotencyKey)
                          .requestHash(requestHash)
                          .expiresAt(expiresAt)
                          .createdAt(now)
                          .updatedAt(now)
                          .build());
              operationIdRef.set(
                  accountOperationService.startExternalOperation(
                      identity.id(),
                      OperationType.FILE_UPLOAD_INIT,
                      TargetSystem.OBJECT_STORAGE,
                      cleanIdempotencyKey != null
                          ? cleanIdempotencyKey
                          : "file-init:" + saved.getId(),
                      requestHash,
                      correlationId));
              return saved;
            });

    UUID operationId = operationIdRef.get();

    PresignedUploadResponse presigned;
    try {
      presigned =
          objectStorageService.createPresignedUpload(
              new PresignedUploadRequest(
                  objectKey,
                  normalizedContentType,
                  storageProperties.maxSizeForCategory(request.category().name()),
                  storageProperties.uploadUrlTtl().toSeconds()));
    } catch (ApiException ex) {
      Instant failNow = Instant.now(clock);
      // Résultat d'échec persisté atomiquement : opération FAILED + fichier FAILED, même commit.
      transactionTemplate.execute(
          status -> {
            accountOperationService.failExternalOperation(
                operationId, ex.getErrorCode().name(), ex.getMessage(), true);
            markFileStatus(initiated.getId(), ProfileFileStatus.FAILED, failNow);
            return null;
          });
      auditService.recordFailure(
          new AuditRecordCommand(
              keycloakSubject,
              AuditActorType.USER,
              "FILE_UPLOAD_INITIATED",
              "PROFILE_FILE",
              initiated.getId().toString(),
              "Object storage unavailable during upload initialization",
              null,
              Map.of(
                  "fileId",
                  initiated.getId().toString(),
                  "fileCategory",
                  initiated.getCategory().name(),
                  "fileStatus",
                  ProfileFileStatus.FAILED.name(),
                  "errorCode",
                  ex.getErrorCode().name()),
              correlationId));
      meterRegistry.counter("aspen.storage.uploads", "outcome", "init_failed").increment();
      throw ex;
    }

    accountOperationService.completeExternalOperation(operationId);
    auditService.recordSuccess(
        new AuditRecordCommand(
            keycloakSubject,
            AuditActorType.USER,
            "FILE_UPLOAD_INITIATED",
            "PROFILE_FILE",
            initiated.getId().toString(),
            "Profile file upload initiated",
            null,
            Map.of(
                "fileId",
                initiated.getId().toString(),
                "fileCategory",
                initiated.getCategory().name(),
                "contentType",
                initiated.getContentType(),
                "sizeBytes",
                initiated.getSizeBytes(),
                "fileStatus",
                initiated.getStatus().name()),
            correlationId));
    meterRegistry.counter("aspen.storage.uploads", "outcome", "initiated").increment();

    return new ProfileFileUploadInitResponse(
        profileFileMapper.toResponse(initiated),
        presigned.uploadUrl(),
        presigned.expiresAt() != null ? presigned.expiresAt() : expiresAt,
        presigned.requiredHeaders() != null ? presigned.requiredHeaders() : Map.of());
  }

  @Override
  public ProfileFileResponse completeUpload(
      String keycloakSubject,
      UUID fileId,
      ProfileFileCompleteRequest request,
      String correlationId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, identity.id())
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));

    if (file.getStatus() == ProfileFileStatus.AVAILABLE) {
      return profileFileMapper.toResponse(file);
    }
    if (file.getStatus() != ProfileFileStatus.INITIATED
        && file.getStatus() != ProfileFileStatus.UPLOADED) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "File cannot be completed from status: " + file.getStatus());
    }
    Instant now = Instant.now(clock);
    if (file.getExpiresAt() != null && file.getExpiresAt().isBefore(now)) {
      markFileStatus(file.getId(), ProfileFileStatus.FAILED, now);
      throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION, "Upload window has expired");
    }

    StoredObjectMetadata metadata = objectStorageService.inspectUploadedObject(file.getObjectKey());
    if (!metadata.objectExists()) {
      markFileStatus(file.getId(), ProfileFileStatus.FAILED, Instant.now(clock));
      auditService.recordFailure(
          new AuditRecordCommand(
              keycloakSubject,
              AuditActorType.USER,
              "FILE_UPLOAD_COMPLETED",
              "PROFILE_FILE",
              file.getId().toString(),
              "Uploaded object missing in Object Storage",
              null,
              Map.of(
                  "fileId", file.getId().toString(), "fileStatus", ProfileFileStatus.FAILED.name()),
              correlationId));
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "File object was not found in Object Storage");
    }

    String detectedMime =
        metadata.detectedContentType() != null
            ? metadata.detectedContentType().strip().toLowerCase(Locale.ROOT)
            : "";
    long actualSize = metadata.sizeBytes() != null ? metadata.sizeBytes() : -1L;
    long maxAllowedSize = storageProperties.maxSizeForCategory(file.getCategory().name());
    List<String> allowedMimes =
        storageProperties.allowedMimesForCategory(file.getCategory().name());

    if (actualSize <= 0 || actualSize > maxAllowedSize || !allowedMimes.contains(detectedMime)) {
      markFileStatus(file.getId(), ProfileFileStatus.REJECTED, Instant.now(clock));
      auditService.recordFailure(
          new AuditRecordCommand(
              keycloakSubject,
              AuditActorType.USER,
              "FILE_UPLOAD_COMPLETED",
              "PROFILE_FILE",
              file.getId().toString(),
              "Uploaded object failed content type or size validation",
              null,
              Map.of(
                  "fileId",
                  file.getId().toString(),
                  "fileStatus",
                  ProfileFileStatus.REJECTED.name()),
              correlationId));
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "Uploaded object failed MIME type or size policy validation");
    }

    String expectedChecksum =
        request != null && request.expectedChecksum() != null
            ? request.expectedChecksum().strip()
            : null;
    if (expectedChecksum != null
        && !expectedChecksum.isBlank()
        && (metadata.checksum() == null
            || !expectedChecksum.equalsIgnoreCase(metadata.checksum().strip()))) {
      markFileStatus(file.getId(), ProfileFileStatus.REJECTED, Instant.now(clock));
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "Uploaded object checksum does not match expected checksum");
    }

    Instant completionTime = Instant.now(clock);
    ProfileFile saved =
        transactionTemplate.execute(
            status -> {
              ProfileFile current =
                  profileFileRepository
                      .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, identity.id())
                      .orElseThrow(
                          () ->
                              new ApiException(
                                  ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
              current.setContentType(detectedMime);
              current.setSizeBytes(actualSize);
              current.setChecksum(metadata.checksum());
              current.setStatus(ProfileFileStatus.AVAILABLE);
              current.setUpdatedAt(completionTime);
              return profileFileRepository.save(current);
            });

    auditService.recordSuccess(
        new AuditRecordCommand(
            keycloakSubject,
            AuditActorType.USER,
            "FILE_UPLOAD_COMPLETED",
            "PROFILE_FILE",
            saved.getId().toString(),
            "Profile file verified and marked AVAILABLE",
            null,
            Map.of(
                "fileId",
                saved.getId().toString(),
                "fileCategory",
                saved.getCategory().name(),
                "contentType",
                saved.getContentType(),
                "sizeBytes",
                saved.getSizeBytes(),
                "fileStatus",
                saved.getStatus().name()),
            correlationId));
    meterRegistry.counter("aspen.storage.uploads", "outcome", "available").increment();
    return profileFileMapper.toResponse(saved);
  }

  @Override
  public PageResponse<ProfileFileResponse> listMyFiles(
      String keycloakSubject, ProfileFileCategory category, int page, int size) {
    UUID identityId =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject).id();
    return findFilesPage(identityId, category, page, size);
  }

  @Override
  public ProfileFileResponse getMyFile(String keycloakSubject, UUID fileId) {
    UUID identityId =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject).id();
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, identityId)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
    return profileFileMapper.toResponse(file);
  }

  @Override
  public ProfileFileDownloadResponse generateMyDownloadUrl(
      String keycloakSubject, UUID fileId, String correlationId) {
    UUID identityId =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject).id();
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, identityId)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
    return issuePresignedDownload(file, keycloakSubject, "FILE_DOWNLOAD_REQUESTED", correlationId);
  }

  @Override
  public void deleteMyFile(String keycloakSubject, UUID fileId, String correlationId) {
    UUID identityId =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject).id();
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, identityId)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
    performDeletion(file, keycloakSubject, "FILE_DELETED", correlationId);
  }

  @Override
  public CertificationResponse attachMyFileToCertification(
      String keycloakSubject, UUID fileId, UUID certificationId, String correlationId) {
    UUID identityId =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject).id();
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, identityId)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
    if (file.getStatus() != ProfileFileStatus.AVAILABLE) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Only AVAILABLE files can be attached as certification proof");
    }
    if (file.getCategory() != ProfileFileCategory.CERTIFICATION_PROOF) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "Attached file must have category CERTIFICATION_PROOF");
    }
    return professionalService.attachProofFile(
        identityId, certificationId, file.getId(), correlationId);
  }

  @Override
  public PageResponse<ProfileFileResponse> listUserFilesForAdmin(
      UUID targetUserId,
      ProfileFileCategory category,
      int page,
      int size,
      String actorSubject,
      String correlationId) {
    userIdentityService.getAccountViewById(targetUserId);
    auditService.recordSuccess(
        new AuditRecordCommand(
            actorSubject != null ? actorSubject : "SYSTEM",
            AuditActorType.USER,
            "ADMIN_FILE_LIST",
            "USER_IDENTITY",
            targetUserId.toString(),
            "Administrative listing of user profile files",
            null,
            Map.of("targetUserId", targetUserId.toString()),
            correlationId));
    return findFilesPage(targetUserId, category, page, size);
  }

  @Override
  public ProfileFileDownloadResponse generateUserDownloadUrlForAdmin(
      UUID targetUserId, UUID fileId, String actorSubject, String correlationId) {
    userIdentityService.getAccountViewById(targetUserId);
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, targetUserId)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
    return issuePresignedDownload(
        file,
        actorSubject != null ? actorSubject : "SYSTEM",
        "ADMIN_FILE_DOWNLOAD_REQUESTED",
        correlationId);
  }

  @Override
  public void deleteUserFileForAdmin(
      UUID targetUserId, UUID fileId, String actorSubject, String correlationId) {
    userIdentityService.getAccountViewById(targetUserId);
    ProfileFile file =
        profileFileRepository
            .findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, targetUserId)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
    performDeletion(
        file, actorSubject != null ? actorSubject : "SYSTEM", "ADMIN_FILE_DELETED", correlationId);
  }

  @Override
  public int expireAbandonedUploads() {
    Instant now = Instant.now(clock);
    List<ProfileFile> expired =
        profileFileRepository.findAllByStatusAndExpiresAtBefore(ProfileFileStatus.INITIATED, now);
    if (expired.isEmpty()) {
      return 0;
    }
    return transactionTemplate.execute(
        status -> {
          int count = 0;
          for (ProfileFile file : expired) {
            if (file.getStatus() == ProfileFileStatus.INITIATED && file.getDeletedAt() == null) {
              file.setStatus(ProfileFileStatus.FAILED);
              file.setDeletedAt(now);
              file.setUpdatedAt(now);
              profileFileRepository.save(file);
              count++;
            }
          }
          return count;
        });
  }

  @Override
  public Map<UUID, List<ProfileFileResponse>> getAvailableFilesBatch(
      Collection<UUID> userIdentityIds) {
    if (userIdentityIds == null || userIdentityIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Set<UUID> ids = new HashSet<>(userIdentityIds);
    Map<UUID, List<ProfileFileResponse>> grouped = new HashMap<>();
    for (ProfileFile file :
        profileFileRepository.findAllByUserIdentityIdInAndDeletedAtIsNull(ids)) {
      if (file.getStatus() == ProfileFileStatus.AVAILABLE) {
        grouped
            .computeIfAbsent(file.getUserIdentityId(), ignored -> new ArrayList<>())
            .add(profileFileMapper.toResponse(file));
      }
    }
    Map<UUID, List<ProfileFileResponse>> result = new LinkedHashMap<>();
    for (UUID id : ids) {
      result.put(id, List.copyOf(grouped.getOrDefault(id, List.of())));
    }
    return result;
  }

  private ProfileFileUploadInitResponse handleIdempotentInitReplay(
      ProfileFile existing, UUID requesterId, String requestHash) {
    if (!existing.getUserIdentityId().equals(requesterId)
        || !requestHash.equals(existing.getRequestHash())) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Idempotency-Key already used with a different upload payload");
    }
    if (existing.getStatus() == ProfileFileStatus.INITIATED) {
      PresignedUploadResponse presigned =
          objectStorageService.createPresignedUpload(
              new PresignedUploadRequest(
                  existing.getObjectKey(),
                  existing.getContentType(),
                  storageProperties.maxSizeForCategory(existing.getCategory().name()),
                  storageProperties.uploadUrlTtl().toSeconds()));
      return new ProfileFileUploadInitResponse(
          profileFileMapper.toResponse(existing),
          presigned.uploadUrl(),
          presigned.expiresAt() != null ? presigned.expiresAt() : existing.getExpiresAt(),
          presigned.requiredHeaders() != null ? presigned.requiredHeaders() : Map.of());
    }
    return new ProfileFileUploadInitResponse(
        profileFileMapper.toResponse(existing), null, existing.getExpiresAt(), Map.of());
  }

  private ProfileFileDownloadResponse issuePresignedDownload(
      ProfileFile file, String actorId, String auditAction, String correlationId) {
    if (file.getStatus() != ProfileFileStatus.AVAILABLE) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "File is not available for download");
    }
    long ttlSeconds = storageProperties.downloadUrlTtl().toSeconds();
    PresignedDownloadResponse presigned =
        objectStorageService.createPresignedDownload(file.getObjectKey(), ttlSeconds);

    auditService.recordSuccess(
        new AuditRecordCommand(
            actorId,
            AuditActorType.USER,
            auditAction,
            "PROFILE_FILE",
            file.getId().toString(),
            "Generated temporary presigned download URL",
            null,
            Map.of(
                "fileId",
                file.getId().toString(),
                "fileCategory",
                file.getCategory().name(),
                "targetUserId",
                file.getUserIdentityId().toString()),
            correlationId));

    return new ProfileFileDownloadResponse(
        file.getId(),
        file.getOriginalFileName(),
        file.getContentType(),
        file.getSizeBytes(),
        presigned.downloadUrl(),
        presigned.expiresAt() != null
            ? presigned.expiresAt()
            : Instant.now(clock).plusSeconds(ttlSeconds));
  }

  private void performDeletion(
      ProfileFile file, String actorId, String auditAction, String correlationId) {
    UUID operationId =
        accountOperationService.startExternalOperation(
            file.getUserIdentityId(),
            OperationType.FILE_DELETE,
            TargetSystem.OBJECT_STORAGE,
            "file-del:" + file.getId() + ":" + UUID.randomUUID(),
            null,
            correlationId);

    if (file.getStatus() != ProfileFileStatus.INITIATED) {
      try {
        objectStorageService.deleteObject(file.getObjectKey());
      } catch (ApiException ex) {
        accountOperationService.failExternalOperation(
            operationId, ex.getErrorCode().name(), ex.getMessage(), true);
        auditService.recordFailure(
            new AuditRecordCommand(
                actorId,
                AuditActorType.USER,
                auditAction,
                "PROFILE_FILE",
                file.getId().toString(),
                "Failed to delete object in Object Storage",
                null,
                Map.of("fileId", file.getId().toString(), "errorCode", ex.getErrorCode().name()),
                correlationId));
        throw ex;
      }
    }

    Instant now = Instant.now(clock);
    // Résultat persisté atomiquement : transition locale DELETED + opération COMPLETED, même
    // commit.
    transactionTemplate.execute(
        status -> {
          ProfileFile current =
              profileFileRepository
                  .findByIdAndDeletedAtIsNull(file.getId())
                  .orElseThrow(
                      () ->
                          new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Profile file not found"));
          current.setStatus(ProfileFileStatus.DELETED);
          current.setDeletedAt(now);
          current.setUpdatedAt(now);
          profileFileRepository.save(current);
          accountOperationService.completeExternalOperation(operationId);
          return null;
        });

    auditService.recordSuccess(
        new AuditRecordCommand(
            actorId,
            AuditActorType.USER,
            auditAction,
            "PROFILE_FILE",
            file.getId().toString(),
            "Profile file deleted from Object Storage and marked DELETED",
            null,
            Map.of(
                "fileId",
                file.getId().toString(),
                "fileStatus",
                ProfileFileStatus.DELETED.name(),
                "targetUserId",
                file.getUserIdentityId().toString()),
            correlationId));
  }

  private void markFileStatus(UUID fileId, ProfileFileStatus status, Instant now) {
    transactionTemplate.executeWithoutResult(
        tx ->
            profileFileRepository
                .findById(fileId)
                .ifPresent(
                    entity -> {
                      entity.setStatus(status);
                      entity.setUpdatedAt(now);
                      profileFileRepository.save(entity);
                    }));
  }

  private PageResponse<ProfileFileResponse> findFilesPage(
      UUID userId, ProfileFileCategory category, int page, int size) {
    int safePage = Math.max(page, 0);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    Pageable pageable =
        PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
    Page<ProfileFile> result =
        category != null
            ? profileFileRepository.findByUserIdentityIdAndCategoryAndDeletedAtIsNull(
                userId, category, pageable)
            : profileFileRepository.findByUserIdentityIdAndDeletedAtIsNull(userId, pageable);
    return PageResponse.from(result.map(profileFileMapper::toResponse));
  }

  private void validateUploadRules(
      ProfileFileCategory category,
      String sanitizedFileName,
      String normalizedContentType,
      long sizeBytes) {
    long maxAllowed = storageProperties.maxSizeForCategory(category.name());
    if (sizeBytes <= 0 || sizeBytes > maxAllowed) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "File size exceeds allowed maximum (" + maxAllowed + " bytes) for category " + category);
    }
    List<String> allowedMimes = storageProperties.allowedMimesForCategory(category.name());
    if (!allowedMimes.contains(normalizedContentType)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "Content-Type not allowed for category " + category + ": " + normalizedContentType);
    }
    String extension = extractExtension(sanitizedFileName);
    List<String> allowedExtensions =
        storageProperties.allowedExtensionsForCategory(category.name());
    if (extension == null || !allowedExtensions.contains(extension)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "File extension not allowed for category " + category);
    }
  }

  private static String sanitizeFileName(String rawFileName) {
    if (rawFileName == null || rawFileName.isBlank()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "File name must not be blank");
    }
    String normalized = rawFileName.replace('\\', '/');
    int lastSlash = normalized.lastIndexOf('/');
    String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
    String cleaned =
        baseName
            .replaceAll("[\\p{Cntrl}]", "")
            .replace("..", "")
            .replaceAll("[^A-Za-z0-9._-]", "_")
            .strip();
    if (cleaned.isEmpty() || cleaned.equals(".")) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid file name");
    }
    return cleaned.length() <= 200 ? cleaned : cleaned.substring(0, 200);
  }

  private static String extractExtension(String fileName) {
    int dotIdx = fileName.lastIndexOf('.');
    if (dotIdx <= 0 || dotIdx == fileName.length() - 1) {
      return null;
    }
    return fileName.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
  }

  private static String buildObjectKey(
      UUID userIdentityId, ProfileFileCategory category, String sanitizedFileName) {
    return "users/"
        + userIdentityId
        + "/"
        + category.name().toLowerCase(Locale.ROOT)
        + "/"
        + UUID.randomUUID()
        + "-"
        + sanitizedFileName;
  }

  private static String resolveOptionalIdempotencyKey(String headerValue) {
    return IdempotencySupport.resolveOptionalKey(headerValue);
  }

  private static String computeInitRequestHash(
      UUID userId,
      ProfileFileCategory category,
      String fileName,
      String contentType,
      long sizeBytes) {
    String canonical =
        String.join(
            "|",
            userId.toString(),
            category.name(),
            fileName,
            contentType,
            Long.toString(sizeBytes));
    return IdempotencySupport.sha256Hex(canonical);
  }
}

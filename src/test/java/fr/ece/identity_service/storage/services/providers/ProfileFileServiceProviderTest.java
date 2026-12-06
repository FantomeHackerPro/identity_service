package fr.ece.identity_service.storage.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.account.services.AccountOperationService;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenStorageProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedUploadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.StoredObjectMetadata;
import fr.ece.identity_service.integration.objectstorage.services.ObjectStorageService;
import fr.ece.identity_service.professional.services.ProfessionalService;
import fr.ece.identity_service.storage.dtos.request.ProfileFileCompleteRequest;
import fr.ece.identity_service.storage.dtos.request.ProfileFileUploadInitRequest;
import fr.ece.identity_service.storage.dtos.response.ProfileFileUploadInitResponse;
import fr.ece.identity_service.storage.entities.ProfileFile;
import fr.ece.identity_service.storage.mapper.ProfileFileMapperImpl;
import fr.ece.identity_service.storage.repository.ProfileFileRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class ProfileFileServiceProviderTest {

  private UserIdentityService userIdentityService;
  private ProfileFileRepository profileFileRepository;
  private ObjectStorageService objectStorageService;
  private AccountOperationService accountOperationService;
  private ProfessionalService professionalService;
  private AuditService auditService;
  private TransactionTemplate transactionTemplate;
  private ProfileFileServiceProvider service;

  private final Instant fixedNow = Instant.parse("2026-12-06T06:30:00Z");

  @BeforeEach
  void setUp() {
    userIdentityService = mock(UserIdentityService.class);
    profileFileRepository = mock(ProfileFileRepository.class);
    objectStorageService = mock(ObjectStorageService.class);
    accountOperationService = mock(AccountOperationService.class);
    professionalService = mock(ProfessionalService.class);
    auditService = mock(AuditService.class);
    transactionTemplate = mock(TransactionTemplate.class);
    when(transactionTemplate.execute(any()))
        .thenAnswer(
            inv -> {
              TransactionCallback<?> callback = inv.getArgument(0);
              return callback.doInTransaction(mock(TransactionStatus.class));
            });

    service =
        new ProfileFileServiceProvider(
            userIdentityService,
            profileFileRepository,
            new ProfileFileMapperImpl(),
            objectStorageService,
            accountOperationService,
            professionalService,
            auditService,
            new AspenStorageProperties(
                Duration.ofMinutes(15), Duration.ofMinutes(5), 10485760, null, null, null),
            transactionTemplate,
            new SimpleMeterRegistry(),
            Clock.fixed(fixedNow, ZoneOffset.UTC));
  }

  @Test
  void shouldRejectDisallowedMimeExtensionsSizesAndTraversalAndSanitizeFileName() {
    UUID userId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-sto-1"))
        .thenReturn(accountView(userId, "kc-sto-1"));

    assertThatThrownBy(
            () ->
                service.initiateUpload(
                    "kc-sto-1",
                    new ProfileFileUploadInitRequest(
                        ProfileFileCategory.AVATAR, "avatar.pdf", "application/pdf", 1024L, null),
                    null,
                    "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.initiateUpload(
                    "kc-sto-1",
                    new ProfileFileUploadInitRequest(
                        ProfileFileCategory.AVATAR, "huge.png", "image/png", 5_000_000L, null),
                    null,
                    "trace-2"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    verifyNoInteractions(objectStorageService, profileFileRepository);

    when(profileFileRepository.save(any()))
        .thenAnswer(
            inv -> {
              ProfileFile pf = inv.getArgument(0);
              pf.setId(UUID.randomUUID());
              return pf;
            });
    when(accountOperationService.startExternalOperation(any(), any(), any(), any(), any(), any()))
        .thenReturn(UUID.randomUUID());
    when(objectStorageService.createPresignedUpload(any()))
        .thenReturn(
            new PresignedUploadResponse(
                "https://storage.local/put", fixedNow.plusSeconds(900), Map.of()));

    ProfileFileUploadInitResponse response =
        service.initiateUpload(
            "kc-sto-1",
            new ProfileFileUploadInitRequest(
                ProfileFileCategory.AVATAR, "../../etc/my photo!.png", "IMAGE/PNG", 2048L, null),
            null,
            "trace-3");

    assertThat(response.file().originalFileName()).isEqualTo("my_photo_.png");
    assertThat(response.file().visibility()).isEqualTo(VisibilityLevel.PRIVATE);
  }

  @Test
  void shouldRejectCompleteUploadWhenObjectInvalidOrMissingAndExpireAbandonedUploads() {
    UUID userId = UUID.randomUUID();
    UUID fileId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-sto-2"))
        .thenReturn(accountView(userId, "kc-sto-2"));

    ProfileFile initiated =
        ProfileFile.builder()
            .id(fileId)
            .userIdentityId(userId)
            .category(ProfileFileCategory.CERTIFICATION_PROOF)
            .originalFileName("cert.pdf")
            .objectKey("users/" + userId + "/certification_proof/cert.pdf")
            .contentType("application/pdf")
            .sizeBytes(1024L)
            .status(ProfileFileStatus.INITIATED)
            .visibility(VisibilityLevel.PRIVATE)
            .expiresAt(fixedNow.plusSeconds(600))
            .createdAt(fixedNow)
            .updatedAt(fixedNow)
            .build();
    when(profileFileRepository.findByIdAndUserIdentityIdAndDeletedAtIsNull(fileId, userId))
        .thenReturn(Optional.of(initiated));
    when(objectStorageService.inspectUploadedObject(initiated.getObjectKey()))
        .thenReturn(
            new StoredObjectMetadata(true, "application/x-msdownload", 1024L, "sha256:abc"));

    assertThatThrownBy(
            () ->
                service.completeUpload(
                    "kc-sto-2", fileId, new ProfileFileCompleteRequest(null), "trace-complete"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    when(profileFileRepository.findAllByStatusAndExpiresAtBefore(
            eq(ProfileFileStatus.INITIATED), any()))
        .thenReturn(List.of(initiated));
    int expiredCount = service.expireAbandonedUploads();
    assertThat(expiredCount).isEqualTo(1);
    assertThat(initiated.getStatus()).isEqualTo(ProfileFileStatus.FAILED);
    assertThat(initiated.getDeletedAt()).isEqualTo(fixedNow);
    verify(profileFileRepository).save(initiated);
  }

  private UserIdentityAccountView accountView(UUID id, String sub) {
    return new UserIdentityAccountView(
        id,
        sub,
        "storage@aspen.dev",
        null,
        true,
        "Sto",
        "Tester",
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        fixedNow,
        fixedNow,
        null);
  }
}

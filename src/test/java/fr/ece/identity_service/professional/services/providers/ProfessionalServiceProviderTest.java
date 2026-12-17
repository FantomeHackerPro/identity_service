package fr.ece.identity_service.professional.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.AvailabilityStatus;
import fr.ece.identity_service.enums.EducationStatus;
import fr.ece.identity_service.enums.ProfessionalLinkType;
import fr.ece.identity_service.enums.VerificationStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.professional.dtos.request.CertificationUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.CertificationVerificationRequest;
import fr.ece.identity_service.professional.dtos.request.UserAvailabilityPutRequest;
import fr.ece.identity_service.professional.dtos.request.UserEducationCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalExperienceCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalLinkCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserSkillAddRequest;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.professional.dtos.response.UserAvailabilityResponse;
import fr.ece.identity_service.professional.entities.Certification;
import fr.ece.identity_service.professional.entities.UserAvailabilityHistory;
import fr.ece.identity_service.professional.mapper.ProfessionalMapperImpl;
import fr.ece.identity_service.professional.repository.CertificationRepository;
import fr.ece.identity_service.professional.repository.LanguageRepository;
import fr.ece.identity_service.professional.repository.SkillRepository;
import fr.ece.identity_service.professional.repository.UserAvailabilityHistoryRepository;
import fr.ece.identity_service.professional.repository.UserEducationRepository;
import fr.ece.identity_service.professional.repository.UserLanguageRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalExperienceRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalLinkRepository;
import fr.ece.identity_service.professional.repository.UserProfessionalProfileRepository;
import fr.ece.identity_service.professional.repository.UserSkillRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProfessionalServiceProviderTest {

  private UserIdentityService userIdentityService;
  private UserProfessionalProfileRepository profileRepository;
  private SkillRepository skillRepository;
  private UserSkillRepository userSkillRepository;
  private UserProfessionalExperienceRepository experienceRepository;
  private CertificationRepository certificationRepository;
  private UserEducationRepository educationRepository;
  private LanguageRepository languageRepository;
  private UserLanguageRepository userLanguageRepository;
  private UserAvailabilityHistoryRepository availabilityRepository;
  private UserProfessionalLinkRepository linkRepository;
  private AuditService auditService;
  private ProfessionalServiceProvider service;

  private final Instant fixedNow = Instant.parse("2026-12-06T05:30:00Z");

  @BeforeEach
  void setUp() {
    userIdentityService = mock(UserIdentityService.class);
    profileRepository = mock(UserProfessionalProfileRepository.class);
    skillRepository = mock(SkillRepository.class);
    userSkillRepository = mock(UserSkillRepository.class);
    experienceRepository = mock(UserProfessionalExperienceRepository.class);
    certificationRepository = mock(CertificationRepository.class);
    educationRepository = mock(UserEducationRepository.class);
    languageRepository = mock(LanguageRepository.class);
    userLanguageRepository = mock(UserLanguageRepository.class);
    availabilityRepository = mock(UserAvailabilityHistoryRepository.class);
    linkRepository = mock(UserProfessionalLinkRepository.class);
    auditService = mock(AuditService.class);

    service =
        new ProfessionalServiceProvider(
            userIdentityService,
            profileRepository,
            skillRepository,
            userSkillRepository,
            experienceRepository,
            certificationRepository,
            educationRepository,
            languageRepository,
            userLanguageRepository,
            availabilityRepository,
            linkRepository,
            new ProfessionalMapperImpl(),
            auditService,
            Clock.fixed(fixedNow, ZoneOffset.UTC));
  }

  @Test
  void shouldRejectInvalidDatesUrlsMissingSkillInputsAndInvalidVerificationTarget() {
    UUID userId = UUID.randomUUID();
    UUID certId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-pro-1"))
        .thenReturn(accountView(userId, "kc-pro-1"));
    when(userIdentityService.getAccountViewById(userId))
        .thenReturn(accountView(userId, "kc-pro-1"));

    assertThatThrownBy(
            () ->
                service.addMyExperience(
                    "kc-pro-1",
                    new UserProfessionalExperienceCreateRequest(
                        "ASPEN",
                        "Engineer",
                        LocalDate.of(2025, 5, 1),
                        LocalDate.of(2024, 1, 1),
                        false,
                        null,
                        null,
                        null),
                    "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.addMyExperience(
                    "kc-pro-1",
                    new UserProfessionalExperienceCreateRequest(
                        "ASPEN",
                        "Engineer",
                        LocalDate.of(2025, 1, 1),
                        LocalDate.of(2026, 1, 1),
                        true,
                        null,
                        null,
                        null),
                    "trace-2"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.addMyEducation(
                    "kc-pro-1",
                    new UserEducationCreateRequest(
                        "ECE",
                        "Master",
                        "Security",
                        LocalDate.of(2025, 9, 1),
                        LocalDate.of(2024, 6, 1),
                        EducationStatus.COMPLETED,
                        null),
                    "trace-3"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.addMyLink(
                    "kc-pro-1",
                    new UserProfessionalLinkCreateRequest(
                        ProfessionalLinkType.PORTFOLIO, "XSS", "javascript:alert(1)", null),
                    "trace-4"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.addMySkill(
                    "kc-pro-1",
                    new UserSkillAddRequest(
                        null,
                        null,
                        null,
                        null,
                        fr.ece.identity_service.enums.SkillLevel.ADVANCED,
                        3,
                        null),
                    "trace-5"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    when(certificationRepository.findByIdAndUserIdentityId(certId, userId))
        .thenReturn(
            Optional.of(
                Certification.builder()
                    .id(certId)
                    .userIdentityId(userId)
                    .name("CKAD")
                    .issuingOrganization("CNCF")
                    .obtainedAt(LocalDate.of(2025, 1, 1))
                    .verificationStatus(VerificationStatus.VERIFIED)
                    .visibility(VisibilityLevel.PRIVATE)
                    .createdAt(fixedNow)
                    .updatedAt(fixedNow)
                    .build()));

    assertThatThrownBy(
            () ->
                service.verifyUserCertification(
                    userId,
                    certId,
                    new CertificationVerificationRequest(VerificationStatus.DECLARED, "revert"),
                    "admin-sub",
                    "trace-6"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);
  }

  @Test
  void shouldResetVerifiedCertificationToDeclaredWhenOwnerEditsCoreFields() {
    UUID userId = UUID.randomUUID();
    UUID certId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-pro-2"))
        .thenReturn(accountView(userId, "kc-pro-2"));

    Certification existing =
        Certification.builder()
            .id(certId)
            .userIdentityId(userId)
            .name("AWS SAA")
            .issuingOrganization("AWS")
            .credentialReference("REF-1")
            .obtainedAt(LocalDate.of(2024, 1, 10))
            .verificationStatus(VerificationStatus.VERIFIED)
            .verifiedAt(fixedNow.minusSeconds(3600))
            .verifiedBy(UUID.randomUUID())
            .visibility(VisibilityLevel.ORGANIZATION)
            .createdAt(fixedNow.minusSeconds(7200))
            .updatedAt(fixedNow.minusSeconds(3600))
            .build();
    when(certificationRepository.findByIdAndUserIdentityId(certId, userId))
        .thenReturn(Optional.of(existing));
    when(certificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    CertificationResponse updated =
        service.updateMyCertification(
            "kc-pro-2",
            certId,
            new CertificationUpdateRequest("AWS SAP", null, "REF-2", null, null, null, null),
            "trace-cert");

    assertThat(updated.verificationStatus()).isEqualTo(VerificationStatus.DECLARED);
    assertThat(updated.verified()).isFalse();
    assertThat(updated.verifiedAt()).isNull();
    assertThat(updated.verifiedBy()).isNull();
  }

  @Test
  void shouldClosePreviousAvailabilityAndDefaultVisibilityToPrivate() {
    UUID userId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-pro-3"))
        .thenReturn(accountView(userId, "kc-pro-3"));

    UserAvailabilityHistory previous =
        UserAvailabilityHistory.builder()
            .id(UUID.randomUUID())
            .userIdentityId(userId)
            .status(AvailabilityStatus.BUSY)
            .startDate(LocalDate.of(2026, 10, 1))
            .currentEntry(true)
            .visibility(VisibilityLevel.PRIVATE)
            .createdAt(fixedNow.minusSeconds(1000))
            .updatedAt(fixedNow.minusSeconds(1000))
            .build();
    when(availabilityRepository.findByUserIdentityIdAndCurrentEntryTrue(userId))
        .thenReturn(Optional.of(previous));
    when(availabilityRepository.save(any()))
        .thenAnswer(
            inv -> {
              UserAvailabilityHistory entity = inv.getArgument(0);
              if (entity.getId() == null) {
                entity.setId(UUID.randomUUID());
              }
              return entity;
            });

    UserAvailabilityResponse response =
        service.putMyAvailability(
            "kc-pro-3",
            new UserAvailabilityPutRequest(
                AvailabilityStatus.AVAILABLE,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 3, 1),
                100,
                "Open to missions",
                null),
            "trace-avail");

    assertThat(previous.isCurrentEntry()).isFalse();
    assertThat(previous.getEndDate()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(response.currentEntry()).isTrue();
    assertThat(response.visibility()).isEqualTo(VisibilityLevel.PRIVATE);
    verify(availabilityRepository).save(previous);
    verify(auditService).recordSuccess(any());
  }

  private UserIdentityAccountView accountView(UUID id, String sub) {
    return new UserIdentityAccountView(
        id,
        sub,
        "pro@aspen.dev",
        "pro",
        null,
        null,
        true,
        "Pro",
        "Tester",
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        fixedNow,
        fixedNow,
        null);
  }
}

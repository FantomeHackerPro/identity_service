package fr.ece.identity_service.directory.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.directory.dtos.request.DirectorySearchCriteria;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserProfileResponse;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.integration.project.dtos.response.ContextMembershipVerifyResponse;
import fr.ece.identity_service.integration.project.services.ProjectMembershipService;
import fr.ece.identity_service.integration.security.services.SecurityDecisionService;
import fr.ece.identity_service.preferences.services.PreferencesService;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalProfileResponse;
import fr.ece.identity_service.professional.services.ProfessionalService;
import fr.ece.identity_service.storage.services.ProfileFileService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DirectoryServiceProviderTest {

  private UserIdentityService userIdentityService;
  private ProfessionalService professionalService;
  private PreferencesService preferencesService;
  private ProfileFileService profileFileService;
  private ProjectMembershipService projectMembershipService;
  private SecurityDecisionService securityDecisionService;
  private AuditService auditService;
  private DirectoryServiceProvider service;

  private final Instant fixedNow = Instant.parse("2026-12-06T22:00:00Z");

  @BeforeEach
  void setUp() {
    userIdentityService = mock(UserIdentityService.class);
    professionalService = mock(ProfessionalService.class);
    preferencesService = mock(PreferencesService.class);
    profileFileService = mock(ProfileFileService.class);
    projectMembershipService = mock(ProjectMembershipService.class);
    securityDecisionService = mock(SecurityDecisionService.class);
    auditService = mock(AuditService.class);

    service =
        new DirectoryServiceProvider(
            userIdentityService,
            professionalService,
            preferencesService,
            profileFileService,
            projectMembershipService,
            securityDecisionService,
            auditService);
  }

  @Test
  void shouldDegradeSafelyWithoutWideningVisibilityWhenPreferencesFails() {
    UUID targetId = UUID.randomUUID();
    UUID orgId = UUID.randomUUID();
    when(userIdentityService.getById(targetId))
        .thenReturn(
            new UserIdentityResponse(
                targetId,
                "secret.email@aspen.dev",
                "alice",
                null,
                true,
                "Alice",
                "Martin",
                "+33600000000",
                null,
                AccountStatus.ACTIVE,
                AccountType.STANDARD,
                fixedNow,
                fixedNow,
                null,
                null,
                null));
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-bob"))
        .thenReturn(Optional.empty());
    when(projectMembershipService.verifyContextMembership("kc-bob", orgId, null, targetId))
        .thenReturn(new ContextMembershipVerifyResponse(true, Set.of(targetId), true, false));
    when(preferencesService.getEffectiveVisibilityMaps(any()))
        .thenThrow(new RuntimeException("Preferences temporary failure"));
    when(professionalService.getProfilesBatch(any()))
        .thenReturn(
            Map.of(
                targetId,
                new UserProfessionalProfileResponse(
                    UUID.randomUUID(),
                    targetId,
                    "Architect",
                    "Hidden bio",
                    10,
                    "Paris",
                    "France",
                    null,
                    VisibilityLevel.ORGANIZATION,
                    null,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    fixedNow,
                    fixedNow)));
    when(profileFileService.getAvailableFilesBatch(any())).thenReturn(Map.of());

    DirectoryUserProfileResponse response =
        service.getUserProfile("kc-bob", targetId, orgId, null, "trace-degraded");

    assertThat(response.partialDueToDependencyDegradation()).isTrue();
    assertThat(response.firstName()).isEqualTo("Alice");
    assertThat(response.email()).isNull();
    assertThat(response.phoneNumber()).isNull();
    assertThat(response.professionalProfile().headline()).isNull();
    assertThat(response.professionalProfile().summary()).isNull();
  }

  @Test
  void shouldRejectShortWildcardQueriesUnauthorizedEmailOrNonMemberContext() {
    assertThatThrownBy(
            () ->
                service.searchUsers(
                    "kc-user",
                    new DirectorySearchCriteria(
                        "ab", null, null, null, null, null, null, null, null, false, 0, 20, null),
                    "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.searchUsers(
                    "kc-user",
                    new DirectorySearchCriteria(
                        "ali*", null, null, null, null, null, null, null, null, false, 0, 20, null),
                    "trace-2"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    when(securityDecisionService.isAuthorized("kc-user", "DIRECTORY_SEARCH_BY_EMAIL", null))
        .thenReturn(false);
    assertThatThrownBy(
            () ->
                service.searchUsers(
                    "kc-user",
                    new DirectorySearchCriteria(
                        null,
                        "alice@aspen.dev",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        false,
                        0,
                        20,
                        null),
                    "trace-3"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PERMISSION_DENIED);

    UUID orgId = UUID.randomUUID();
    when(projectMembershipService.verifyContextMembership("kc-user", orgId, null, null))
        .thenReturn(new ContextMembershipVerifyResponse(false, Set.of(), false, false));
    assertThatThrownBy(
            () ->
                service.searchUsers(
                    "kc-user",
                    new DirectorySearchCriteria(
                        "Alice", null, null, null, null, null, null, orgId, null, false, 0, 20,
                        null),
                    "trace-4"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PERMISSION_DENIED);
  }
}

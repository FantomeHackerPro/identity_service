package fr.ece.identity_service.preferences.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenPreferencesProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import fr.ece.identity_service.integration.notification.services.NotificationPreferenceService;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPatchRequest;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPutRequest;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityRuleRequest;
import fr.ece.identity_service.preferences.dtos.request.UserPreferencesUpdateRequest;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesResponse;
import fr.ece.identity_service.preferences.dtos.response.VisibilityMapResponse;
import fr.ece.identity_service.preferences.entities.UserFieldVisibility;
import fr.ece.identity_service.preferences.mapper.UserFieldVisibilityMapperImpl;
import fr.ece.identity_service.preferences.mapper.UserPreferencesMapperImpl;
import fr.ece.identity_service.preferences.repository.UserFieldVisibilityRepository;
import fr.ece.identity_service.preferences.repository.UserPreferencesRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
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

class PreferencesServiceProviderTest {

  private UserIdentityService userIdentityService;
  private UserPreferencesRepository userPreferencesRepository;
  private UserFieldVisibilityRepository userFieldVisibilityRepository;
  private NotificationPreferenceService notificationPreferenceService;
  private AuditService auditService;
  private TransactionTemplate transactionTemplate;
  private PreferencesServiceProvider service;

  private final Instant fixedNow = Instant.parse("2026-12-06T05:00:00Z");

  @BeforeEach
  void setUp() {
    userIdentityService = mock(UserIdentityService.class);
    userPreferencesRepository = mock(UserPreferencesRepository.class);
    userFieldVisibilityRepository = mock(UserFieldVisibilityRepository.class);
    notificationPreferenceService = mock(NotificationPreferenceService.class);
    auditService = mock(AuditService.class);
    transactionTemplate = mock(TransactionTemplate.class);
    when(transactionTemplate.execute(any()))
        .thenAnswer(
            invocation -> {
              TransactionCallback<?> callback = invocation.getArgument(0);
              return callback.doInTransaction(mock(TransactionStatus.class));
            });

    service =
        new PreferencesServiceProvider(
            userIdentityService,
            userPreferencesRepository,
            userFieldVisibilityRepository,
            new UserPreferencesMapperImpl(),
            new UserFieldVisibilityMapperImpl(),
            notificationPreferenceService,
            auditService,
            new AspenPreferencesProperties("fr", List.of("fr", "en"), List.of("SECURITY_ALERTS")),
            transactionTemplate,
            new SimpleMeterRegistry(),
            Clock.fixed(fixedNow, ZoneOffset.UTC));
  }

  @Test
  void shouldApplyRestrictiveDefaultsAndMandatorySecurityNotificationsWhenAbsent() {
    UUID userId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(accountView(userId, "kc-sub-1"));
    when(userPreferencesRepository.findByUserIdentityId(userId)).thenReturn(Optional.empty());
    when(userFieldVisibilityRepository.findAllByUserIdentityId(userId)).thenReturn(List.of());

    UserPreferencesResponse prefs = service.getMyPreferences("kc-sub-1");
    VisibilityMapResponse visibility = service.getMyVisibility("kc-sub-1");

    assertThat(prefs.userId()).isEqualTo(userId);
    assertThat(prefs.preferredLocale()).isEqualTo("fr");
    assertThat(prefs.notificationSyncStatus()).isEqualTo(NotificationSyncStatus.SKIPPED_DISABLED);
    assertThat(prefs.notificationSettings().get("SECURITY_ALERTS"))
        .containsEntry("EMAIL", true)
        .containsEntry("IN_APP", true);
    assertThat(prefs.notificationSettings().get("PRODUCT_UPDATES"))
        .containsEntry("EMAIL", false)
        .containsEntry("IN_APP", false);

    assertThat(visibility.overallVisibility()).isEqualTo(VisibilityLevel.PRIVATE);
    assertThat(visibility.effectiveRules())
        .hasSize(VisibilityFieldKey.values().length)
        .containsEntry(VisibilityFieldKey.SKILLS, VisibilityLevel.PRIVATE)
        .containsEntry(VisibilityFieldKey.EMAIL, VisibilityLevel.PRIVATE);
    assertThat(visibility.rules()).allMatch(rule -> rule.defaultApplied());
  }

  @Test
  void shouldRejectUnsupportedValuesAndMandatorySecurityDisable() {
    UUID userId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-sub-2"))
        .thenReturn(accountView(userId, "kc-sub-2"));
    when(userPreferencesRepository.findByUserIdentityId(userId)).thenReturn(Optional.empty());

    assertThatThrownBy(
            () ->
                service.updateMyPreferences(
                    "kc-sub-2", new UserPreferencesUpdateRequest("es", null), "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.updateMyPreferences(
                    "kc-sub-2",
                    new UserPreferencesUpdateRequest(
                        null, Map.of("SECURITY_ALERTS", Map.of("EMAIL", false))),
                    "trace-2"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.replaceMyVisibility(
                    "kc-sub-2",
                    new UserFieldVisibilityPutRequest(
                        List.of(
                            new UserFieldVisibilityRuleRequest("SKILLS", "PROJECT"),
                            new UserFieldVisibilityRuleRequest("skills", "ORGANIZATION"))),
                    "trace-3"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                service.patchMyFieldVisibility(
                    "kc-sub-2",
                    "UNKNOWN_KEY",
                    new UserFieldVisibilityPatchRequest("PROJECT"),
                    "trace-4"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);

    verifyNoInteractions(notificationPreferenceService, auditService);
  }

  @Test
  void shouldResolveEffectiveVisibilityMapsInBatch() {
    UUID u1 = UUID.randomUUID();
    UUID u2 = UUID.randomUUID();
    when(userFieldVisibilityRepository.findAllByUserIdentityIdIn(any()))
        .thenReturn(
            List.of(
                UserFieldVisibility.builder()
                    .id(UUID.randomUUID())
                    .userIdentityId(u1)
                    .fieldKey(VisibilityFieldKey.SKILLS)
                    .visibility(VisibilityLevel.ORGANIZATION)
                    .updatedAt(fixedNow)
                    .build()));

    Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>> maps =
        service.getEffectiveVisibilityMaps(List.of(u1, u2));

    assertThat(maps).containsOnlyKeys(u1, u2);
    assertThat(maps.get(u1))
        .containsEntry(VisibilityFieldKey.SKILLS, VisibilityLevel.ORGANIZATION)
        .containsEntry(VisibilityFieldKey.EMAIL, VisibilityLevel.PRIVATE);
    assertThat(maps.get(u2)).containsEntry(VisibilityFieldKey.SKILLS, VisibilityLevel.PRIVATE);
  }

  private UserIdentityAccountView accountView(UUID id, String sub) {
    return new UserIdentityAccountView(
        id,
        sub,
        "user@aspen.dev",
        "user",
        null,
        null,
        true,
        "User",
        "Test",
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        fixedNow,
        fixedNow,
        null);
  }
}

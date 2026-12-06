package fr.ece.identity_service.preferences.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenPreferencesProperties;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.NotificationCategory;
import fr.ece.identity_service.enums.NotificationChannel;
import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.integration.notification.dtos.request.NotificationPreferenceSyncRequest;
import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import fr.ece.identity_service.integration.notification.services.NotificationPreferenceService;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPatchRequest;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPutRequest;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityRuleRequest;
import fr.ece.identity_service.preferences.dtos.request.UserPreferencesUpdateRequest;
import fr.ece.identity_service.preferences.dtos.response.UserFieldVisibilityResponse;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesAdminViewResponse;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesResponse;
import fr.ece.identity_service.preferences.dtos.response.VisibilityMapResponse;
import fr.ece.identity_service.preferences.entities.UserFieldVisibility;
import fr.ece.identity_service.preferences.entities.UserPreferences;
import fr.ece.identity_service.preferences.mapper.UserFieldVisibilityMapper;
import fr.ece.identity_service.preferences.mapper.UserPreferencesMapper;
import fr.ece.identity_service.preferences.repository.UserFieldVisibilityRepository;
import fr.ece.identity_service.preferences.repository.UserPreferencesRepository;
import fr.ece.identity_service.preferences.services.PreferencesService;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Implémentation métier du module {@code preferences} (`PRE-001`..`PRE-014`, `DEC-PRE-01`,
 * `DEC-006`) : valeurs par défaut restrictives à la lecture, blocage serveur des catégories
 * sécurité obligatoires, coordination notification hors transaction SQL et audit des changements
 * sensibles.
 */
@Service
@RequiredArgsConstructor
public class PreferencesServiceProvider implements PreferencesService {

  private final UserIdentityService userIdentityService;
  private final UserPreferencesRepository userPreferencesRepository;
  private final UserFieldVisibilityRepository userFieldVisibilityRepository;
  private final UserPreferencesMapper userPreferencesMapper;
  private final UserFieldVisibilityMapper userFieldVisibilityMapper;
  private final NotificationPreferenceService notificationPreferenceService;
  private final AuditService auditService;
  private final AspenPreferencesProperties preferencesProperties;
  private final TransactionTemplate transactionTemplate;
  private final MeterRegistry meterRegistry;
  private final Clock clock;

  @Override
  public UserPreferencesResponse getMyPreferences(String keycloakSubject) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    return resolveUserPreferences(identity.id(), NotificationSyncStatus.SKIPPED_DISABLED);
  }

  @Override
  public UserPreferencesResponse updateMyPreferences(
      String keycloakSubject, UserPreferencesUpdateRequest request, String correlationId) {
    if (request == null
        || (request.preferredLocale() == null && request.notificationSettings() == null)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "At least one preference field (preferredLocale or notificationSettings) must be provided");
    }

    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    Optional<UserPreferences> existingOpt =
        userPreferencesRepository.findByUserIdentityId(identity.id());

    String previousLocale =
        existingOpt
            .map(UserPreferences::getPreferredLocale)
            .orElse(preferencesProperties.defaultLocale());
    Map<String, Map<String, Boolean>> previousNotifications =
        normalizeStoredNotifications(
            existingOpt.map(UserPreferences::getNotificationSettings).orElse(null));

    String targetLocale =
        request.preferredLocale() != null
            ? validateAndNormalizeLocale(request.preferredLocale())
            : previousLocale;

    Map<String, Map<String, Boolean>> targetNotifications =
        request.notificationSettings() != null
            ? mergeAndValidateNotifications(previousNotifications, request.notificationSettings())
            : previousNotifications;

    NotificationSyncStatus syncStatus =
        notificationPreferenceService.syncPreferences(
            new NotificationPreferenceSyncRequest(
                identity.id(), targetLocale, targetNotifications));

    Instant now = Instant.now(clock);
    UserPreferences saved =
        transactionTemplate.execute(
            status -> {
              UserPreferences entity =
                  userPreferencesRepository
                      .findByUserIdentityId(identity.id())
                      .orElseGet(
                          () ->
                              UserPreferences.builder()
                                  .userIdentityId(identity.id())
                                  .createdAt(now)
                                  .build());
              entity.setPreferredLocale(targetLocale);
              entity.setNotificationSettings(targetNotifications);
              entity.setUpdatedAt(now);
              return userPreferencesRepository.save(entity);
            });

    List<String> updatedFields = new ArrayList<>();
    if (request.preferredLocale() != null) {
      updatedFields.add("preferredLocale");
    }
    if (request.notificationSettings() != null) {
      updatedFields.add("notificationSettings");
    }

    auditService.recordSuccess(
        new AuditRecordCommand(
            keycloakSubject,
            AuditActorType.USER,
            "PREFERENCES_UPDATED",
            "USER_PREFERENCES",
            identity.id().toString(),
            "User updated personal preferences",
            Map.of("preferredLocale", previousLocale),
            Map.of(
                "preferredLocale",
                targetLocale,
                "updatedFields",
                updatedFields,
                "notificationSyncStatus",
                syncStatus.name()),
            correlationId));
    meterRegistry.counter("aspen.preferences.updates", "type", "general").increment();

    return userPreferencesMapper.toResponse(saved, targetNotifications, syncStatus);
  }

  @Override
  public VisibilityMapResponse getMyVisibility(String keycloakSubject) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    return buildVisibilityMapResponse(
        identity.id(), userFieldVisibilityRepository.findAllByUserIdentityId(identity.id()));
  }

  @Override
  public VisibilityMapResponse replaceMyVisibility(
      String keycloakSubject, UserFieldVisibilityPutRequest request, String correlationId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);

    Map<VisibilityFieldKey, VisibilityLevel> requestedRules =
        new EnumMap<>(VisibilityFieldKey.class);
    for (UserFieldVisibilityRuleRequest rule : request.rules()) {
      VisibilityFieldKey key = parseFieldKey(rule.fieldKey());
      VisibilityLevel level = parseVisibilityLevel(rule.visibility());
      if (requestedRules.put(key, level) != null) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR, "Duplicate visibility rule for fieldKey: " + key.name());
      }
    }

    Instant now = Instant.now(clock);
    List<UserFieldVisibility> savedRules =
        transactionTemplate.execute(
            status -> {
              List<UserFieldVisibility> existing =
                  userFieldVisibilityRepository.findAllByUserIdentityId(identity.id());
              Map<VisibilityFieldKey, UserFieldVisibility> existingByKey =
                  new EnumMap<>(VisibilityFieldKey.class);
              List<UserFieldVisibility> toDelete = new ArrayList<>();
              for (UserFieldVisibility rule : existing) {
                if (requestedRules.containsKey(rule.getFieldKey())) {
                  existingByKey.put(rule.getFieldKey(), rule);
                } else {
                  toDelete.add(rule);
                }
              }
              if (!toDelete.isEmpty()) {
                userFieldVisibilityRepository.deleteAllInBatch(toDelete);
              }

              List<UserFieldVisibility> toSave = new ArrayList<>();
              for (Map.Entry<VisibilityFieldKey, VisibilityLevel> entry :
                  requestedRules.entrySet()) {
                UserFieldVisibility entity = existingByKey.get(entry.getKey());
                if (entity == null) {
                  entity =
                      UserFieldVisibility.builder()
                          .userIdentityId(identity.id())
                          .fieldKey(entry.getKey())
                          .build();
                }
                entity.setVisibility(entry.getValue());
                entity.setUpdatedAt(now);
                toSave.add(entity);
              }
              return userFieldVisibilityRepository.saveAll(toSave);
            });

    auditService.recordSuccess(
        new AuditRecordCommand(
            keycloakSubject,
            AuditActorType.USER,
            "VISIBILITY_RULES_REPLACED",
            "USER_FIELD_VISIBILITY",
            identity.id().toString(),
            "User replaced field visibility rules",
            null,
            Map.of(
                "updatedFields",
                requestedRules.keySet().stream().map(Enum::name).sorted().toList()),
            correlationId));
    meterRegistry.counter("aspen.preferences.updates", "type", "visibility").increment();

    return buildVisibilityMapResponse(identity.id(), savedRules);
  }

  @Override
  public UserFieldVisibilityResponse patchMyFieldVisibility(
      String keycloakSubject,
      String rawFieldKey,
      UserFieldVisibilityPatchRequest request,
      String correlationId) {
    VisibilityFieldKey fieldKey = parseFieldKey(rawFieldKey);
    VisibilityLevel targetLevel = parseVisibilityLevel(request.visibility());

    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    VisibilityLevel previousLevel =
        userFieldVisibilityRepository
            .findByUserIdentityIdAndFieldKey(identity.id(), fieldKey)
            .map(UserFieldVisibility::getVisibility)
            .orElse(fieldKey.defaultVisibility());

    Instant now = Instant.now(clock);
    UserFieldVisibility saved =
        transactionTemplate.execute(
            status -> {
              UserFieldVisibility entity =
                  userFieldVisibilityRepository
                      .findByUserIdentityIdAndFieldKey(identity.id(), fieldKey)
                      .orElseGet(
                          () ->
                              UserFieldVisibility.builder()
                                  .userIdentityId(identity.id())
                                  .fieldKey(fieldKey)
                                  .build());
              entity.setVisibility(targetLevel);
              entity.setUpdatedAt(now);
              return userFieldVisibilityRepository.save(entity);
            });

    auditService.recordSuccess(
        new AuditRecordCommand(
            keycloakSubject,
            AuditActorType.USER,
            "VISIBILITY_FIELD_UPDATED",
            "USER_FIELD_VISIBILITY",
            identity.id().toString(),
            "User updated field visibility rule",
            Map.of("fieldKey", fieldKey.name(), "previousVisibility", previousLevel.name()),
            Map.of("fieldKey", fieldKey.name(), "visibility", targetLevel.name()),
            correlationId));
    meterRegistry.counter("aspen.preferences.updates", "type", "visibility").increment();

    return userFieldVisibilityMapper.toResponse(saved);
  }

  @Override
  public UserPreferencesAdminViewResponse getUserPreferencesForAdmin(
      UUID targetUserId, String actorSubject, String correlationId) {
    UserIdentityAccountView target = userIdentityService.getAccountViewById(targetUserId);
    UserPreferencesResponse preferences =
        resolveUserPreferences(target.id(), NotificationSyncStatus.SKIPPED_DISABLED);
    VisibilityMapResponse visibility =
        buildVisibilityMapResponse(
            target.id(), userFieldVisibilityRepository.findAllByUserIdentityId(target.id()));

    auditService.recordSuccess(
        new AuditRecordCommand(
            actorSubject != null ? actorSubject : "SYSTEM",
            AuditActorType.USER,
            "ADMIN_PREFERENCES_READ",
            "USER_PREFERENCES",
            target.id().toString(),
            "Administrative consultation of user preferences and visibility rules",
            null,
            Map.of("targetUserId", target.id().toString()),
            correlationId));

    return new UserPreferencesAdminViewResponse(preferences, visibility);
  }

  @Override
  public Map<VisibilityFieldKey, VisibilityLevel> getEffectiveVisibilityMap(UUID userIdentityId) {
    if (userIdentityId == null) {
      return Collections.emptyMap();
    }
    return buildEffectiveVisibilityMap(
        userFieldVisibilityRepository.findAllByUserIdentityId(userIdentityId));
  }

  @Override
  public Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>> getEffectiveVisibilityMaps(
      Collection<UUID> userIdentityIds) {
    if (userIdentityIds == null || userIdentityIds.isEmpty()) {
      return Collections.emptyMap();
    }
    Set<UUID> distinctIds = new HashSet<>(userIdentityIds);
    Map<UUID, List<UserFieldVisibility>> grouped = new HashMap<>();
    for (UserFieldVisibility rule :
        userFieldVisibilityRepository.findAllByUserIdentityIdIn(distinctIds)) {
      grouped.computeIfAbsent(rule.getUserIdentityId(), ignored -> new ArrayList<>()).add(rule);
    }

    Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>> result = new LinkedHashMap<>();
    for (UUID userId : distinctIds) {
      result.put(userId, buildEffectiveVisibilityMap(grouped.getOrDefault(userId, List.of())));
    }
    return result;
  }

  private UserPreferencesResponse resolveUserPreferences(
      UUID userIdentityId, NotificationSyncStatus syncStatus) {
    Optional<UserPreferences> existing =
        userPreferencesRepository.findByUserIdentityId(userIdentityId);
    if (existing.isEmpty()) {
      return new UserPreferencesResponse(
          null,
          userIdentityId,
          preferencesProperties.defaultLocale(),
          buildDefaultNotificationSettings(),
          syncStatus,
          null,
          null);
    }
    UserPreferences entity = existing.get();
    Map<String, Map<String, Boolean>> normalizedNotifications =
        normalizeStoredNotifications(entity.getNotificationSettings());
    return userPreferencesMapper.toResponse(entity, normalizedNotifications, syncStatus);
  }

  private VisibilityMapResponse buildVisibilityMapResponse(
      UUID userIdentityId, List<UserFieldVisibility> storedRules) {
    Map<VisibilityFieldKey, UserFieldVisibility> storedByKey =
        new EnumMap<>(VisibilityFieldKey.class);
    if (storedRules != null) {
      for (UserFieldVisibility rule : storedRules) {
        storedByKey.put(rule.getFieldKey(), rule);
      }
    }

    Map<VisibilityFieldKey, VisibilityLevel> effective = new EnumMap<>(VisibilityFieldKey.class);
    List<UserFieldVisibilityResponse> rules = new ArrayList<>();
    for (VisibilityFieldKey key : VisibilityFieldKey.values()) {
      UserFieldVisibility stored = storedByKey.get(key);
      if (stored != null) {
        effective.put(key, stored.getVisibility());
        rules.add(userFieldVisibilityMapper.toResponse(stored));
      } else {
        effective.put(key, key.defaultVisibility());
        rules.add(new UserFieldVisibilityResponse(key, key.defaultVisibility(), true, null));
      }
    }

    return new VisibilityMapResponse(
        userIdentityId,
        effective.get(VisibilityFieldKey.PROFILE_OVERALL),
        Collections.unmodifiableMap(effective),
        List.copyOf(rules));
  }

  private Map<VisibilityFieldKey, VisibilityLevel> buildEffectiveVisibilityMap(
      List<UserFieldVisibility> storedRules) {
    Map<VisibilityFieldKey, VisibilityLevel> effective = new EnumMap<>(VisibilityFieldKey.class);
    for (VisibilityFieldKey key : VisibilityFieldKey.values()) {
      effective.put(key, key.defaultVisibility());
    }
    for (UserFieldVisibility rule : storedRules) {
      effective.put(rule.getFieldKey(), rule.getVisibility());
    }
    return Collections.unmodifiableMap(effective);
  }

  private String validateAndNormalizeLocale(String rawLocale) {
    if (rawLocale.isBlank()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Preferred locale must not be blank");
    }
    String normalized = rawLocale.strip().toLowerCase(Locale.ROOT);
    if (!preferencesProperties.supportedLocales().contains(normalized)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "Unsupported preferred locale: " + rawLocale);
    }
    return normalized;
  }

  private Map<String, Map<String, Boolean>> buildDefaultNotificationSettings() {
    Map<String, Map<String, Boolean>> defaults = new LinkedHashMap<>();
    for (NotificationCategory category : NotificationCategory.values()) {
      boolean mandatory = isMandatoryCategory(category);
      Map<String, Boolean> channels = new LinkedHashMap<>();
      for (NotificationChannel channel : NotificationChannel.values()) {
        channels.put(channel.name(), mandatory);
      }
      defaults.put(category.name(), Collections.unmodifiableMap(channels));
    }
    return Collections.unmodifiableMap(defaults);
  }

  private Map<String, Map<String, Boolean>> normalizeStoredNotifications(
      Map<String, Map<String, Boolean>> stored) {
    Map<String, Map<String, Boolean>> normalized = mutableCopyOfDefaults();
    if (stored == null) {
      return freezeSettings(normalized);
    }
    for (Map.Entry<String, Map<String, Boolean>> catEntry : stored.entrySet()) {
      Optional<NotificationCategory> categoryOpt = NotificationCategory.fromKey(catEntry.getKey());
      if (categoryOpt.isEmpty() || catEntry.getValue() == null) {
        continue;
      }
      NotificationCategory category = categoryOpt.get();
      boolean mandatory = isMandatoryCategory(category);
      Map<String, Boolean> targetChannels = normalized.get(category.name());
      for (Map.Entry<String, Boolean> chanEntry : catEntry.getValue().entrySet()) {
        Optional<NotificationChannel> channelOpt = NotificationChannel.fromKey(chanEntry.getKey());
        if (channelOpt.isPresent() && chanEntry.getValue() != null) {
          targetChannels.put(channelOpt.get().name(), mandatory || chanEntry.getValue());
        }
      }
    }
    return freezeSettings(normalized);
  }

  private Map<String, Map<String, Boolean>> mergeAndValidateNotifications(
      Map<String, Map<String, Boolean>> existing, Map<String, Map<String, Boolean>> incoming) {
    Map<String, Map<String, Boolean>> merged = mutableCopyOfDefaults();
    existing.forEach((category, channels) -> merged.get(category).putAll(channels));

    for (Map.Entry<String, Map<String, Boolean>> catEntry : incoming.entrySet()) {
      NotificationCategory category =
          NotificationCategory.fromKey(catEntry.getKey())
              .orElseThrow(
                  () ->
                      new ApiException(
                          ErrorCode.VALIDATION_ERROR,
                          "Unsupported notification category: " + catEntry.getKey()));
      if (catEntry.getValue() == null) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR,
            "Notification channel map must not be null for category: " + category.name());
      }
      boolean mandatory = isMandatoryCategory(category);
      Map<String, Boolean> targetChannels = merged.get(category.name());
      for (Map.Entry<String, Boolean> chanEntry : catEntry.getValue().entrySet()) {
        NotificationChannel channel =
            NotificationChannel.fromKey(chanEntry.getKey())
                .orElseThrow(
                    () ->
                        new ApiException(
                            ErrorCode.VALIDATION_ERROR,
                            "Unsupported notification channel: " + chanEntry.getKey()));
        Boolean enabled = chanEntry.getValue();
        if (enabled == null) {
          throw new ApiException(
              ErrorCode.VALIDATION_ERROR,
              "Notification channel value must not be null for "
                  + category.name()
                  + "."
                  + channel.name());
        }
        if (mandatory && !enabled) {
          throw new ApiException(
              ErrorCode.VALIDATION_ERROR,
              "Mandatory security notification category cannot be disabled: " + category.name());
        }
        targetChannels.put(channel.name(), enabled);
      }
    }

    for (NotificationCategory category : NotificationCategory.values()) {
      if (isMandatoryCategory(category)) {
        Map<String, Boolean> channels = merged.get(category.name());
        for (NotificationChannel channel : NotificationChannel.values()) {
          channels.put(channel.name(), true);
        }
      }
    }
    return freezeSettings(merged);
  }

  private boolean isMandatoryCategory(NotificationCategory category) {
    return category.isMandatory()
        || preferencesProperties.mandatorySecurityCategories().contains(category.name());
  }

  private Map<String, Map<String, Boolean>> mutableCopyOfDefaults() {
    Map<String, Map<String, Boolean>> copy = new LinkedHashMap<>();
    for (NotificationCategory category : NotificationCategory.values()) {
      boolean mandatory = isMandatoryCategory(category);
      Map<String, Boolean> channels = new LinkedHashMap<>();
      for (NotificationChannel channel : NotificationChannel.values()) {
        channels.put(channel.name(), mandatory);
      }
      copy.put(category.name(), channels);
    }
    return copy;
  }

  private static Map<String, Map<String, Boolean>> freezeSettings(
      Map<String, Map<String, Boolean>> mutable) {
    Map<String, Map<String, Boolean>> frozen = new LinkedHashMap<>();
    for (Map.Entry<String, Map<String, Boolean>> entry : mutable.entrySet()) {
      frozen.put(entry.getKey(), Collections.unmodifiableMap(entry.getValue()));
    }
    return Collections.unmodifiableMap(frozen);
  }

  private static VisibilityFieldKey parseFieldKey(String rawKey) {
    return VisibilityFieldKey.fromKey(rawKey)
        .orElseThrow(
            () ->
                new ApiException(
                    ErrorCode.VALIDATION_ERROR, "Unsupported visibility fieldKey: " + rawKey));
  }

  private static VisibilityLevel parseVisibilityLevel(String rawLevel) {
    if (rawLevel == null || rawLevel.isBlank()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Visibility level must not be blank");
    }
    String normalized = rawLevel.strip().toUpperCase(Locale.ROOT);
    try {
      return VisibilityLevel.valueOf(normalized);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "Unsupported visibility level: " + rawLevel);
    }
  }
}

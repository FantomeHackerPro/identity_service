package fr.ece.identity_service.preferences.mapper;

import fr.ece.identity_service.integration.notification.dtos.response.NotificationSyncStatus;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesResponse;
import fr.ece.identity_service.preferences.entities.UserPreferences;
import java.util.Map;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Mapper MapStruct pour {@link UserPreferences}. */
@Mapper(componentModel = "spring")
public interface UserPreferencesMapper {

  @Mapping(target = "userId", source = "entity.userIdentityId")
  @Mapping(target = "notificationSettings", source = "resolvedNotifications")
  @Mapping(target = "notificationSyncStatus", source = "syncStatus")
  UserPreferencesResponse toResponse(
      UserPreferences entity,
      Map<String, Map<String, Boolean>> resolvedNotifications,
      NotificationSyncStatus syncStatus);
}

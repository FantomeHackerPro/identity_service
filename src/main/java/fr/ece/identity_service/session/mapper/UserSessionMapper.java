package fr.ece.identity_service.session.mapper;

import fr.ece.identity_service.session.dtos.response.UserSessionResponse;
import fr.ece.identity_service.session.entities.UserSession;
import java.net.InetAddress;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/** Mapper MapStruct pour {@link UserSession}. */
@Mapper(componentModel = "spring")
public interface UserSessionMapper {

  @Mapping(target = "userId", source = "entity.userIdentityId")
  @Mapping(target = "current", source = "current")
  @Mapping(target = "ipAddress", source = "entity.ipAddress", qualifiedByName = "formatIp")
  UserSessionResponse toResponse(UserSession entity, boolean current);

  default UserSessionResponse toSafeResponse(
      UserSession entity, boolean current, boolean includeIp) {
    UserSessionResponse mapped = toResponse(entity, current);
    if (includeIp) {
      return mapped;
    }
    return new UserSessionResponse(
        mapped.id(),
        mapped.userId(),
        mapped.current(),
        mapped.status(),
        mapped.clientId(),
        null,
        mapped.userAgent(),
        mapped.startedAt(),
        mapped.lastSeenAt(),
        mapped.endedAt());
  }

  @Named("formatIp")
  static String formatIp(InetAddress address) {
    return address != null ? address.getHostAddress() : null;
  }
}

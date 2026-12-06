package fr.ece.identity_service.session.mapper;

import fr.ece.identity_service.session.dtos.response.SessionEventResponse;
import fr.ece.identity_service.session.entities.SessionEvent;
import java.net.InetAddress;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/** Mapper MapStruct pour {@link SessionEvent}. */
@Mapper(componentModel = "spring")
public interface SessionEventMapper {

  @Mapping(target = "userId", source = "userIdentityId")
  @Mapping(target = "ipAddress", source = "ipAddress", qualifiedByName = "formatEventIp")
  SessionEventResponse toResponse(SessionEvent entity);

  default SessionEventResponse toSafeResponse(SessionEvent entity, boolean includeIp) {
    SessionEventResponse mapped = toResponse(entity);
    if (includeIp) {
      return mapped;
    }
    return new SessionEventResponse(
        mapped.id(),
        mapped.sessionId(),
        mapped.userId(),
        mapped.eventType(),
        mapped.result(),
        mapped.source(),
        mapped.actorIdentityId(),
        null,
        mapped.userAgent(),
        mapped.correlationId(),
        mapped.metadata(),
        mapped.occurredAt());
  }

  @Named("formatEventIp")
  static String formatEventIp(InetAddress address) {
    return address != null ? address.getHostAddress() : null;
  }
}

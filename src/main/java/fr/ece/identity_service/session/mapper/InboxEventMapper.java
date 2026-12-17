package fr.ece.identity_service.session.mapper;

import fr.ece.identity_service.session.dtos.response.InboxEventResponse;
import fr.ece.identity_service.session.entities.InboxEvent;
import org.mapstruct.Mapper;

/** Mapper MapStruct pour {@link InboxEvent} (administration {@code ASP-ID-INC-10-016}). */
@Mapper(componentModel = "spring")
public interface InboxEventMapper {

  InboxEventResponse toResponse(InboxEvent entity);
}

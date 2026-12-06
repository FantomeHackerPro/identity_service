package fr.ece.identity_service.identity.mapper;

import fr.ece.identity_service.identity.dtos.response.UserContactResponse;
import fr.ece.identity_service.identity.entities.UserContact;
import org.mapstruct.Mapper;

/** Mapper MapStruct pour les conversions de {@link UserContact}. */
@Mapper(componentModel = "spring")
public interface UserContactMapper {

  UserContactResponse toResponse(UserContact entity);
}

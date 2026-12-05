package fr.ece.security_service.identity.mapper;

import fr.ece.security_service.identity.dtos.response.UserContactResponse;
import fr.ece.security_service.identity.entities.UserContact;
import org.mapstruct.Mapper;

/** Mapper MapStruct pour les conversions de {@link UserContact}. */
@Mapper(componentModel = "spring")
public interface UserContactMapper {

  UserContactResponse toResponse(UserContact entity);
}

package fr.ece.identity_service.preferences.mapper;

import fr.ece.identity_service.preferences.dtos.response.UserFieldVisibilityResponse;
import fr.ece.identity_service.preferences.entities.UserFieldVisibility;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Mapper MapStruct pour {@link UserFieldVisibility}. */
@Mapper(componentModel = "spring")
public interface UserFieldVisibilityMapper {

  @Mapping(target = "defaultApplied", constant = "false")
  UserFieldVisibilityResponse toResponse(UserFieldVisibility entity);
}

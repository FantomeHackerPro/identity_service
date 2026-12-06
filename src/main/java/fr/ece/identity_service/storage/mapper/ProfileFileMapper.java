package fr.ece.identity_service.storage.mapper;

import fr.ece.identity_service.storage.dtos.response.ProfileFileResponse;
import fr.ece.identity_service.storage.entities.ProfileFile;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Mapper MapStruct pour {@link ProfileFile} (n'expose jamais {@code objectKey}). */
@Mapper(componentModel = "spring")
public interface ProfileFileMapper {

  @Mapping(target = "userId", source = "userIdentityId")
  ProfileFileResponse toResponse(ProfileFile entity);
}

package fr.ece.identity_service.identity.mapper;

import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.entities.UserIdentity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Mapper MapStruct pour les conversions entre {@link UserIdentity} et ses DTOs. */
@Mapper(componentModel = "spring")
public interface UserIdentityMapper {

  @Mapping(target = "id", ignore = true)
  @Mapping(target = "keycloakUserId", ignore = true)
  @Mapping(target = "username", ignore = true)
  @Mapping(target = "pendingEmail", ignore = true)
  @Mapping(target = "pendingEmailExpiresAt", ignore = true)
  @Mapping(target = "emailVerified", ignore = true)
  @Mapping(target = "status", ignore = true)
  @Mapping(target = "accountType", ignore = true)
  @Mapping(target = "displayName", ignore = true)
  @Mapping(target = "createdAt", ignore = true)
  @Mapping(target = "updatedAt", ignore = true)
  @Mapping(target = "deletedAt", ignore = true)
  @Mapping(target = "anonymizedAt", ignore = true)
  @Mapping(target = "activationLastSentAt", ignore = true)
  @Mapping(target = "keycloakSyncStatus", ignore = true)
  @Mapping(target = "keycloakProfileSyncedAt", ignore = true)
  @Mapping(target = "version", ignore = true)
  UserIdentity toEntity(UserIdentityCreateRequest request);

  @Mapping(target = "operationId", ignore = true)
  @Mapping(target = "withOperationId", ignore = true)
  UserIdentityResponse toResponse(UserIdentity entity);

  UserIdentityAccountView toAccountView(UserIdentity entity);
}

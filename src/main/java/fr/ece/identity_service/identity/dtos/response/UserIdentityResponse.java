package fr.ece.identity_service.identity.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.KeycloakSyncStatus;
import java.time.Instant;
import java.util.UUID;

/** DTO de réponse public d'une identité ASPEN, sans exposition des champs techniques internes. */
public record UserIdentityResponse(
    UUID id,
    String email,
    String username,
    String pendingEmail,
    boolean emailVerified,
    String firstName,
    String lastName,
    String phoneNumber,
    String displayName,
    AccountStatus status,
    AccountType accountType,
    Instant createdAt,
    Instant updatedAt,
    UUID operationId,
    KeycloakSyncStatus keycloakSyncStatus,
    Instant keycloakProfileSyncedAt) {

  public UserIdentityResponse withOperationId(UUID operationId) {
    return new UserIdentityResponse(
        id,
        email,
        username,
        pendingEmail,
        emailVerified,
        firstName,
        lastName,
        phoneNumber,
        displayName,
        status,
        accountType,
        createdAt,
        updatedAt,
        operationId,
        keycloakSyncStatus,
        keycloakProfileSyncedAt);
  }
}

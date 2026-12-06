package fr.ece.identity_service.identity.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import java.time.Instant;
import java.util.UUID;

/** DTO de réponse public d'une identité ASPEN, sans exposition des champs techniques internes. */
public record UserIdentityResponse(
    UUID id,
    String email,
    String pendingEmail,
    boolean emailVerified,
    String firstName,
    String lastName,
    String phoneNumber,
    AccountStatus status,
    AccountType accountType,
    Instant createdAt,
    Instant updatedAt,
    UUID operationId) {

  public UserIdentityResponse withOperationId(UUID operationId) {
    return new UserIdentityResponse(
        id,
        email,
        pendingEmail,
        emailVerified,
        firstName,
        lastName,
        phoneNumber,
        status,
        accountType,
        createdAt,
        updatedAt,
        operationId);
  }
}

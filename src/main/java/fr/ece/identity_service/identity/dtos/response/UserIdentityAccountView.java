package fr.ece.identity_service.identity.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import java.time.Instant;
import java.util.UUID;

/**
 * Vue interne inter-modules d'une identité (incluant {@code keycloakUserId} et {@code deletedAt}
 * pour le module {@code account}), jamais exposée directement par les contrôleurs REST.
 */
public record UserIdentityAccountView(
    UUID id,
    String keycloakUserId,
    String email,
    String username,
    String pendingEmail,
    Instant pendingEmailExpiresAt,
    boolean emailVerified,
    String firstName,
    String lastName,
    String phoneNumber,
    AccountStatus status,
    AccountType accountType,
    Instant createdAt,
    Instant updatedAt,
    Instant deletedAt) {}

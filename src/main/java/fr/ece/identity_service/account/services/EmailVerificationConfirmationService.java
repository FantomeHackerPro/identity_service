package fr.ece.identity_service.account.services;

import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import java.util.UUID;

/**
 * Contrat de confirmation contrôlée de vérification email auprès de Keycloak (`DEC-OPEN-01`) pour
 * activer un compte {@code PENDING_VERIFICATION} → {@code ACTIVE}.
 */
public interface EmailVerificationConfirmationService {

  UserIdentityResponse confirmEmailVerification(
      UUID identityId, String actorSubject, String correlationId);
}

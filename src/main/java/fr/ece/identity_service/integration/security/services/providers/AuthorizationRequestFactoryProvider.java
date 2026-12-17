package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.enums.ScopeType;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.services.AuthorizationRequestFactory;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Implémentation de {@link AuthorizationRequestFactory} : construit la requête côté serveur et
 * refuse (fail closed) toute demande incohérente avant tout appel réseau.
 */
@Service
public class AuthorizationRequestFactoryProvider implements AuthorizationRequestFactory {

  @Override
  public AuthorizationDecisionRequest create(
      String actorId,
      String action,
      String resourceType,
      String resourceId,
      ScopeType scopeType,
      String scopeId,
      Map<String, String> context) {
    if (isBlank(actorId) || isBlank(action)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "Authorization request requires an actor and an action");
    }
    if (!isScopeCoherent(scopeType, scopeId)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "Incoherent authorization scope: scopeId does not match scopeType");
    }
    return new AuthorizationDecisionRequest(
        actorId, action, resourceType, resourceId, scopeType, scopeId, context);
  }

  private boolean isScopeCoherent(ScopeType scopeType, String scopeId) {
    if (scopeType == null || scopeType == ScopeType.PLATFORM) {
      return isBlank(scopeId);
    }
    return !isBlank(scopeId);
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}

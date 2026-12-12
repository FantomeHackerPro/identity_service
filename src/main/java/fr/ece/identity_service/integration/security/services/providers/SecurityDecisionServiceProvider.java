package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.integration.security.services.ActorIdResolver;
import fr.ece.identity_service.integration.security.services.AuthorizationService;
import fr.ece.identity_service.integration.security.services.SecurityDecisionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/**
 * Façade applicative consommée par {@code @PreAuthorize} (PRD d'intégration §14). Elle résout l'
 * {@code actorId} depuis le JWT validé puis délègue la décision à {@link AuthorizationService}, qui
 * centralise la construction de requête, l'interprétation stricte et le mapping d'erreurs.
 *
 * <p>[HYPOTHÈSE OPEN-01] L'{@code actorId} est résolu via {@link ActorIdResolver} depuis le JWT
 * validé (défaut : claim {@code sub}). Il n'est jamais issu du frontend (SEC-INT-F-004).
 */
@Service("securityDecisionService")
public class SecurityDecisionServiceProvider implements SecurityDecisionService {

  private final AuthorizationService authorizationService;
  private final ActorIdResolver actorIdResolver;

  @Autowired
  public SecurityDecisionServiceProvider(
      AuthorizationService authorizationService, ActorIdResolver actorIdResolver) {
    this.authorizationService = authorizationService;
    this.actorIdResolver = actorIdResolver;
  }

  @Override
  public boolean hasPermission(
      Authentication authentication, String permission, String resourceId) {
    if (authentication == null || !authentication.isAuthenticated()) {
      return false;
    }
    Jwt jwt = authentication.getPrincipal() instanceof Jwt principal ? principal : null;
    String actorId = actorIdResolver.resolve(jwt);
    if (actorId == null || actorId.isBlank()) {
      return false;
    }
    return authorizationService.isPermitted(actorId, permission, resourceId);
  }

  @Override
  public boolean isAuthorized(String actorId, String permission, String resourceId) {
    return authorizationService.isPermitted(actorId, permission, resourceId);
  }
}

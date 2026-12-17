package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.integration.security.services.ActorIdResolver;
import fr.ece.identity_service.integration.security.services.AuthorizationService;
import fr.ece.identity_service.integration.security.services.DecisionContextFactory;
import fr.ece.identity_service.integration.security.services.SecurityDecisionService;
import fr.ece.identity_service.session.services.SessionLivenessService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/**
 * Façade applicative consommée par {@code @PreAuthorize}. Elle résout l'{@code actorId} depuis le
 * JWT validé puis délègue la décision à {@link AuthorizationService}, qui centralise la
 * construction de requête, l'interprétation stricte et le mapping d'erreurs.
 *
 * <p>L'{@code actorId} est résolu via {@link ActorIdResolver} depuis le JWT validé (défaut : claim
 * {@code sub}). Il n'est jamais issu du frontend. Un contexte utilisateur et opérationnel non
 * sensible (fraîcheur du jeton, corrélation) est joint à la décision via {@link
 * DecisionContextFactory} ({@code ASP-ID-INC-04-004}).
 */
@Service("securityDecisionService")
public class SecurityDecisionServiceProvider implements SecurityDecisionService {

  private final AuthorizationService authorizationService;
  private final ActorIdResolver actorIdResolver;
  private final DecisionContextFactory decisionContextFactory;
  private final SessionLivenessService sessionLivenessService;

  @Autowired
  public SecurityDecisionServiceProvider(
      AuthorizationService authorizationService,
      ActorIdResolver actorIdResolver,
      DecisionContextFactory decisionContextFactory,
      SessionLivenessService sessionLivenessService) {
    this.authorizationService = authorizationService;
    this.actorIdResolver = actorIdResolver;
    this.decisionContextFactory = decisionContextFactory;
    this.sessionLivenessService = sessionLivenessService;
  }

  @Override
  public boolean hasPermission(
      Authentication authentication, String permission, String resourceId) {
    if (authentication == null || !authentication.isAuthenticated()) {
      return false;
    }
    Jwt jwt = authentication.getPrincipal() instanceof Jwt principal ? principal : null;
    sessionLivenessService.assertSessionActive(jwt);
    String actorId = actorIdResolver.resolve(jwt);
    if (actorId == null || actorId.isBlank()) {
      return false;
    }
    Map<String, String> context = decisionContextFactory.buildContext(jwt);
    return authorizationService.isPermitted(actorId, permission, resourceId, context);
  }

  @Override
  public boolean isAuthorized(String actorId, String permission, String resourceId) {
    return authorizationService.isPermitted(actorId, permission, resourceId);
  }
}

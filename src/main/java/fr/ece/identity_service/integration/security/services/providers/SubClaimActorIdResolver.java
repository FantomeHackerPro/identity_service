package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.integration.security.services.ActorIdResolver;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Implémentation par défaut de {@link ActorIdResolver} : l'{@code actorId} est le claim {@code sub}
 * du JWT Keycloak validé ([HYPOTHÈSE OPEN-01]).
 */
@Component
public class SubClaimActorIdResolver implements ActorIdResolver {

  @Override
  public String resolve(Jwt jwt) {
    if (jwt == null) {
      return null;
    }
    String subject = jwt.getSubject();
    if (subject == null || subject.isBlank()) {
      return null;
    }
    return subject.trim();
  }
}

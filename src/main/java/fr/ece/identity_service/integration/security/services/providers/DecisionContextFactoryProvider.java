package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.integration.security.services.DecisionContextFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/**
 * Implémentation par défaut de {@link DecisionContextFactory} : assemble un contexte non sensible à
 * partir du JWT validé (fraîcheur : {@code auth_time}/{@code iat} et âge du jeton) et de
 * l'identifiant de corrélation courant.
 *
 * <p>Aucune donnée secrète, aucun jeton brut ni valeur frontale n'est transmise. Le contexte reste
 * strictement additif et optionnel vis-à-vis du contrat Security (champ {@code context} déjà
 * déclaré) : aucun champ du schéma externe n'est modifié.
 */
@Service
public class DecisionContextFactoryProvider implements DecisionContextFactory {

  static final String AUTH_TIME_CLAIM = "auth_time";
  static final String AUTH_TIME = "authTime";
  static final String ISSUED_AT = "tokenIssuedAt";
  static final String AGE_SECONDS = "tokenAgeSeconds";
  static final String CORRELATION_ID = "correlationId";

  private final Clock clock;

  public DecisionContextFactoryProvider() {
    this(Clock.systemUTC());
  }

  DecisionContextFactoryProvider(Clock clock) {
    this.clock = clock;
  }

  @Override
  public Map<String, String> buildContext(Jwt jwt) {
    Map<String, String> context = new LinkedHashMap<>();
    if (jwt != null) {
      Instant authTime = instantClaim(jwt, AUTH_TIME_CLAIM);
      if (authTime != null) {
        context.put(AUTH_TIME, authTime.toString());
      }
      Instant issuedAt = jwt.getIssuedAt();
      if (issuedAt != null) {
        context.put(ISSUED_AT, issuedAt.toString());
        long ageSeconds = Math.max(0L, Duration.between(issuedAt, clock.instant()).getSeconds());
        context.put(AGE_SECONDS, Long.toString(ageSeconds));
      }
    }
    String correlationId = MDC.get(CorrelationIdFilter.MDC_TRACE_ID_KEY);
    if (correlationId != null && !correlationId.isBlank()) {
      context.put(CORRELATION_ID, correlationId.trim());
    }
    return context.isEmpty() ? null : Map.copyOf(context);
  }

  private static Instant instantClaim(Jwt jwt, String name) {
    Object value = jwt.getClaim(name);
    if (value instanceof Instant instant) {
      return instant;
    }
    if (value instanceof Number number) {
      return Instant.ofEpochSecond(number.longValue());
    }
    return null;
  }
}

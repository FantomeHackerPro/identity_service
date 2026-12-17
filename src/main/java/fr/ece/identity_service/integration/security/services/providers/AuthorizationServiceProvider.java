package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.dtos.response.AuthorizationDecisionResponse;
import fr.ece.identity_service.integration.security.services.AuthorizationRequestFactory;
import fr.ece.identity_service.integration.security.services.AuthorizationService;
import fr.ece.identity_service.integration.security.services.SecurityServiceClient;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Implémentation de {@link AuthorizationService} : construit la demande via {@link
 * AuthorizationRequestFactory}, délègue l'appel HTTP à {@link SecurityServiceClient} et applique
 * l'interprétation stricte (seul {@code ALLOW} autorise) et le mapping d'erreurs.
 *
 * <p>Observabilité : chaque décision produit une ligne de log structurée {@code decisionId}/{@code
 * reasonCode}/{@code decision}/{@code action}/{@code resource}/{@code scope}/{@code correlationId}
 * (avec {@code actorId} pseudonymisé) ; les métriques {@code aspen.security.authorization.checks}
 * (latence + ALLOW/DENY/erreurs) et {@code aspen.security.authorization.timeouts} sont alimentées.
 * Aucun token ni secret n'est journalisé.
 */
@Slf4j
@Service
public class AuthorizationServiceProvider implements AuthorizationService {

  static final String DECISION_TIMER = "aspen.security.authorization.checks";
  static final String TIMEOUT_COUNTER = "aspen.security.authorization.timeouts";

  /**
   * Garde anti-récursion ({@code ASP-ID-INC-05-006}) : un appel d'évaluation Security ne doit
   * jamais en déclencher un second sur le même thread (boucle d'évaluation). Une réentrance est
   * refusée en fail closed ({@code false}) sans appel réseau.
   */
  private static final ThreadLocal<Boolean> EVALUATION_IN_PROGRESS = new ThreadLocal<>();

  private final SecurityServiceClient securityServiceClient;
  private final AuthorizationRequestFactory requestFactory;
  private final MeterRegistry meterRegistry;

  @Autowired
  public AuthorizationServiceProvider(
      SecurityServiceClient securityServiceClient,
      AuthorizationRequestFactory requestFactory,
      MeterRegistry meterRegistry) {
    this.securityServiceClient = securityServiceClient;
    this.requestFactory = requestFactory;
    this.meterRegistry = meterRegistry;
  }

  AuthorizationServiceProvider(
      SecurityServiceClient securityServiceClient, AuthorizationRequestFactory requestFactory) {
    this(securityServiceClient, requestFactory, new SimpleMeterRegistry());
  }

  @Override
  public boolean isPermitted(
      String actorId, String action, String resourceId, Map<String, String> context) {
    if (actorId == null || actorId.isBlank() || action == null || action.isBlank()) {
      return false;
    }

    if (EVALUATION_IN_PROGRESS.get() != null) {
      log.warn("Recursive security evaluation rejected for action={} (ASP-ID-INC-05-006)", action);
      return false;
    }
    EVALUATION_IN_PROGRESS.set(Boolean.TRUE);
    try {
      AuthorizationDecisionRequest request =
          requestFactory.platform(actorId, action, resourceId, context);

      Timer.Sample sample = Timer.start(meterRegistry);
      String outcome = "error";
      try {
        AuthorizationDecisionResponse response = securityServiceClient.decide(request);
        boolean allowed = response.isAllowed();
        outcome = allowed ? "allowed" : "denied";
        logDecision(request, response, actorId);
        return allowed;
      } catch (ApiException ex) {
        if (isTimeout(ex)) {
          meterRegistry.counter(TIMEOUT_COUNTER).increment();
        }
        throw ex;
      } finally {
        sample.stop(meterRegistry.timer(DECISION_TIMER, "permission", action, "outcome", outcome));
      }
    } finally {
      EVALUATION_IN_PROGRESS.remove();
    }
  }

  @Override
  public void requirePermission(String actorId, String action, String resourceId) {
    if (!isPermitted(actorId, action, resourceId)) {
      throw new AccessDeniedException("Access denied by Security Service for action=" + action);
    }
  }

  private void logDecision(
      AuthorizationDecisionRequest request,
      AuthorizationDecisionResponse response,
      String actorId) {
    log.info(
        "security.decision action={} resourceType={} resourceId={} scopeType={} scopeId={}"
            + " decision={} decisionId={} reasonCode={} actorIdPseudonym={} correlationId={}",
        request.action(),
        request.resourceType(),
        request.resourceId(),
        request.scopeType(),
        request.scopeId(),
        response.decision(),
        response.decisionId(),
        response.reasonCode(),
        pseudonymize(actorId),
        MDC.get(CorrelationIdFilter.MDC_TRACE_ID_KEY));
  }

  /**
   * Pseudonymise l'{@code actorId} (SHA-256 tronqué) avant journalisation : l'identité brute n'a
   * pas besoin de figurer dans les logs applicatifs.
   */
  private static String pseudonymize(String actorId) {
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256").digest(actorId.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, 8);
    } catch (NoSuchAlgorithmException ex) {
      return "unavailable";
    }
  }

  private static boolean isTimeout(Throwable throwable) {
    for (Throwable current = throwable; current != null; current = current.getCause()) {
      if (current instanceof HttpTimeoutException
          || current instanceof SocketTimeoutException
          || current instanceof TimeoutException) {
        return true;
      }
      if (current.getCause() == current) {
        break;
      }
    }
    return false;
  }
}

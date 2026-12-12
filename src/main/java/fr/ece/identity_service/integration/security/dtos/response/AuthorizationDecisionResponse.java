package fr.ece.identity_service.integration.security.dtos.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fr.ece.identity_service.enums.Decision;
import fr.ece.identity_service.enums.ReasonCode;
import java.time.Instant;

/**
 * Décision d'autorisation renvoyée par Security Service (contrat OpenAPI « ASPEN Security Service
 * API » v1, PRD d'intégration §6.3).
 *
 * <p>Une décision autorise la poursuite uniquement si {@code decision} vaut littéralement {@code
 * ALLOW} ; toute autre valeur ou valeur absente est traitée comme un refus (fail closed).
 */
public record AuthorizationDecisionResponse(
    Decision decision,
    String decisionId,
    ReasonCode reasonCode,
    String policyVersion,
    Instant evaluatedAt,
    String correlationId) {

  /**
   * Vrai uniquement si la décision est explicitement {@link Decision#ALLOW} (fail closed strict).
   */
  @JsonIgnore
  public boolean isAllowed() {
    return decision == Decision.ALLOW;
  }
}

package fr.ece.identity_service.integration.security.dtos.response;

/** Décision d'autorisation renvoyée par Security Service. */
public record AuthorizationDecisionResponse(Boolean allowed, String reason) {
  public boolean isAllowed() {
    return Boolean.TRUE.equals(allowed);
  }
}

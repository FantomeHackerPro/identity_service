package fr.ece.security_service.integration.security.dtos.request;

/** Requête d'évaluation d'autorisation adressée à Security Service. */
public record AuthorizationDecisionRequest(String subject, String permission, String resourceId) {}

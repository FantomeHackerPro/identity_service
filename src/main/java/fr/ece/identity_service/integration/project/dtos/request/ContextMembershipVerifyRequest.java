package fr.ece.identity_service.integration.project.dtos.request;

import java.util.UUID;

/** Requête de vérification d'appartenance contextuelle auprès de PM Service (`DIR-009`). */
public record ContextMembershipVerifyRequest(
    String subject, UUID organizationId, UUID projectId, UUID targetIdentityId) {}

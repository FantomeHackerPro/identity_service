package fr.ece.identity_service.integration.project.dtos.response;

import java.util.Set;
import java.util.UUID;

/** Réponse de vérification d'appartenance contextuelle retournée par PM Service (`DIR-009`). */
public record ContextMembershipVerifyResponse(
    Boolean member,
    Set<UUID> memberIdentityIds,
    Boolean sharedOrganization,
    Boolean sharedProject) {

  public boolean isMember() {
    return Boolean.TRUE.equals(member);
  }
}

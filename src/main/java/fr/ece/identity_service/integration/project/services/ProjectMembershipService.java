package fr.ece.identity_service.integration.project.services;

import fr.ece.identity_service.integration.project.dtos.response.ContextMembershipVerifyResponse;
import java.util.UUID;

/**
 * Interface d'intégration avec Project Management Service (`DEC-OPEN-04`, `DIR-009`). Utilisée en
 * stratégie fail-closed (`503`) pour vérifier l'appartenance aux organisations/projets dans
 * Directory.
 */
public interface ProjectMembershipService {

  /** Vérifie ou associe une identité ASPEN à une organisation gérée par PM Service (post-MVP). */
  void ensureOrganizationMembership(UUID identityId, UUID organizationId);

  /**
   * Vérifie auprès de PM Service l'appartenance du demandeur au contexte {@code organizationId} /
   * {@code projectId} et/ou son périmètre partagé avec {@code targetIdentityId}. Fail-closed
   * (`503`) en cas d'indisponibilité.
   */
  ContextMembershipVerifyResponse verifyContextMembership(
      String requesterSubject, UUID organizationId, UUID projectId, UUID targetIdentityId);
}

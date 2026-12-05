package fr.ece.security_service.integration.project.services;

import java.util.UUID;

/**
 * Interface d'intégration avec Project Management Service (`DEC-OPEN-04`). Au MVP, les
 * appartenances organisationnelles sont gérées séparément par PM Service sans écriture ni appel
 * obligatoire lors de la création d'identité.
 */
public interface ProjectMembershipService {

  /** Vérifie ou associe une identité ASPEN à une organisation gérée par PM Service (post-MVP). */
  void ensureOrganizationMembership(UUID identityId, UUID organizationId);
}

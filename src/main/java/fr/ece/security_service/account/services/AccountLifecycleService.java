package fr.ece.security_service.account.services;

import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;
import java.util.UUID;

/**
 * Contrat métier des transitions administratives de cycle de vie des comptes (`IDM-FR-020..024`).
 */
public interface AccountLifecycleService {

  UserIdentityResponse suspend(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId);

  UserIdentityResponse reactivate(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId);

  UserIdentityResponse disable(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId);

  /**
   * Suppression logique en mode SAFE DELETE (`DEC-CONF-07`) : passage à {@code DELETED} avec
   * horodatage {@code deleted_at}, sans aucune suppression physique en base.
   */
  UserIdentityResponse softDelete(
      UUID identityId,
      String reason,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId);
}

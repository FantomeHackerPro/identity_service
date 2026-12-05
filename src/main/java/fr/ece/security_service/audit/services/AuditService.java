package fr.ece.security_service.audit.services;

import fr.ece.security_service.audit.dtos.request.AuditRecordCommand;

/** Contrat d'audit métier du module {@code audit} (PRD §12, MVP-08). */
public interface AuditService {

  /** Enregistre un audit de succès dans la transaction appelante ({@code REQUIRED}). */
  void recordSuccess(AuditRecordCommand command);

  /**
   * Enregistre un audit d'échec dans une transaction indépendante ({@code REQUIRES_NEW}) afin de
   * survivre au rollback éventuel de l'opération métier.
   */
  void recordFailure(AuditRecordCommand command);
}

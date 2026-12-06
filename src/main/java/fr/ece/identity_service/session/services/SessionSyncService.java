package fr.ece.identity_service.session.services;

/**
 * Contrat de synchronisation, réconciliation et purge du module {@code session}
 * (`SES-008`..`SES-015`, `SES-020`).
 */
public interface SessionSyncService {

  int pollKeycloakEvents();

  int reconcileActiveSessions();

  int purgeExpiredSessionData();
}

package fr.ece.identity_service.session.services;

/** Contrat de synchronisation, réconciliation et purge du module {@code session}. */
public interface SessionSyncService {

  int pollKeycloakEvents();

  int reconcileActiveSessions();

  int purgeExpiredSessionData();
}

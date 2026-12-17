package fr.ece.identity_service.account.services;

import java.util.List;

/**
 * Contrat de republication des permissions d'un sujet vers Keycloak (attribut {@code permissions}
 * consommé par le claim JWT homonyme côté Security Service).
 */
public interface PermissionsSyncService {

  /**
   * Remplace l'ensemble des codes de permission de l'utilisateur identifié par son {@code sub}
   * Keycloak. Une liste vide retire l'attribut.
   */
  void syncPermissions(String keycloakSubject, List<String> permissions);
}

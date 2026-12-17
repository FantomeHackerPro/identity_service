package fr.ece.identity_service.enums;

/**
 * Mode d'authentification des appels sortants interservices émis par Identity Service ({@code
 * ASP-ID-INC-06-001}).
 *
 * <ul>
 *   <li>{@link #USER_BEARER} : propagation du jeton utilisateur courant (preuve utilisateur
 *       vérifiable par le destinataire, distinction acteur/service par {@code sub}/{@code azp}).
 *   <li>{@link #TECHNICAL} : jeton technique dédié {@code client_credentials} émis par Keycloak,
 *       distinct du client d'administration Keycloak.
 * </ul>
 */
public enum ServiceAuthMode {
  USER_BEARER,
  TECHNICAL
}

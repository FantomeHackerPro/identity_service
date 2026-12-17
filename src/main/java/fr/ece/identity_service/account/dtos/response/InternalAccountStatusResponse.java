package fr.ece.identity_service.account.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;

/**
 * Réponse interne du statut applicatif d'un sujet (appelée par le Security Service pour les
 * décisions sensibles). {@code subject} est le {@code sub} Keycloak de l'utilisateur.
 */
public record InternalAccountStatusResponse(String subject, AccountStatus status) {}

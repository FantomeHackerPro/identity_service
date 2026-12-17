package fr.ece.identity_service.keycloak.dtos.request;

import java.util.UUID;

/** Données minimales transmises à Keycloak Admin API pour créer un compte sans mot de passe. */
public record KeycloakCreateUserRequest(
    UUID aspenIdentityId, String username, String email, String firstName, String lastName) {}

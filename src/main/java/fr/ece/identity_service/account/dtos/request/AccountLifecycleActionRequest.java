package fr.ece.identity_service.account.dtos.request;

import jakarta.validation.constraints.Size;

/** Requête optionnelle de motif pour les transitions administratives de cycle de vie. */
public record AccountLifecycleActionRequest(
    @Size(max = 500, message = "Reason must not exceed 500 characters") String reason) {}

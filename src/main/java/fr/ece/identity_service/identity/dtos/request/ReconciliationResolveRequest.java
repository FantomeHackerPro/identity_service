package fr.ece.identity_service.identity.dtos.request;

import fr.ece.identity_service.enums.ReconciliationDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de la décision humaine sur une divergence ({@code ASP-ID-INC-11-008/013}). */
public record ReconciliationResolveRequest(
    @NotNull ReconciliationDecision decision, @Size(max = 500) String note) {}

package fr.ece.identity_service.identity.dtos.request;

import fr.ece.identity_service.enums.ReconciliationRunType;
import jakarta.validation.constraints.NotNull;

/** Corps de déclenchement manuel d'une exécution de réconciliation ({@code 11-002/003}). */
public record ReconciliationTriggerRequest(
    @NotNull ReconciliationRunType runType, java.util.UUID identityId) {}

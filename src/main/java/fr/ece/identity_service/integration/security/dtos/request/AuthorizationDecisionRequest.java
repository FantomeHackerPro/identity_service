package fr.ece.identity_service.integration.security.dtos.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fr.ece.identity_service.enums.ScopeType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Requête d'évaluation d'autorisation adressée à Security Service (contrat OpenAPI « ASPEN Security
 * Service API » v1, PRD d'intégration §6.2).
 *
 * <p>{@code actorId}, {@code action}, {@code resourceType}, {@code resourceId}, {@code scopeType}
 * et {@code scopeId} sont construits côté serveur à partir des données détenues par Identity
 * Service ; ils ne proviennent jamais du frontend (PRD §2, §5). Le champ {@code clientService}
 * n'est jamais ajouté : le service appelant est déduit du JWT côté Security.
 */
public record AuthorizationDecisionRequest(
    @NotBlank @Size(max = 128) String actorId,
    @NotBlank @Size(max = 128) String action,
    @Size(max = 64) String resourceType,
    @Size(max = 128) String resourceId,
    ScopeType scopeType,
    @Size(max = 128) String scopeId,
    Map<String, String> context) {

  /**
   * Règle de cohérence portée par le contrat : {@code scopeId} obligatoire pour ORGANIZATION et
   * PROJECT, interdit pour PLATFORM (PRD d'intégration §6.2).
   */
  @JsonIgnore
  @AssertTrue(message = "scopeId is required for ORGANIZATION/PROJECT and forbidden for PLATFORM")
  public boolean isScopeCoherent() {
    if (scopeType == null || scopeType == ScopeType.PLATFORM) {
      return scopeId == null || scopeId.isBlank();
    }
    return scopeId != null && !scopeId.isBlank();
  }
}

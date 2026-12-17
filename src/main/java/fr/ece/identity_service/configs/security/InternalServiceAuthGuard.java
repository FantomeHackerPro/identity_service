package fr.ece.identity_service.configs.security;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.SecurityProperties;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Garde partagée des endpoints {@code /api/v1/internal/**} ({@code ASP-ID-INC-06-004}, {@code
 * WP-ID-026}) : double barrière — liste blanche de clients de service ({@code
 * aspen.security.internal.allowed-client-ids}, claim {@code azp}/{@code client_id}) puis scopes
 * techniques requis ({@code aspen.security.internal.required-scopes}). Échec ⇒ {@code 403
 * PERMISSION_DENIED} (fail closed).
 */
@Component
@RequiredArgsConstructor
public class InternalServiceAuthGuard {

  private final SecurityProperties securityProperties;

  /** Vérifie que le jeton appartient à un client de service autorisé avec les scopes requis. */
  public void requireAllowedServiceClient(@AuthenticationPrincipal Jwt jwt) {
    String clientId = resolveClientId(jwt);
    List<String> allowed = securityProperties.internal().allowedClientIds();
    if (clientId == null || !allowed.contains(clientId)) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Service client not allowed");
    }
    if (!hasRequiredScopes(jwt, securityProperties.internal().requiredScopes())) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Service client missing required scope");
    }
  }

  private static boolean hasRequiredScopes(Jwt jwt, List<String> requiredScopes) {
    if (requiredScopes.isEmpty() || jwt == null) {
      return requiredScopes.isEmpty();
    }
    Set<String> granted = new HashSet<>();
    String scope = jwt.getClaimAsString("scope");
    if (scope != null && !scope.isBlank()) {
      granted.addAll(List.of(scope.trim().split("\\s+")));
    }
    List<String> scp = jwt.getClaimAsStringList("scp");
    if (scp != null) {
      granted.addAll(scp);
    }
    return granted.containsAll(requiredScopes);
  }

  private static String resolveClientId(Jwt jwt) {
    if (jwt == null) {
      return null;
    }
    String azp = jwt.getClaimAsString("azp");
    if (azp != null && !azp.isBlank()) {
      return azp.strip();
    }
    String clientId = jwt.getClaimAsString("client_id");
    return clientId != null && !clientId.isBlank() ? clientId.strip() : null;
  }
}

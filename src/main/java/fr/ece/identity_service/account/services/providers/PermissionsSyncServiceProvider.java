package fr.ece.identity_service.account.services.providers;

import fr.ece.identity_service.account.services.PermissionsSyncService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Implémentation de {@link PermissionsSyncService} : résout le {@code sub} Keycloak en identité
 * ASPEN puis republie les codes comme attribut utilisateur Keycloak {@code permissions}.
 */
@Service
@RequiredArgsConstructor
public class PermissionsSyncServiceProvider implements PermissionsSyncService {

  static final String PERMISSIONS_ATTRIBUTE = "permissions";

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final MeterRegistry meterRegistry;

  @Override
  public void syncPermissions(String keycloakSubject, List<String> permissions) {
    UserIdentityAccountView identity =
        userIdentityService
            .findAccountViewByKeycloakSubject(keycloakSubject)
            .orElseThrow(
                () ->
                    new ApiException(
                        ErrorCode.IDENTITY_NOT_FOUND, "No ASPEN identity for the given subject"));

    keycloakAdminService.updateUserAttributes(
        identity.keycloakUserId(), Map.of(PERMISSIONS_ATTRIBUTE, permissions));

    meterRegistry
        .counter(
            "aspen.identity.permissions.syncs",
            "outcome",
            permissions.isEmpty() ? "cleared" : "published")
        .increment();
  }
}

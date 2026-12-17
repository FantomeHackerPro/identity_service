package fr.ece.identity_service.account.controllers.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import fr.ece.identity_service.account.dtos.request.PermissionsSyncRequest;
import fr.ece.identity_service.account.services.PermissionsSyncService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.SecurityProperties;
import fr.ece.identity_service.configs.security.InternalServiceAuthGuard;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

/** Tests de la granularité interservices ({@code ASP-ID-INC-06-004}) sur l'endpoint interne. */
class InternalPermissionsRestControllerTest {

  private static final String ALLOWED_CLIENT = "aspen-security-service";
  private static final String REQUIRED_SCOPE = "identity:permissions:write";

  private final PermissionsSyncService permissionsSyncService = mock(PermissionsSyncService.class);

  @Test
  void shouldAcceptAllowedClientWithRequiredScope() {
    InternalPermissionsRestController controller =
        controller(List.of(ALLOWED_CLIENT), List.of(REQUIRED_SCOPE));

    var response =
        controller.syncPermissions(
            serviceToken(ALLOWED_CLIENT, "scope", "openid " + REQUIRED_SCOPE), request());

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    verify(permissionsSyncService).syncPermissions("sub-1", List.of("identity.profile.read"));
  }

  @Test
  void shouldAcceptScpListClaim() {
    InternalPermissionsRestController controller =
        controller(List.of(ALLOWED_CLIENT), List.of(REQUIRED_SCOPE));
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "none")
            .claim("sub", "svc")
            .claim("azp", ALLOWED_CLIENT)
            .claim("scp", List.of(REQUIRED_SCOPE))
            .build();

    var response = controller.syncPermissions(jwt, request());

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
  }

  @Test
  void shouldRejectAllowedClientMissingRequiredScope() {
    InternalPermissionsRestController controller =
        controller(List.of(ALLOWED_CLIENT), List.of(REQUIRED_SCOPE));

    assertThatThrownBy(
            () ->
                controller.syncPermissions(
                    serviceToken(ALLOWED_CLIENT, "scope", "openid profile"), request()))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PERMISSION_DENIED);
    verifyNoInteractions(permissionsSyncService);
  }

  @Test
  void shouldAcceptAllowedClientWhenNoScopeIsRequired() {
    InternalPermissionsRestController controller = controller(List.of(ALLOWED_CLIENT), List.of());

    var response =
        controller.syncPermissions(serviceToken(ALLOWED_CLIENT, "scope", "openid"), request());

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
  }

  @Test
  void shouldRejectUnknownClientEvenWithRequiredScope() {
    InternalPermissionsRestController controller =
        controller(List.of(ALLOWED_CLIENT), List.of(REQUIRED_SCOPE));

    assertThatThrownBy(
            () ->
                controller.syncPermissions(
                    serviceToken("aspen-unknown-service", "scope", REQUIRED_SCOPE), request()))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PERMISSION_DENIED);
  }

  private InternalPermissionsRestController controller(
      List<String> allowedClients, List<String> requiredScopes) {
    SecurityProperties securityProperties =
        new SecurityProperties(
            false,
            null,
            null,
            new SecurityProperties.InternalProperties(allowedClients, requiredScopes));
    return new InternalPermissionsRestController(
        permissionsSyncService, new InternalServiceAuthGuard(securityProperties));
  }

  private static PermissionsSyncRequest request() {
    return new PermissionsSyncRequest("sub-1", List.of("identity.profile.read"));
  }

  private static Jwt serviceToken(String clientId, String scopeClaim, String scopeValue) {
    return Jwt.withTokenValue("token")
        .header("alg", "none")
        .claim("sub", "svc")
        .claim("azp", clientId)
        .claim(scopeClaim, scopeValue)
        .build();
  }
}

package fr.ece.identity_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.account.services.PermissionsSyncService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PermissionsSyncServiceProviderTest {

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;

  private PermissionsSyncService service;
  private SimpleMeterRegistry meterRegistry;

  @BeforeEach
  void setUp() {
    meterRegistry = new SimpleMeterRegistry();
    service =
        new PermissionsSyncServiceProvider(
            userIdentityService, keycloakAdminService, meterRegistry);
  }

  @Test
  void syncPermissionsPublishesAttributeForResolvedIdentity() {
    UUID id = UUID.randomUUID();
    UserIdentityAccountView view =
        new UserIdentityAccountView(
            id,
            "kc-sub-1",
            "a@b.c",
            "abc",
            null,
            null,
            true,
            "A",
            "B",
            null,
            fr.ece.identity_service.enums.AccountStatus.ACTIVE,
            fr.ece.identity_service.enums.AccountType.STANDARD,
            Instant.now(),
            Instant.now(),
            null);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(view));

    service.syncPermissions("kc-sub-1", List.of("security.role.read"));

    ArgumentCaptor<java.util.Map<String, List<String>>> captor =
        ArgumentCaptor.forClass(java.util.Map.class);
    verify(keycloakAdminService).updateUserAttributes(eq("kc-sub-1"), captor.capture());
    assertThat(captor.getValue()).containsEntry("permissions", List.of("security.role.read"));
    assertThat(
            meterRegistry
                .counter("aspen.identity.permissions.syncs", "outcome", "published")
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void syncPermissionsWithEmptyListClearsAttribute() {
    UserIdentityAccountView view =
        new UserIdentityAccountView(
            UUID.randomUUID(),
            "kc-sub-2",
            "a@b.c",
            "abc",
            null,
            null,
            true,
            "A",
            "B",
            null,
            fr.ece.identity_service.enums.AccountStatus.ACTIVE,
            fr.ece.identity_service.enums.AccountType.STANDARD,
            Instant.now(),
            Instant.now(),
            null);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-2"))
        .thenReturn(Optional.of(view));

    service.syncPermissions("kc-sub-2", List.of());

    verify(keycloakAdminService)
        .updateUserAttributes(eq("kc-sub-2"), eq(java.util.Map.of("permissions", List.of())));
    assertThat(
            meterRegistry.counter("aspen.identity.permissions.syncs", "outcome", "cleared").count())
        .isEqualTo(1.0);
  }

  @Test
  void syncPermissionsUnknownSubjectReturnsNotFoundWithoutKeycloakCall() {
    when(userIdentityService.findAccountViewByKeycloakSubject("unknown"))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.syncPermissions("unknown", List.of("x.y")))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.IDENTITY_NOT_FOUND));

    verify(keycloakAdminService, never()).updateUserAttributes(anyString(), any());
  }
}

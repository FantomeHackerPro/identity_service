package fr.ece.identity_service.identity.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.ContactType;
import fr.ece.identity_service.identity.dtos.request.UserContactCreateRequest;
import fr.ece.identity_service.identity.dtos.response.UserContactResponse;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.entities.UserContact;
import fr.ece.identity_service.identity.mapper.UserContactMapper;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.services.UserIdentityService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class UserContactServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T14:00:00Z");

  @Mock private UserContactRepository userContactRepository;
  @Mock private UserIdentityService userIdentityService;

  private UserContactServiceProvider serviceProvider;

  @BeforeEach
  void setUp() {
    UserContactMapper mapper = Mappers.getMapper(UserContactMapper.class);
    serviceProvider =
        new UserContactServiceProvider(
            userContactRepository,
            mapper,
            userIdentityService,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldNormalizeAlternateEmailAndSaveContact() {
    UUID identityId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-1"))
        .thenReturn(activeView(identityId));
    when(userContactRepository.saveAndFlush(any(UserContact.class)))
        .thenAnswer(
            inv -> {
              UserContact c = inv.getArgument(0);
              c.setId(UUID.randomUUID());
              return c;
            });

    UserContactResponse response =
        serviceProvider.addByKeycloakSubject(
            "kc-1",
            new UserContactCreateRequest(
                ContactType.ALTERNATE_EMAIL, "  Backup.Mail@Example.COM  ", false));

    assertThat(response.contactType()).isEqualTo(ContactType.ALTERNATE_EMAIL);
    assertThat(response.contactValue()).isEqualTo("backup.mail@example.com");
    assertThat(response.primary()).isFalse();
  }

  @Test
  void shouldRejectInvalidContactFormatsAndDuplicates() {
    UUID identityId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-1"))
        .thenReturn(activeView(identityId));

    assertThatThrownBy(
            () ->
                serviceProvider.addByKeycloakSubject(
                    "kc-1", new UserContactCreateRequest(ContactType.ALTERNATE_EMAIL, "bad", null)))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));

    assertThatThrownBy(
            () ->
                serviceProvider.addByKeycloakSubject(
                    "kc-1", new UserContactCreateRequest(ContactType.PHONE, "abc", null)))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));

    when(userContactRepository.saveAndFlush(any(UserContact.class)))
        .thenThrow(new DataIntegrityViolationException("duplicate"));

    assertThatThrownBy(
            () ->
                serviceProvider.addByKeycloakSubject(
                    "kc-1",
                    new UserContactCreateRequest(ContactType.PHONE, "+33 6 11 22 33 44", false)))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
  }

  @Test
  void shouldRejectDeletingContactOwnedByAnotherUser() {
    UUID identityId = UUID.randomUUID();
    UUID otherContactId = UUID.randomUUID();
    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-1"))
        .thenReturn(activeView(identityId));
    when(userContactRepository.findByIdAndUserId(otherContactId, identityId))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> serviceProvider.deleteByKeycloakSubject("kc-1", otherContactId))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));

    UUID ownContactId = UUID.randomUUID();
    UserContact ownContact =
        UserContact.builder()
            .id(ownContactId)
            .userId(identityId)
            .contactType(ContactType.PHONE)
            .contactValue("+33611223344")
            .build();
    when(userContactRepository.findByIdAndUserId(ownContactId, identityId))
        .thenReturn(Optional.of(ownContact));

    serviceProvider.deleteByKeycloakSubject("kc-1", ownContactId);
    verify(userContactRepository).delete(ownContact);
  }

  private UserIdentityAccountView activeView(UUID id) {
    return new UserIdentityAccountView(
        id,
        "kc-1",
        "alice@example.com",
        "alice",
        null,
        null,
        true,
        "Alice",
        "Doe",
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        null);
  }
}

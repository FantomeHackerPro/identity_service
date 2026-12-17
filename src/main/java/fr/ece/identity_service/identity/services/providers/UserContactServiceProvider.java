package fr.ece.identity_service.identity.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.identity.ContactNormalizer;
import fr.ece.identity_service.enums.ContactType;
import fr.ece.identity_service.identity.dtos.request.UserContactCreateRequest;
import fr.ece.identity_service.identity.dtos.response.UserContactResponse;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.entities.UserContact;
import fr.ece.identity_service.identity.mapper.UserContactMapper;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.services.UserContactService;
import fr.ece.identity_service.identity.services.UserIdentityService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implémentation métier de gestion des coordonnées complémentaires ({@code user_contact}). Le champ
 * {@code user_identity.phone_number} reste la source unique de vérité pour le téléphone principal.
 */
@Service
@RequiredArgsConstructor
public class UserContactServiceProvider implements UserContactService {

  private final UserContactRepository userContactRepository;
  private final UserContactMapper userContactMapper;
  private final UserIdentityService userIdentityService;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public List<UserContactResponse> listByKeycloakSubject(String keycloakSubject) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    return userContactRepository.findByUserIdOrderByCreatedAtAsc(identity.id()).stream()
        .map(userContactMapper::toResponse)
        .toList();
  }

  @Override
  @Transactional
  public UserContactResponse addByKeycloakSubject(
      String keycloakSubject, UserContactCreateRequest request) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    String normalizedValue =
        normalizeAndValidateValue(request.contactType(), request.contactValue());

    Instant now = Instant.now(clock);
    UserContact contact =
        UserContact.builder()
            .userId(identity.id())
            .contactType(request.contactType())
            .contactValue(normalizedValue)
            .primary(Boolean.TRUE.equals(request.primary()))
            .createdAt(now)
            .updatedAt(now)
            .build();

    try {
      return userContactMapper.toResponse(userContactRepository.saveAndFlush(contact));
    } catch (DataIntegrityViolationException ex) {
      throw new ApiException(ErrorCode.INVALID_STATE_TRANSITION, "Contact already exists", ex);
    }
  }

  @Override
  @Transactional
  public void deleteByKeycloakSubject(String keycloakSubject, UUID contactId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    UserContact contact =
        userContactRepository
            .findByIdAndUserId(contactId, identity.id())
            .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Contact not found"));
    userContactRepository.delete(contact);
  }

  /**
   * Normalise et valide une coordonnée déclarative via {@link ContactNormalizer} ({@code
   * ASP-ID-INC-08-009/011}, {@code LOT-ID-08}) : la valeur stockée est toujours sous forme
   * canonique ; {@code verifiedAt} reste {@code null} tant qu'aucun workflow de vérification ne l'a
   * confirmée (coordonnée déclarative, jamais auto-vérifiée).
   */
  private static String normalizeAndValidateValue(ContactType contactType, String rawValue) {
    String clean = rawValue.strip();
    if (contactType == ContactType.ALTERNATE_EMAIL) {
      String email = ContactNormalizer.normalizeEmail(clean);
      if (!ContactNormalizer.isValidEmail(email)) {
        throw new ApiException(ErrorCode.VALIDATION_ERROR, "Alternate email format is invalid");
      }
      return email;
    }
    if (contactType == ContactType.PHONE) {
      String phone = ContactNormalizer.normalizePhone(clean);
      if (phone == null) {
        throw new ApiException(ErrorCode.VALIDATION_ERROR, "Phone number format is invalid");
      }
      return phone;
    }
    throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported contact type");
  }
}

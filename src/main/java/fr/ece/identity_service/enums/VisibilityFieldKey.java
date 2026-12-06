package fr.ece.identity_service.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * Référentiel extensible des champs et sections soumis aux règles de visibilité (`DEC-PRE-01`,
 * `PRE-003`..`PRE-008`, `PRE-010`). Stocké en chaîne en base afin de permettre l'ajout de clés en
 * I9 (`professional`) sans casser les migrations existantes.
 */
public enum VisibilityFieldKey {
  PROFILE_OVERALL(VisibilityLevel.PRIVATE),
  DISPLAY_NAME(VisibilityLevel.PRIVATE),
  EMAIL(VisibilityLevel.PRIVATE),
  PHONE_NUMBER(VisibilityLevel.PRIVATE),
  CONTACTS(VisibilityLevel.PRIVATE),
  BIO(VisibilityLevel.PRIVATE),
  JOB_TITLE(VisibilityLevel.PRIVATE),
  AVATAR(VisibilityLevel.PRIVATE),
  SKILLS(VisibilityLevel.PRIVATE),
  CERTIFICATIONS(VisibilityLevel.PRIVATE),
  LANGUAGES(VisibilityLevel.PRIVATE),
  EXPERIENCES(VisibilityLevel.PRIVATE),
  EDUCATIONS(VisibilityLevel.PRIVATE),
  LINKS(VisibilityLevel.PRIVATE),
  AVAILABILITY(VisibilityLevel.PRIVATE),
  CITY(VisibilityLevel.PRIVATE),
  COUNTRY(VisibilityLevel.PRIVATE);

  private final VisibilityLevel defaultVisibility;

  VisibilityFieldKey(VisibilityLevel defaultVisibility) {
    this.defaultVisibility = defaultVisibility;
  }

  public VisibilityLevel defaultVisibility() {
    return defaultVisibility;
  }

  public static Optional<VisibilityFieldKey> fromKey(String rawKey) {
    if (rawKey == null || rawKey.isBlank()) {
      return Optional.empty();
    }
    String normalized = rawKey.strip().toUpperCase(java.util.Locale.ROOT);
    return Arrays.stream(values()).filter(key -> key.name().equals(normalized)).findFirst();
  }
}

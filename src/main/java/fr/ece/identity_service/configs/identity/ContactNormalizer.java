package fr.ece.identity_service.configs.identity;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalisation unique des coordonnées utilisateur ({@code ASP-ID-INC-08-004/009/011}, {@code
 * LOT-ID-08}, {@code WP-ID-019}). Source de vérité unique partagée par les providers {@code
 * identity} et {@code user_contact} ; les contraintes CHECK PostgreSQL (migration {@code V16})
 * appliquent les mêmes règles côté base.
 *
 * <p>Règles :
 *
 * <ul>
 *   <li>email : {@code trim} + minuscules (déjà normalisé à l'unicité) ;
 *   <li>téléphone : conserve un éventuel {@code +} initial puis chiffres uniquement, 6 à 15
 *       chiffres ({@code ^\+?[0-9]{6,15}$}) ;
 *   <li>noms/prénoms : {@code trim} + espaces internes consolidés.
 * </ul>
 */
public final class ContactNormalizer {

  private ContactNormalizer() {}

  public static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  public static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9]{6,15}$");
  private static final Pattern NON_DIGIT = Pattern.compile("[^0-9]");
  private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

  /** Email normalisé ({@code trim} + minuscules). {@code null} entrant → {@code null}. */
  public static String normalizeEmail(String raw) {
    if (raw == null) {
      return null;
    }
    return raw.strip().toLowerCase(Locale.ROOT);
  }

  /**
   * Téléphone normalisé : {@code null} ou blanc → {@code null} (effacement accepté en PATCH) ;
   * sinon conserve le {@code +} initial, ne garde que les chiffres et exige le format {@code
   * ^\+?[0-9]{6,15}$}.
   *
   * @throws ApiException {@code VALIDATION_ERROR} si le numéro normalisé est invalide.
   */
  public static String normalizePhone(String raw) {
    if (raw == null) {
      return null;
    }
    String stripped = raw.strip();
    if (stripped.isEmpty()) {
      return null;
    }
    String normalized;
    if (stripped.startsWith("+")) {
      normalized = "+" + NON_DIGIT.matcher(stripped.substring(1)).replaceAll("");
    } else {
      normalized = NON_DIGIT.matcher(stripped).replaceAll("");
    }
    if (!PHONE_PATTERN.matcher(normalized).matches()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Phone number format is invalid");
    }
    return normalized;
  }

  /** Nom/prénom normalisé : {@code trim} + consolidation des espaces internes. */
  public static String normalizePersonName(String raw) {
    if (raw == null) {
      return null;
    }
    return MULTI_SPACE.matcher(raw.strip()).replaceAll(" ");
  }

  /** Valide un email normalisé (format) — utilisé pour les coordonnées déclaratives. */
  public static boolean isValidEmail(String normalizedEmail) {
    return normalizedEmail != null && EMAIL_PATTERN.matcher(normalizedEmail).matches();
  }
}

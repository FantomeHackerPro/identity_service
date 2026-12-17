package fr.ece.identity_service.configs.idempotency;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Conventions mutualisées d'idempotence et de déduplication ({@code ASP-ID-INC-18-051}, {@code
 * WP-ID-028}) : hash SHA-256 des payloads canoniques, résolution de clé {@code Idempotency-Key}
 * bornée, jamais de secret dans les clés.
 */
public final class IdempotencySupport {

  /** Longueur maximale d'une clé d'idempotence (colonne {@code VARCHAR(150)} partout). */
  public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 150;

  private IdempotencySupport() {}

  /** Empreinte SHA-256 hexadécimale (64 caractères) d'une charge canonique. */
  public static String sha256Hex(String canonicalPayload) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of()
          .formatHex(digest.digest(canonicalPayload.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }

  /**
   * Clé d'idempotence obligatoire : header fourni et borné, sinon clé {@code auto:} aléatoire
   * (opération non rejouable côté client).
   */
  public static String resolveKeyOrAuto(String headerValue) {
    if (headerValue == null || headerValue.isBlank()) {
      return "auto:" + UUID.randomUUID();
    }
    return validateKey(headerValue);
  }

  /** Clé d'idempotence optionnelle : {@code null} si absente, sinon bornée. */
  public static String resolveOptionalKey(String headerValue) {
    if (headerValue == null || headerValue.isBlank()) {
      return null;
    }
    return validateKey(headerValue);
  }

  private static String validateKey(String headerValue) {
    String clean = headerValue.strip();
    if (clean.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "Idempotency-Key must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
    }
    return clean;
  }
}

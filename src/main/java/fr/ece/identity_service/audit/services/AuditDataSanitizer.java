package fr.ece.identity_service.audit.services;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Composant d'expurgation d'audit : liste blanche stricte de champs autorisés complétée par une
 * liste noire en filet de sécurité et masquage des secrets.
 */
@Component
public class AuditDataSanitizer {

  private static final Set<String> ALLOWED_FIELDS =
      Set.of(
          "id",
          "email",
          "pendingEmail",
          "emailVerified",
          "firstName",
          "lastName",
          "phoneNumber",
          "status",
          "accountType",
          "deletedAt",
          "operationType",
          "targetSystem",
          "targetStatus",
          "attemptCount",
          "errorCode",
          "sessionId",
          "clientId",
          "revokedCount",
          "eventType",
          "scope",
          "targetUserId",
          "preferredLocale",
          "fieldKey",
          "visibility",
          "previousVisibility",
          "updatedFields",
          "notificationSyncStatus",
          "certificationId",
          "verificationStatus",
          "proofFileId",
          "resourceType",
          "resourceId",
          "archived",
          "fileId",
          "fileCategory",
          "contentType",
          "sizeBytes",
          "fileStatus",
          "checksum",
          "directoryScope",
          "organizationId",
          "projectId",
          "emailFilterUsed",
          "includeInactive",
          "resultCount");

  private static final List<String> FORBIDDEN_KEY_FRAGMENTS =
      List.of(
          "password",
          "token",
          "secret",
          "authorization",
          "credential",
          "apikey",
          "api_key",
          "refresh",
          "cookie",
          "private_key",
          "privatekey",
          "passphrase",
          "otp");

  private static final Pattern BEARER_OR_JWT_PATTERN =
      Pattern.compile(
          "(?i)bearer\\s+[A-Za-z0-9\\-._~+/]+=*|eyJ[A-Za-z0-9\\-_]+\\.[A-Za-z0-9\\-_]+\\.[A-Za-z0-9\\-_]+");

  public Map<String, Object> sanitizeSnapshot(Map<String, Object> raw) {
    if (raw == null || raw.isEmpty()) {
      return null;
    }
    Map<String, Object> sanitized = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : raw.entrySet()) {
      String key = entry.getKey();
      if (key == null || isForbiddenKey(key) || !ALLOWED_FIELDS.contains(key)) {
        continue;
      }
      sanitized.put(key, sanitizeValue(entry.getValue()));
    }
    return sanitized.isEmpty() ? null : sanitized;
  }

  public String sanitizeText(String rawText, int maxLength) {
    if (rawText == null) {
      return null;
    }
    String redacted = BEARER_OR_JWT_PATTERN.matcher(rawText).replaceAll("[REDACTED]");
    return redacted.length() <= maxLength ? redacted : redacted.substring(0, maxLength);
  }

  private Object sanitizeValue(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof String str) {
      return sanitizeText(str, 500);
    }
    if (value instanceof Map<?, ?> nestedMap) {
      Map<String, Object> cleanNested = new LinkedHashMap<>();
      for (Map.Entry<?, ?> entry : nestedMap.entrySet()) {
        if (entry.getKey() == null) {
          continue;
        }
        String key = entry.getKey().toString();
        if (!isForbiddenKey(key) && ALLOWED_FIELDS.contains(key)) {
          cleanNested.put(key, sanitizeValue(entry.getValue()));
        }
      }
      return cleanNested;
    }
    if (value instanceof List<?> list) {
      return list.stream().map(this::sanitizeValue).toList();
    }
    return value;
  }

  private static boolean isForbiddenKey(String key) {
    String lower = key.toLowerCase(Locale.ROOT);
    for (String fragment : FORBIDDEN_KEY_FRAGMENTS) {
      if (lower.contains(fragment)) {
        return true;
      }
    }
    return false;
  }
}

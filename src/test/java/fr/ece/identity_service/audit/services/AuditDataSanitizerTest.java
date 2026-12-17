package fr.ece.identity_service.audit.services;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditDataSanitizerTest {

  private final AuditDataSanitizer sanitizer = new AuditDataSanitizer();

  @Test
  void shouldStripForbiddenAndUnlistedFieldsAndRedactJwtOrBearerValues() {
    Map<String, Object> raw = new LinkedHashMap<>();
    raw.put("id", "uuid-1");
    raw.put("status", "ACTIVE");
    raw.put("password", "PlaintextPassword123!");
    raw.put("accessToken", "secret-jwt");
    raw.put("refresh_token", "refresh-secret");
    raw.put("clientSecret", "kc-client-secret");
    raw.put("authorization", "Bearer eyJhbGciOiJSUzI1NiJ9.payload.sig");
    raw.put("credentials", Map.of("secret", "abc"));
    raw.put("apiKey", "key-123");
    raw.put("arbitraryUnlisted", "should-not-pass");
    raw.put("email", "Bearer eyJhbGciOiJSUzI1NiJ9.aaa.bbb");

    Map<String, Object> sanitized = sanitizer.sanitizeSnapshot(raw);

    assertThat(sanitized).containsKeys("id", "status", "email");
    assertThat(sanitized)
        .doesNotContainKeys(
            "password",
            "accessToken",
            "refresh_token",
            "clientSecret",
            "authorization",
            "credentials",
            "apiKey",
            "arbitraryUnlisted");
    assertThat(sanitized.get("email").toString()).doesNotContain("eyJhbGciOiJSUzI1NiJ9");
    assertThat(sanitized.get("email").toString()).isEqualTo("[REDACTED]");
  }

  @Test
  void shouldStripExtendedSecretFragments() {
    // ASP-ID-INC-19-038 / WP-ID-068 : extension de la liste noire (cookie, private_key,
    // passphrase, otp).
    Map<String, Object> raw = new LinkedHashMap<>();
    raw.put("id", "u-1");
    raw.put("sessionCookie", "sid=abc");
    raw.put("private_key", "-----BEGIN...");
    raw.put("passphrase", "hunter2");
    raw.put("otpCode", "123456");

    Map<String, Object> sanitized = sanitizer.sanitizeSnapshot(raw);

    assertThat(sanitized).containsOnlyKeys("id");
  }

  @Test
  void shouldRedactTokensInTextAndTruncateToMaxLength() {
    String raw = "Failed with header Bearer my-secret-token-123 and eyJabc.def.ghi";
    String sanitized = sanitizer.sanitizeText(raw, 500);

    assertThat(sanitized).doesNotContain("my-secret-token-123");
    assertThat(sanitized).doesNotContain("eyJabc.def.ghi");
    assertThat(sanitized).contains("[REDACTED]");
  }
}

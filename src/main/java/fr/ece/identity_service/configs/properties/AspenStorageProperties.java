package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées du module {@code storage} : durées de vie des URLs, tailles maximales et
 * types MIME/extensions autorisés par catégorie.
 */
@ConfigurationProperties(prefix = "aspen.storage")
public record AspenStorageProperties(
    Duration uploadUrlTtl,
    Duration downloadUrlTtl,
    long defaultMaxSizeBytes,
    Map<String, Long> maxSizeBytesByCategory,
    Map<String, List<String>> allowedMimeTypesByCategory,
    Map<String, List<String>> allowedExtensionsByCategory) {

  private static final long DEFAULT_MAX_BYTES = 10L * 1024 * 1024;
  private static final long DEFAULT_AVATAR_MAX_BYTES = 2L * 1024 * 1024;

  public AspenStorageProperties {
    uploadUrlTtl =
        uploadUrlTtl != null && !uploadUrlTtl.isNegative() && !uploadUrlTtl.isZero()
            ? uploadUrlTtl
            : Duration.ofMinutes(15);
    downloadUrlTtl =
        downloadUrlTtl != null && !downloadUrlTtl.isNegative() && !downloadUrlTtl.isZero()
            ? downloadUrlTtl
            : Duration.ofMinutes(5);
    defaultMaxSizeBytes = defaultMaxSizeBytes > 0 ? defaultMaxSizeBytes : DEFAULT_MAX_BYTES;
    maxSizeBytesByCategory =
        maxSizeBytesByCategory != null && !maxSizeBytesByCategory.isEmpty()
            ? Map.copyOf(maxSizeBytesByCategory)
            : Map.of(
                "AVATAR", DEFAULT_AVATAR_MAX_BYTES,
                "CERTIFICATION_PROOF", DEFAULT_MAX_BYTES,
                "EDUCATION_PROOF", DEFAULT_MAX_BYTES,
                "RESUME", DEFAULT_MAX_BYTES,
                "OTHER", 5L * 1024 * 1024);
    allowedMimeTypesByCategory =
        allowedMimeTypesByCategory != null && !allowedMimeTypesByCategory.isEmpty()
            ? normalizeListMap(allowedMimeTypesByCategory)
            : Map.of(
                "AVATAR", List.of("image/png", "image/jpeg", "image/webp"),
                "CERTIFICATION_PROOF", List.of("application/pdf", "image/png", "image/jpeg"),
                "EDUCATION_PROOF", List.of("application/pdf", "image/png", "image/jpeg"),
                "RESUME", List.of("application/pdf"),
                "OTHER", List.of("application/pdf", "image/png", "image/jpeg"));
    allowedExtensionsByCategory =
        allowedExtensionsByCategory != null && !allowedExtensionsByCategory.isEmpty()
            ? normalizeListMap(allowedExtensionsByCategory)
            : Map.of(
                "AVATAR", List.of("png", "jpg", "jpeg", "webp"),
                "CERTIFICATION_PROOF", List.of("pdf", "png", "jpg", "jpeg"),
                "EDUCATION_PROOF", List.of("pdf", "png", "jpg", "jpeg"),
                "RESUME", List.of("pdf"),
                "OTHER", List.of("pdf", "png", "jpg", "jpeg"));
  }

  public long maxSizeForCategory(String category) {
    return maxSizeBytesByCategory.getOrDefault(category, defaultMaxSizeBytes);
  }

  public List<String> allowedMimesForCategory(String category) {
    return allowedMimeTypesByCategory.getOrDefault(category, List.of());
  }

  public List<String> allowedExtensionsForCategory(String category) {
    return allowedExtensionsByCategory.getOrDefault(category, List.of());
  }

  private static Map<String, List<String>> normalizeListMap(Map<String, List<String>> source) {
    java.util.Map<String, List<String>> copy = new java.util.LinkedHashMap<>();
    source.forEach(
        (key, values) ->
            copy.put(
                key,
                values == null
                    ? List.of()
                    : values.stream()
                        .filter(v -> v != null && !v.isBlank())
                        .map(v -> v.strip().toLowerCase(Locale.ROOT))
                        .distinct()
                        .toList()));
    return Map.copyOf(copy);
  }
}

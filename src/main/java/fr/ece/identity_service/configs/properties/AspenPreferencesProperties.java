package fr.ece.identity_service.configs.properties;

import fr.ece.identity_service.enums.NotificationCategory;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées du module {@code preferences} : locale par défaut, locales supportées et
 * catégories de sécurité obligatoires.
 */
@ConfigurationProperties(prefix = "aspen.preferences")
public record AspenPreferencesProperties(
    String defaultLocale, List<String> supportedLocales, List<String> mandatorySecurityCategories) {

  public AspenPreferencesProperties {
    List<String> normalizedSupported =
        supportedLocales == null || supportedLocales.isEmpty()
            ? List.of("fr", "en")
            : supportedLocales.stream()
                .filter(locale -> locale != null && !locale.isBlank())
                .map(locale -> locale.strip().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    if (normalizedSupported.isEmpty()) {
      normalizedSupported = List.of("fr", "en");
    }
    supportedLocales = normalizedSupported;

    String normalizedDefault =
        defaultLocale == null || defaultLocale.isBlank()
            ? normalizedSupported.getFirst()
            : defaultLocale.strip().toLowerCase(Locale.ROOT);
    if (!normalizedSupported.contains(normalizedDefault)) {
      normalizedDefault = normalizedSupported.getFirst();
    }
    defaultLocale = normalizedDefault;

    Set<String> mandatory = new LinkedHashSet<>();
    mandatory.add(NotificationCategory.SECURITY_ALERTS.name());
    if (mandatorySecurityCategories != null) {
      for (String raw : mandatorySecurityCategories) {
        if (raw != null && !raw.isBlank()) {
          mandatory.add(raw.strip().toUpperCase(Locale.ROOT));
        }
      }
    }
    mandatorySecurityCategories = List.copyOf(mandatory);
  }
}

package fr.ece.identity_service.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Canaux de diffusion supportés pour les préférences de notification (`PRE-002`). */
public enum NotificationChannel {
  EMAIL,
  IN_APP;

  public static Optional<NotificationChannel> fromKey(String rawChannel) {
    if (rawChannel == null || rawChannel.isBlank()) {
      return Optional.empty();
    }
    String normalized = rawChannel.strip().toUpperCase(Locale.ROOT);
    return Arrays.stream(values()).filter(c -> c.name().equals(normalized)).findFirst();
  }
}

package fr.ece.identity_service.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Catégories de notifications configurables (`PRE-002`, `PRE-011`). */
public enum NotificationCategory {
  SECURITY_ALERTS(true),
  ACCOUNT_ACTIVITY(false),
  PRODUCT_UPDATES(false),
  DIRECTORY_DIGEST(false);

  private final boolean mandatory;

  NotificationCategory(boolean mandatory) {
    this.mandatory = mandatory;
  }

  public boolean isMandatory() {
    return mandatory;
  }

  public static Optional<NotificationCategory> fromKey(String rawCategory) {
    if (rawCategory == null || rawCategory.isBlank()) {
      return Optional.empty();
    }
    String normalized = rawCategory.strip().toUpperCase(Locale.ROOT);
    return Arrays.stream(values()).filter(c -> c.name().equals(normalized)).findFirst();
  }
}

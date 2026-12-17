package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées du module {@code session} : rétention d'historique `P90D`,
 * réconciliation 60 min, polling des événements Keycloak (chevauchement de fenêtre et pagination
 * bornée — {@code ASP-ID-INC-10-011..013}, {@code WP-ID-027}).
 */
@ConfigurationProperties(prefix = "aspen.session")
public record AspenSessionProperties(
    Duration historyRetention,
    Duration reconciliationInterval,
    Duration eventPollingInterval,
    boolean schedulingEnabled,
    boolean exposeIpToOwner,
    Integer pollingLookbackDays,
    Integer pollingMaxPages,
    Duration inboxWorkerInterval,
    Integer inboxWorkerBatch,
    Duration inboxBackoffBase,
    Duration inboxBackoffMax,
    Integer inboxMaxAttempts,
    Duration livenessGrace) {

  /** Profondeur max du chevauchement de fenêtre de polling (jours). */
  public static final int MAX_POLLING_LOOKBACK_DAYS = 7;

  /** Plafond dur du nombre de pages par fenêtre de polling. */
  public static final int MAX_POLLING_PAGES = 50;

  /** Plafond dur du lot du worker Inbox par passage. */
  public static final int MAX_INBOX_WORKER_BATCH = 500;

  /** Plafond dur du nombre de tentatives avant échec définitif. */
  public static final int MAX_INBOX_ATTEMPTS = 100;

  public AspenSessionProperties {
    historyRetention =
        historyRetention != null && !historyRetention.isNegative() && !historyRetention.isZero()
            ? historyRetention
            : Duration.ofDays(90);
    reconciliationInterval =
        reconciliationInterval != null
                && !reconciliationInterval.isNegative()
                && !reconciliationInterval.isZero()
            ? reconciliationInterval
            : Duration.ofMinutes(60);
    eventPollingInterval =
        eventPollingInterval != null
                && !eventPollingInterval.isNegative()
                && !eventPollingInterval.isZero()
            ? eventPollingInterval
            : Duration.ofMinutes(1);
    pollingLookbackDays =
        pollingLookbackDays != null
                && pollingLookbackDays >= 0
                && pollingLookbackDays <= MAX_POLLING_LOOKBACK_DAYS
            ? pollingLookbackDays
            : 1;
    pollingMaxPages =
        pollingMaxPages != null && pollingMaxPages >= 1 && pollingMaxPages <= MAX_POLLING_PAGES
            ? pollingMaxPages
            : 10;
    inboxWorkerInterval =
        inboxWorkerInterval != null
                && !inboxWorkerInterval.isNegative()
                && !inboxWorkerInterval.isZero()
            ? inboxWorkerInterval
            : Duration.ofSeconds(30);
    inboxWorkerBatch =
        inboxWorkerBatch != null
                && inboxWorkerBatch >= 1
                && inboxWorkerBatch <= MAX_INBOX_WORKER_BATCH
            ? inboxWorkerBatch
            : 100;
    inboxBackoffBase =
        inboxBackoffBase != null && !inboxBackoffBase.isNegative() && !inboxBackoffBase.isZero()
            ? inboxBackoffBase
            : Duration.ofMinutes(1);
    inboxBackoffMax =
        inboxBackoffMax != null && !inboxBackoffMax.isNegative() && !inboxBackoffMax.isZero()
            ? inboxBackoffMax
            : Duration.ofHours(1);
    inboxMaxAttempts =
        inboxMaxAttempts != null && inboxMaxAttempts >= 1 && inboxMaxAttempts <= MAX_INBOX_ATTEMPTS
            ? inboxMaxAttempts
            : 20;
    livenessGrace =
        livenessGrace != null && !livenessGrace.isNegative()
            ? livenessGrace
            : Duration.ofSeconds(90);
  }
}

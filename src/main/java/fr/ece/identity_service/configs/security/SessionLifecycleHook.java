package fr.ece.identity_service.configs.security;

import java.util.UUID;

/**
 * SPI léger permettant à {@code account} de notifier la révocation globale de sessions vers {@code
 * session} sans couplage ni dépendance cyclique (`DEC-SES-03`).
 */
@FunctionalInterface
public interface SessionLifecycleHook {

  void onGlobalSessionsRevoked(
      UUID userIdentityId,
      String actorSubject,
      boolean success,
      String correlationId,
      String reason);
}

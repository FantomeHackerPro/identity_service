package fr.ece.identity_service.configs.security;

import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpMethod;

/**
 * Catalogue versionné des opérations sensibles d'Identity Service ({@code ASP-ID-INC-13-001},
 * {@code ASP-ID-INC-13-002}, {@code RG-ID-INC-13-001/002}, {@code WP-ID-034}).
 *
 * <p>Chaque opération dont l'exécution engage la sécurité du compte (cycle de vie admin, changement
 * d'email, gestion des sessions, rejeux d'opérations ou de réconciliation) est classifiée par
 * criticité. Le niveau détermine la fraîcheur d'authentification maximale exigée ({@link
 * SensitiveOperationCriticality#maxAuthFreshness()}, {@code RG-ID-INC-13-008..010}) : un jeton
 * valide ne suffit jamais à lui seul ({@code RG-ID-INC-13-006}).
 *
 * <p>Le catalogue est déclaratif : l'émission et la consommation des challenges de
 * réauthentification/Step-Up relèvent de {@code WP-ID-035..037} et dépendent de la validation
 * {@code POC-AD-ADV-01..12} sur Keycloak réel. En attendant, la classification fige le contrat
 * consommateur (voir {@code docs/contrats/operations-sensibles-v1.0.md}) et est gardée par {@code
 * SensitiveOperationsGateTest}.
 */
public final class SensitiveOperationsCatalog {

  private SensitiveOperationsCatalog() {}

  /**
   * Opération sensible cataloguée.
   *
   * @param key identifiant stable de l'opération (traçabilité audit, contrat {@code
   *     operations-sensibles-v1.0})
   * @param method méthode HTTP de l'endpoint exposé
   * @param pathPattern gabarit de chemin identique à {@link EndpointSecurityCatalog}
   * @param criticality niveau de criticité (détermine la fraîcheur max d'authentification)
   * @param requiredPermissionOrScope permission Security ou portée self-service exigée, alignée sur
   *     {@link EndpointSecurityCatalog.EndpointEntry#requiredPolicyOrPermission()}
   * @param ownerModule module propriétaire de l'opération
   * @param summary description métier courte de l'opération
   */
  public record SensitiveOperation(
      String key,
      HttpMethod method,
      String pathPattern,
      SensitiveOperationCriticality criticality,
      String requiredPermissionOrScope,
      String ownerModule,
      String summary) {}

  /** Version du contrat catalogue (sémantique, incrémentée à chaque évolution). */
  public static final String CONTRACT_VERSION = "operations-sensibles-v1.0";

  /**
   * Catalogue des opérations sensibles classifiées ({@code RG-ID-INC-13-001}). Proposition de
   * classification arrêtée dans {@code DEC-IMPL-43} ; révisable sans rupture tant que {@link
   * #CONTRACT_VERSION} n'est pas consommée par un tiers.
   */
  public static final List<SensitiveOperation> SENSITIVE_OPERATIONS =
      List.of(
          // --- CRITICAL : impact maximal ou irréversible (fraîcheur ≤ 2 min) ---
          sensitive(
              "account.email.change",
              HttpMethod.PATCH,
              "/api/v1/identities/me/email",
              SensitiveOperationCriticality.CRITICAL,
              "SELF_SERVICE_EXEMPTED",
              "account",
              "Changement d'adresse email self-service (vecteur de prise de contrôle)"),
          sensitive(
              "account.email.change.confirm",
              HttpMethod.POST,
              "/api/v1/identities/me/email/confirmation",
              SensitiveOperationCriticality.CRITICAL,
              "SELF_SERVICE_EXEMPTED",
              "account",
              "Confirmation du nouvel email — finalise le changement"),
          sensitive(
              "account.identity.delete",
              HttpMethod.DELETE,
              "/api/v1/admin/identities/{id}",
              SensitiveOperationCriticality.CRITICAL,
              "identity.delete",
              "account",
              "Suppression administrative d'un compte (opération irréversible encadrée)"),

          // --- HIGH : impact significatif sur la sécurité du compte (fraîcheur ≤ 5 min) ---
          sensitive(
              "account.identity.suspend",
              HttpMethod.POST,
              "/api/v1/admin/identities/{id}/suspension",
              SensitiveOperationCriticality.HIGH,
              "identity.suspend",
              "account",
              "Suspension administrative d'un compte"),
          sensitive(
              "account.identity.reactivate",
              HttpMethod.POST,
              "/api/v1/admin/identities/{id}/reactivation",
              SensitiveOperationCriticality.HIGH,
              "identity.enable",
              "account",
              "Réactivation administrative d'un compte"),
          sensitive(
              "account.identity.disable",
              HttpMethod.POST,
              "/api/v1/admin/identities/{id}/disable",
              SensitiveOperationCriticality.HIGH,
              "identity.disable",
              "account",
              "Désactivation administrative d'un compte"),
          sensitive(
              "account.sessions.revokeAllUser",
              HttpMethod.DELETE,
              "/api/v1/sessions/users/{userId}",
              SensitiveOperationCriticality.HIGH,
              "SESSION_REVOKE_ALL_USER",
              "session",
              "Révocation de toutes les sessions d'un utilisateur (coupure d'accès massive)"),
          sensitive(
              "identity.reconciliation.resolve",
              HttpMethod.POST,
              "/api/v1/admin/reconciliation/divergences/{id}/resolve",
              SensitiveOperationCriticality.HIGH,
              "identity.reconciliation.resolve",
              "identity",
              "Résolution d'une divergence Identity↔Keycloak (correction d'attributs d'identité)"),

          // --- MEDIUM : impact modéré, opérations administratives courantes (≤ 30 min) ---
          sensitive(
              "account.identity.create",
              HttpMethod.POST,
              "/api/v1/identities",
              SensitiveOperationCriticality.MEDIUM,
              "identity.create",
              "account",
              "Création/provisionnement d'une identité"),
          sensitive(
              "account.identity.emailVerificationConfirm",
              HttpMethod.POST,
              "/api/v1/identities/{id}/email-verification/confirmation",
              SensitiveOperationCriticality.MEDIUM,
              "identity.enable",
              "account",
              "Confirmation de vérification d'email (activation du compte)"),
          sensitive(
              "account.identity.activationResend",
              HttpMethod.POST,
              "/api/v1/identities/{id}/activation/resend",
              SensitiveOperationCriticality.MEDIUM,
              "identity.enable",
              "account",
              "Renvoi du lien d'activation"),
          sensitive(
              "account.operation.retry",
              HttpMethod.POST,
              "/api/v1/admin/account-operations/{id}/retry",
              SensitiveOperationCriticality.MEDIUM,
              "identity.operation.retry",
              "account",
              "Reprise contrôlée d'une opération asynchrone (rejeu d'effet distant)"),
          sensitive(
              "session.inboxEvent.retry",
              HttpMethod.POST,
              "/api/v1/admin/inbox-events/{id}/retry",
              SensitiveOperationCriticality.MEDIUM,
              "INBOX_EVENT_RETRY",
              "session",
              "Reprise d'un événement Inbox (peut rejouer une révocation de session)"),
          sensitive(
              "identity.reconciliation.run",
              HttpMethod.POST,
              "/api/v1/admin/reconciliation/runs",
              SensitiveOperationCriticality.MEDIUM,
              "identity.reconciliation.run",
              "identity",
              "Lancement d'un run de réconciliation (corrections AUTO_FIX bornées)"),
          sensitive(
              "account.sessions.revokeUserSession",
              HttpMethod.DELETE,
              "/api/v1/sessions/users/{userId}/{sessionId}",
              SensitiveOperationCriticality.MEDIUM,
              "SESSION_REVOKE_USER",
              "session",
              "Révocation d'une session précise d'un utilisateur"));

  /** Retrouve l'opération sensible associée à un endpoint, s'il est catalogué sensible. */
  public static Optional<SensitiveOperation> findByEndpoint(HttpMethod method, String pathPattern) {
    return SENSITIVE_OPERATIONS.stream()
        .filter(op -> op.method().equals(method) && op.pathPattern().equals(pathPattern))
        .findFirst();
  }

  /** Retrouve une opération sensible par sa clé stable. */
  public static Optional<SensitiveOperation> findByKey(String key) {
    return SENSITIVE_OPERATIONS.stream().filter(op -> op.key().equals(key)).findFirst();
  }

  private static SensitiveOperation sensitive(
      String key,
      HttpMethod method,
      String pathPattern,
      SensitiveOperationCriticality criticality,
      String requiredPermissionOrScope,
      String ownerModule,
      String summary) {
    return new SensitiveOperation(
        key, method, pathPattern, criticality, requiredPermissionOrScope, ownerModule, summary);
  }
}

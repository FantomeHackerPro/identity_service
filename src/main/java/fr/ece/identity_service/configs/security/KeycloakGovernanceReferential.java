package fr.ece.identity_service.configs.security;

/**
 * Référentiel versionné de gouvernance Keycloak ({@code ASP-ID-INC-01-006..012}, {@code
 * RG-ID-INC-01-007..010}).
 *
 * <p>Invariants de configuration vérifiés au démarrage par {@code StartupConfigurationValidator} et
 * contrôlés en quality gate par {@code KeycloakGovernanceGateTest}. La documentation de référence
 * détaillée (catalogue des clients, politiques par catégorie, URI de redirection, moindre privilège
 * admin) est versionnée dans {@code docs/contrats/keycloak/realm-referentiel.md} ; toute
 * modification du référentiel ou de la configuration effective doit y être tracée ({@code
 * RG-ID-INC-01-010}).
 */
public final class KeycloakGovernanceReferential {

  private KeycloakGovernanceReferential() {}

  /** Version du référentiel de gouvernance realm {@code aspen}. */
  public static final String REFERENTIAL_VERSION = "keycloak-realm-v1.0";

  /** Document de référence versionné du realm et du catalogue clients. */
  public static final String REFERENTIAL_DOCUMENT = "docs/contrats/keycloak/realm-referentiel.md";

  /** Nom du realm ASPEN de référence (realm unique par environnement de confiance). */
  public static final String REALM = "aspen";

  /** Suffixe de chemin JWT attendu pour l'issuer ({@code .../realms/aspen}). */
  public static final String REALM_PATH_SUFFIX = "/realms/" + REALM;

  /** Suffixe JWKS attendu ({@code .../realms/aspen/protocol/openid-connect/certs}). */
  public static final String JWKS_PATH_SUFFIX =
      REALM_PATH_SUFFIX + "/protocol/openid-connect/certs";
}

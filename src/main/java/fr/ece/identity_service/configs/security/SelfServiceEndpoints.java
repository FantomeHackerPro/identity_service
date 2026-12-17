package fr.ece.identity_service.configs.security;

import java.util.Set;

/**
 * Matrice explicite des opérations <b>self-service</b> exemptées d'un contrôle de permission
 * central auprès du Security Service.
 *
 * <p>Règle par défaut : toute opération qui n'est pas listée ici passe par Security (fail closed).
 * Les points d'entrée publics (santé, documentation d'API) sont gérés séparément dans {@link
 * SecurityConfig} (`permitAll`).
 *
 * <p>Ces chemins correspondent aux opérations « sur le compte de l'utilisateur lui-même ». Identity
 * reste propriétaire du statut du compte (contrôle du statut assuré côté service) et ne délègue
 * jamais la mise à jour du compte au Security Service. Toute modification doit rester alignée avec
 * {@link EndpointSecurityCatalog}.
 */
public final class SelfServiceEndpoints {

  private SelfServiceEndpoints() {}

  /** Motifs de chemin (patterns Spring MVC) des opérations self-service exemptées. */
  public static final Set<String> EXEMPTED_PATH_PATTERNS =
      Set.of(
          "/api/v1/identities/me",
          "/api/v1/identities/me/contacts",
          "/api/v1/identities/me/contacts/{contactId}",
          "/api/v1/identities/me/email",
          "/api/v1/identities/me/email/confirmation",
          "/api/v1/sessions/me/liveness");

  /** Indique si un motif de chemin correspond à une opération self-service exemptée. */
  public static boolean isExempted(String pathPattern) {
    return EXEMPTED_PATH_PATTERNS.contains(pathPattern);
  }
}

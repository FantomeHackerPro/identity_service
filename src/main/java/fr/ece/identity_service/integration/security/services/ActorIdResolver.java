package fr.ece.identity_service.integration.security.services;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Résout l'{@code actorId} transmis au Security Service à partir du JWT utilisateur déjà validé
 * localement (PRD d'intégration §10, SEC-INT-F-004).
 *
 * <p>[HYPOTHÈSE OPEN-01] Le défaut est le claim {@code sub} Keycloak. Cette interface est le
 * <b>point d'extension unique</b> à modifier le jour où l'{@code actorId} devient l'identifiant
 * ASPEN issu d'une correspondance Identity déterministe : remplacer le bean par une implémentation
 * qui interroge Identity Service.
 *
 * <p>L'{@code actorId} n'est jamais dérivé d'une valeur reçue du frontend.
 */
public interface ActorIdResolver {

  /**
   * @param jwt le JWT validé (signature, issuer, exp/nbf, audience)
   * @return l'{@code actorId}, ou {@code null} si indéterminable — l'appelant doit alors refuser
   *     l'accès (fail closed)
   */
  String resolve(Jwt jwt);
}

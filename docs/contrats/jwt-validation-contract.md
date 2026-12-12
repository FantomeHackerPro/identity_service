# Contrat commun de validation JWT — ASPEN (KCB-001 → KCB-004, KCB-012)

> Statut : **PROPOSITION `[À VALIDER]`** — issu de l'étape 1 de `docs/PROMPT_INTEGRATION_KEYCLOACK.md`, PRD `docs/PRD_ASPEN_Integration_Keycloak_Backend_v1_0 (1).md` §5, §12.
> Portée : **Identity Service** (implémenté dans ce dépôt), **Security Service** et **Project Management Service** (implémentation dans leurs dépôts respectifs — ce document est leur contrat de référence).
> Décisions associées : `DEC-KCB-01` (audiences), `DEC-KCB-02` (mapping claims), `DEC-KCB-04` (cache JWKS), `DEC-KCB-05` (statut ASPEN), `DEC-KCB-06` (durées tokens).

## 1. Principe

Chaque API ASPEN est un **Resource Server OAuth2** qui valide **localement** les access tokens OIDC/JWT émis par le realm `aspen` de l'environnement, via discovery/OIDC metadata et JWKS. **Aucune introspection distante à chaque requête.** Keycloak authentifie ; Identity gère le compte ASPEN ; Security décide des autorisations métier.

Un JWT valide n'est **jamais** une autorisation métier suffisante : toute opération protégée exige en outre la décision `ALLOW` de Security Service (fail closed, `503` si indisponible — KCB-014).

## 2. Paramètres par environnement

| Paramètre | Identity Service | Security Service | Project Management Service |
|---|---|---|---|
| Issuer (`iss`) | `${KEYCLOAK_ISSUER_URI}` → `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `KEYCLOAK_ISSUER_URI` (idem) | `KEYCLOAK_ISSUER_URI` (idem) |
| JWKS (`jwk-set-uri`) | `${KEYCLOAK_JWK_SET_URI}` → `...jwt.jwk-set-uri` | `KEYCLOAK_JWK_SET_URI` (idem) | `KEYCLOAK_JWK_SET_URI` (idem) |
| Audience (`aud`) | `aspen-identity-api` `[À VALIDER]` — `${KEYCLOAK_AUDIENCE}` | `aspen-security-api` `[À VALIDER]` | `aspen-project-api` `[À VALIDER]` |
| Realm | `aspen` (`KEYCLOAK_REALM`) | `aspen` | `aspen` |

> Convention URLs (Keycloak standard) : issuer = `{base}/realms/{realm}`, JWKS = `{issuer}/protocol/openid-connect/certs`. Les valeurs exactes sont propres à chaque environnement (`local`, `test`, `staging`, `prod`) et **obligatoires au démarrage** : échec rapide si une variable manque (audience obligatoire en `prod` — `DEC-KCB-01`).

## 3. Règles de validation (obligatoires, dans l'ordre)

1. **Présence** : en-tête `Authorization: Bearer <token>` ; absent → `401 AUTHENTICATION_REQUIRED`.
2. **Format** : JWT compact bien formé ; malformé → `401`.
3. **Signature** : vérifiée avec les clés publiques du JWKS (`kid` header → clé publique RSA). Signature invalide ou `kid` inconnu après refresh JWKS → `401`.
4. **Issuer** : `iss` identique **exactement** à l'issuer configuré (comparaison stricte, pas de préfixe).
5. **Audience** : le claim `aud` contient l'audience dédiée du service cible. Audience absente ou différente → `401`.
6. **Expiration** : `exp` non dépassé (avec tolérance nulle ou marginale documentée) ; token expiré → `401`.
7. **Claims requis** : `sub` non vide obligatoire ; claims complémentaires extraits selon §4.

Tokens émis par un autre issuer (ex. Google `accounts.google.com`) ou pour une autre audience sont rejetés par les règles 4–5 (KCB-011).

## 4. Mapping des claims (KCB-004, `DEC-KCB-02` `[À VALIDER]`)

| Claim JWT | Usage ASPEN | Consommateur |
|---|---|---|
| `sub` | Identifiant utilisateur Keycloak → `user_identity.keycloak_user_id` → résolution de l'identité ASPEN (`user_identity.id`, UUID) | Les trois services |
| `sid` | Identifiant de session Keycloak (suivi/révocation session, module I7) | Identity Service |
| `email` | Email de l'utilisateur (affichage, vérification) | Les trois services |
| `preferred_username` | Nom d'utilisateur Keycloak | Les trois services |
| `aud` | Audience de l'API cible (voir §2) | Validation |
| `iss`, `exp`, `iat`, `jti`, `typ`, `azp` | Standard JWT/OIDC | Validation / audit |
| `permissions` | Liste de codes de permission métier ASPEN (ex. `security.role.read`) — **émis par Identity via attribut utilisateur Keycloak + protocol mapper** (`DEC-KCB-08` `[À VALIDER]`) ; consommé par Security Service pour les `@PreAuthorize` des endpoints d'administration | Security Service |

**Règles** :
- L'identifiant ASPEN de référence est `user_identity.id` (UUID), **jamais** `sub` exposé comme identifiant métier.
- Les rôles (`realm_access.roles`) et scopes (`scope`/`scp`) Keycloak sont des **rôles techniques** : ils ne pilotent aucune permission métier ASPEN (PRD §2, `DEC-003`).
- Le claim `permissions` n'est autoritatif **que** dans un access token signé par le realm `aspen` et destiné à l'audience `aspen-security-api` ; sa valeur provient de l'attribut utilisateur publié par Identity (source de vérité : catalogue Security Service), jamais d'une saisie client.
- Aucune donnée sensible ne doit être lue depuis le payload JWT au-delà des claims ci-dessus.

## 5. Cache JWKS et rotation (`DEC-KCB-04` `[À VALIDER]`)

- Le JWK set est **mis en cache** par le décodeur (Nimbus `JWKSource` avec cache) et **renouvelé automatiquement** quand un `kid` inconnu est rencontré (rotation de clé Keycloak).
- JWKS **indisponible** ou réponse non vérifiable → le token est **rejeté** (`401`) ; aucun contournement, aucune donnée sensible dans les logs.
- Timeouts HTTP explicites sur les appels JWKS (connexion + lecture) — à configurer par service.
- Recommandation Keycloak realm : rotation des clés RSA avec chevauchement (active + passive) pour éviter les rejets lors de la rotation.

## 6. Réponses d'erreur (contrat uniforme)

| Cas | HTTP | `code` |
|---|---|---|
| Token absent / malformé / signature invalide / issuer ou audience erronés / expiré / JWKS indisponible | `401` | `AUTHENTICATION_REQUIRED` |
| JWT valide mais compte ASPEN non `ACTIVE` (Identity) ou décision Security `DENY` | `403` | `PERMISSION_DENIED` |
| Security Service indisponible lors d'une décision obligatoire | `503` | `DEPENDENCY_UNAVAILABLE` |

Format d'erreur JSON uniforme : `{timestamp, status, code, message, path, traceId}` — aucun détail interne (stack trace, claim, clé) exposé (KCB-012).

## 7. Extrait de configuration Spring Boot (référence)

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: ${KEYCLOAK_ISSUER_URI}
          jwk-set-uri: ${KEYCLOAK_JWK_SET_URI}
# + JwtDecoder (NimbusJwtDecoder.withJwkSetUri) avec :
#   - JwtValidators.createDefaultWithIssuer(issuer-uri)   (signature, iss, exp)
#   - validateur d'audience dédié (claim aud contient l'audience du service)
#   - timeouts HTTP explicites sur le RestOperations JWKS
```

> Identity Service applique ce contrat via `configs/security/SecurityConfig.java` et `AudienceJwtValidator.java`. Security et PM doivent reproduire la même chaîne de validation avec **leur** audience dédiée.

## 8. Hors périmètre (rappel PRD §4)

- Pas de stockage de mot de passe, pas de serveur d'authentification ASPEN.
- Pas d'acceptation directe de tokens Google par les APIs.
- Pas d'accès SQL à la base Keycloak.
- Pas de gestion des permissions métier par Keycloak.
- Pas de refresh token côté services métier (Identity ne stocke ni n'émet de refresh token ; `DEC-KCB-06`).

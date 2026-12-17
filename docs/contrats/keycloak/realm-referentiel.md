# Référentiel de gouvernance Keycloak — Realm `aspen`

> **Version** : `keycloak-realm-v1.0` (`KeycloakGovernanceReferential.REFERENTIAL_VERSION`)
> **Périmètre** : `ASP-ID-INC-01-006..012`, `RG-ID-INC-01-007..010` — gouvernance, catalogue clients, politiques différenciées, URI de redirection/origines, moindre privilège, détection d'écarts et contrôles de conformité.
> **Règle de traçabilité (`RG-ID-INC-01-010`)** : toute modification du realm `aspen` ou de la configuration Identity correspondante DOIT être reflétée dans ce document (nouvelle version mineure) et dans `docs/DECISIONS.md`.

---

## 1. Invariants du realm `aspen`

| Invariant | Valeur de référence | Vérification |
|---|---|---|
| Nom du realm | `aspen` | `StartupConfigurationValidator` (démarrage, tous profils) |
| Issuer JWT | `<keycloak-base-url>/realms/aspen` | `issuer-uri` doit se terminer par `/realms/aspen` |
| JWKS | `<keycloak-base-url>/realms/aspen/protocol/openid-connect/certs` | `jwk-set-uri` doit contenir `/realms/aspen/protocol/openid-connect/certs` |
| TLS | HTTPS obligatoire hors `local`/`test` | `StartupConfigurationValidator` (profils `prod`/`staging`) |
| Secrets | Jamais versionnés ; `${ENV_VAR}` uniquement | `application*.yaml`, `.env.example`, quality gate |

## 2. Catalogue des clients Keycloak et responsabilités (`ASP-ID-INC-01-007`, `RG-ID-INC-01-007`)

| Client | Type | Responsabilité | Credentials | Moindre privilège |
|---|---|---|---|---|
| `aspen-identity-admin` (`KEYCLOAK_ADMIN_CLIENT_ID`) | Confidentiel `client_credentials` | Admin REST Keycloak utilisé par Identity : création/activation/désactivation utilisateurs, `execute-actions-email`, `logout`/sessions, attributs `permissions`, events (polling) | Secret longue durée **rotatif**, hors Git | Rôle realm `manage-users` **uniquement** — pas de `realm-admin` ni rôles composites (`DEC-KCB-03`) ; **jamais** listé dans `aspen.security.internal.allowed-client-ids` |
| `aspen-integrations.service-auth` (`SERVICE_AUTH_CLIENT_ID`) | Confidentiel `client_credentials` | Jeton technique des appels sortants Identity → services ASPEN lorsque `service-auth.mode=TECHNICAL` | Secret dédié, hors Git | Audiences/scopes limités à la destination (`service-auth.audience`, `service-auth.scopes`) ; **distinct** du client admin ; **jamais** listé dans `allowed-client-ids` |
| `aspen-security-service` (et futurs services ASPEN) | Confidentiel `client_credentials` | Appels entrants Identity `/api/v1/internal/**` (ex. republication `permissions`) et récipiendaire des décisions `POST /api/v1/authorization/decisions` | Secret par service | Restreint par `aspen.security.internal.allowed-client-ids` + `required-scopes` ; audiences dédiées par API (`aspen-identity-api`, `aspen-security-api`, `aspen-project-api`) |
| Clients publics OIDC (web/mobile, ex. `aspen-web`) | Public + PKCE | Parcours utilisateurs Authorization Code + PKCE directement auprès de Keycloak | Aucun secret | `redirectUris`/`webOrigins` **explicitement énumérés** (§3) ; aucun `*` |

> `Identity-owned` = clients dont Identity détient le secret (`admin`, `service-auth`). Ils ne doivent jamais figurer dans `aspen.security.internal.allowed-client-ids` (vérifié au démarrage).

## 3. Politiques de sécurité différenciées (`ASP-ID-INC-01-008`)

| Catégorie | AuthN | Durée de vie | Restrictions |
|---|---|---|---|
| Utilisateurs (public + PKCE) | Authorization Code + PKCE, SSO Google brokerisé | Access token court (≤ 5 min côté realm), refresh avec rotation | Redirect URIs exactes, web origins listées, pas de implicit flow |
| Services entrants (`/api/v1/internal/**`) | `client_credentials` + allowlist `azp`/`client_id` + scopes | Jeton technique à audience dédiée | Fail closed `403` si client inconnu ; aucune évaluation Security (anti-boucle) |
| Services sortants (`service-auth`) | `client_credentials` (mode `TECHNICAL`) ou propagation JWT utilisateur (`USER_BEARER`) | Cache borné marge 30 s | Audiences/scopes bornés ; jamais de jeton admin réutilisé pour le trafic métier |
| Admin Keycloak (`aspen-identity-admin`) | `client_credentials` | Secret rotatif | `manage-users` uniquement ; appels Admin REST hors transaction SQL |

## 4. URI de redirection et origines autorisées (`ASP-ID-INC-01-009`, `RG-ID-INC-01-008/009`)

- **Redirect URIs** : énumération exacte par environnement (`https://app.aspen.example/.../callback`), jamais de wildcard `*` ni de scheme non-HTTPS hors `localhost` (dev).
- **Web origins** : `aspen.security.cors.allowed-origins` = liste explicite (`http://localhost:3000`, `http://localhost:5173` en local ; domaines HTTPS en prod). Wildcard `*` interdit (validé au démarrage + quality gate).
- Ces valeurs sont **côté realm Keycloak** (clients publics) et **côté configuration Identity** (CORS) — toute divergence doit être réconciliée dans ce référentiel.

## 5. Détection d'écarts et contrôles de conformité (`ASP-ID-INC-01-011/012`, `CA-ID-INC-01-008/007`)

| Contrôle | Mécanisme | Écart détecté → action |
|---|---|---|
| Realm/URI conformes au référentiel | `StartupConfigurationValidator.validateKeycloakGovernance` (démarrage, tous profils) | `IllegalStateException` → démarrage refusé |
| Clients techniques distincts & moindre privilège | idem (admin ≠ service-auth ; clients Identity absents de `allowed-client-ids`) | idem |
| Secrets externalisés | quality gate `KeycloakGovernanceGateTest` (scan `application*.yaml` + `.env.example`) | build en échec |
| Référentiel documenté & versionné | `KeycloakGovernanceGateTest` (présence + marqueurs du document) | build en échec |
| Dérive realm effective vs référentiel | comparaison `keycloak.realm`, `issuer-uri`, `jwk-set-uri` à chaque démarrage | log d'erreur + refus de démarrer |

Procédure de réconciliation : exporter la config realm (`GET /admin/realms/aspen` partiel), comparer aux §2–§4, mettre à jour ce document avec incrément de version, tracer dans `docs/DECISIONS.md`.

## 6. Traçabilité des modifications (`RG-ID-INC-01-010`)

- Version du référentiel : `keycloak-realm-v1.0`.
- Historique : `v1.0` — création (WP-ID-002) : invariants realm, catalogue 4 catégories clients, politiques différenciées, règles redirect/CORS, contrôles de conformité automatisés.

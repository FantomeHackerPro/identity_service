# Référentiel de gouvernance Keycloak — Realm `aspen`

> **Version** : `keycloak-realm-v1.1` (`KeycloakGovernanceReferential.REFERENTIAL_VERSION`)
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

## 6. Récupération de mot de passe native (`LOT-ID-14`/`INC-14`, `WP-ID-040`)

Flux `reset credentials` **entièrement natif Keycloak** — contrat détaillé :
[`recuperation-native-v1.0.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/recuperation-native-v1.0.md).

| Paramètre realm | Valeur de référence (`realm_full.json`) | Exigence |
|---|---|---|
| `resetPasswordAllowed` | `true` | `ASP-ID-INC-14-001` |
| `resetCredentialsFlow` | `reset credentials` | `ASP-ID-INC-14-001` |
| `actionTokenGeneratedByUserLifespan` | `300` s — plus strict que les 15 min exigées (`INC-14-002`) ; divergence documentée, validation métier en recette | `ASP-ID-INC-14-002` |
| `accessCodeLifespanUserAction` | `300` s | `ASP-ID-INC-14-002` |
| `bruteForceProtected` / `failureFactor` / `waitIncrementSeconds` | `true` / `5` / `60` s | `ASP-ID-INC-14-003/004` |
| `smtpServer` | configuré (Mailpit en dev ; relais SMTP par environnement en dehors local) | `ASP-ID-INC-14-016/019` |
| `passwordPolicy` | `length(12)` + `upperCase/lowerCase/digits/specialChars(1)` + `passwordHistory(5)` | politique realm (référentiel credentials) |
| `otpPolicyType` | `totp` — le credential MFA est indépendant du password et survit au reset (`INC-14-005`) | `ASP-ID-INC-14-005` |
| `eventsEnabled` / `adminEventsEnabled` | `true` / `true` — émission de `UPDATE_PASSWORD`/`UPDATE_CREDENTIAL` consommée par Identity (`evenements-keycloak-v1.2`) | `ASP-ID-INC-14-017` |

- **Anti-énumération** (`INC-14-003`) : le flux natif répond de manière indistinguable pour un
  compte inconnu — comportement Keycloak, vérifié en recette (`POC-AD-ADV`), non mockable.
- **MFA préservé** (`INC-14-005`) : le reset password ne touche ni le credential TOTP ni les
  sessions MFA — vérifié en recette.
- **Post-reset** : Identity révoque toutes les sessions `ACTIVE` sur événement
  `UPDATE_PASSWORD`/`UPDATE_CREDENTIAL` (`CREDENTIAL_UPDATED`, `DEC-IMPL-45`).
- **Échecs partiels et reprises** (`INC-14-020`) : le flux natif Keycloak gère expiration et
  usage unique du lien ; côté Identity, le traitement de l'événement `UPDATE_PASSWORD` passe
  par le pipeline Inbox avec rejeu (`retryInboxEvent`/`drainDueInboxEvents`, backoff borné).

## 7. Traçabilité des modifications (`RG-ID-INC-01-010`)

- Version du référentiel : `keycloak-realm-v1.1`.
- Historique : `v1.0` — création (WP-ID-002) : invariants realm, catalogue 4 catégories clients, politiques différenciées, règles redirect/CORS, contrôles de conformité automatisés.
- `v1.1` — `WP-ID-040` : ajout §6 récupération native (paramètres realm constatés dans `realm_full.json`, contrat `recuperation-native-v1.0`).

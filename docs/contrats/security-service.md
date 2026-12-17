# Contrat d'intégration — Security Service (`DEC-OPEN-03`, `DEC-CONF-09`, `DEC-INT-SEC-01`)

> Statut : **ACTÉ** — contrat **aligné sur le PRD d'intégration v1.0 §6** (arbitrage `DEC-INT-SEC-01` **Option A**, 2026-12-12).
> Découplé via `SecurityServiceClient`/`SecurityDecisionService` et vérifié par WireMock.

## Endpoint d'évaluation

`POST {SECURITY_SERVICE_URL}/api/v1/authorization/decisions`

### Requête (`AuthorizationDecisionRequest`)
```json
{
  "actorId": "keycloak-sub-123",
  "action": "identity.create",
  "resourceType": "optional-resource-type-or-null",
  "resourceId": "optional-target-id-or-null",
  "scopeType": "PLATFORM",
  "scopeId": null,
  "context": {
    "authTime": "2026-12-12T07:58:00Z",
    "tokenIssuedAt": "2026-12-12T07:58:00Z",
    "tokenAgeSeconds": "42",
    "correlationId": "corr-123"
  }
}
```
- `actorId` : claim `sub` du JWT validé (jamais une valeur frontend) — [HYPOTHÈSE OPEN-01].
- `scopeType ∈ {PLATFORM, ORGANIZATION, PROJECT}` ; `scopeId` obligatoire pour ORGANIZATION/PROJECT, interdit pour PLATFORM.
- Longueurs max : `actorId` 128, `action` 128, `resourceType` 64, `resourceId` 128, `scopeId` 128.
- Aucun champ `clientService` : le service appelant est déduit côté Security du JWT.
- `context` : carte **non sensible** entièrement dérivée côté serveur (`ASP-ID-INC-04-003`, `ASP-ID-INC-04-004`). Champs émis aujourd'hui (tous optionnels) :
  - `authTime` : claim `auth_time` du JWT validé (ISO-8601 UTC), pour l'évaluation de fraîcheur (`ASP-ID-INC-04-007`).
  - `tokenIssuedAt` / `tokenAgeSeconds` : `iat` du JWT et âge du jeton calculé côté serveur (`ASP-ID-INC-04-007`).
  - `correlationId` : identifiant de corrélation de la requête (`X-Correlation-Id`), pour corréler la décision à l'opération métier (`ASP-ID-INC-04-011`).
  - Le champ est **omis** (`null`) lorsqu'aucun indice vérifiable n'est disponible. Aucun jeton brut, secret ni valeur frontend n'y figure jamais.

### Réponse (`AuthorizationDecisionResponse`)
```json
{
  "decision": "ALLOW",
  "decisionId": "d-123",
  "reasonCode": "ALLOWED",
  "policyVersion": "v1",
  "evaluatedAt": "2026-12-12T08:00:00Z",
  "correlationId": "corr-123"
}
```
- Seul `200` + `decision == "ALLOW"` (littéral) autorise la poursuite de l'opération.
- `reasonCode ∈ {ALLOWED, MISSING_PERMISSION, UNKNOWN_ACTION, INCOHERENT_SCOPE, ACCOUNT_INACTIVE, ACCOUNT_STATUS_UNAVAILABLE}`.

> Correspondance avec l'ancien contrat (avant `DEC-INT-SEC-01`) : `subject` → `actorId`, `permission` → `action`, `allowed`/`reason` → `decision`/`reasonCode`.

## Propagation
- Authentification sortante hybride (`aspen.integrations.service-auth.mode`, `ASP-ID-INC-06-001..003`) :
  - `USER_BEARER` (défaut) : le JWT utilisateur entrant est transmis tel quel dans `Authorization: Bearer <JWT>` (access token uniquement) ; le service appelant est déduit du JWT (`azp`) et l'acteur du claim `sub`.
  - `TECHNICAL` : un jeton `client_credentials` dédié (distinct du client admin Keycloak) est utilisé ; la preuve utilisateur reste portée par le corps `actorId`/`context` dérivé côté serveur.
- `X-Correlation-Id` est propagé de la requête entrante vers Security ([HYPOTHÈSE OPEN-08]).

## Traçabilité des décisions (`ASP-ID-INC-04-011`)
- Chaque décision produit une ligne de log structurée `security.decision` avec `decisionId`, `reasonCode`, `decision`, `action`, `resourceType/Id`, `scopeType/Id`, `correlationId` et `actorId` **pseudonymisé** (SHA-256 tronqué).
- Le `correlationId` est également transmis dans `context.correlationId` afin que Security puisse corréler sa propre trace à l'opération métier Identity.
- Aucun jeton ni en-tête `Authorization` n'apparaît dans les logs applicatifs (vérifié par test).

## Permissions utilisées par Identity Service
> Source de vérité côté code : `fr.ece.identity_service.integration.security.PermissionCode` (constantes référencées en SpEL par les `@PreAuthorize`). Ce document et cette classe restent alignés (`DEC-INT-SEC-02`). Codes **à confirmer** avec le catalogue réel (OPEN-05).
- `identity.create` : création d'identité (`POST /api/v1/identities`)
- `identity.read` : lecture d'identité tierce (`GET /api/v1/identities/{id}`)
- `identity.list` : liste/recherche admin (`GET /api/v1/admin/identities`)
- `identity.suspend` : suspension (`POST /api/v1/admin/identities/{id}/suspension`)
- `identity.enable` : réactivation / confirmation d'activation (`POST /api/v1/identities/{id}/email-verification/confirmation`, `POST /api/v1/admin/identities/{id}/reactivation`)
- `identity.disable` : désactivation (`POST /api/v1/admin/identities/{id}/disable`)
- `identity.delete` : suppression logique (si activée en I4)
- `identity.operation.read` : consultation opérations (`GET /api/v1/admin/account-operations`)
- `identity.operation.retry` : relance opération (`POST /api/v1/admin/account-operations/{id}/retry`)

### Matrice self-service Identity (PRD §8, `DEC-INT-SEC-09`, OPEN-09)
> Les opérations **sur le compte de l'utilisateur lui-même** sont **explicitement exemptées** de tout appel au Security Service (registre `configs/security/SelfServiceEndpoints`). La règle par défaut reste : hors exemptions listées ici, toute opération passe par Security (fail closed). Identity reste propriétaire du statut du compte (`DEC-CONF-08`), jamais délégué à Security.

| Opération self-service exemptée | Endpoint(s) |
|---|---|
| Consulter son profil | `GET /api/v1/identities/me` |
| Modifier son profil | `PATCH /api/v1/identities/me` |
| Gérer ses coordonnées | `GET/POST /api/v1/identities/me/contacts`, `DELETE /api/v1/identities/me/contacts/{contactId}` |
| Changer son email | `PATCH /api/v1/identities/me/email`, `POST /api/v1/identities/me/email/confirmation` |

> **PRD §8.1 — point de contrôle non branché** : « consulter l'audit d'identité » (action proposée `identity.audit.read`, portée `PLATFORM`) n'a **pas d'endpoint exposé** dans Identity ; aucun code de permission n'est créé tant que l'API de consultation d'audit n'existe pas (périmètre d'intégration, pas de nouvelle fonctionnalité métier).

## Permissions du module Session — I7 (`DEC-CROSS-01` — ACTÉ pour lot Session)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `SESSION_READ_OWN` : lister ses sessions actives et consulter sa session courante (`GET /api/v1/sessions/me`, `GET /api/v1/sessions/me/current`)
- `SESSION_HISTORY_READ_OWN` : consulter son historique (`GET /api/v1/sessions/me/history`)
- `SESSION_REVOKE_OWN` : révoquer une session propre ou les autres sessions (`DELETE /api/v1/sessions/me/{sessionId}`, `DELETE /api/v1/sessions/me/others`)
- `SESSION_READ_USER` : lister les sessions d'un tiers (`GET /api/v1/sessions/users/{userId}`)
- `SESSION_HISTORY_READ_USER` : consulter l'historique d'un tiers (`GET /api/v1/sessions/users/{userId}/history`)
- `SESSION_REVOKE_USER` : révocation administrative ciblée (`DELETE /api/v1/sessions/users/{userId}/{sessionId}`)
- `SESSION_REVOKE_ALL_USER` : révocation administrative globale (`DELETE /api/v1/sessions/users/{userId}`)

## Permissions du module Preferences — I8 (`DEC-CROSS-01` — ACTÉ pour lot Preferences)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `PREFERENCES_READ_OWN` : consulter ses préférences générales et règles de visibilité (`GET /api/v1/preferences/me`, `GET /api/v1/preferences/me/visibility`)
- `PREFERENCES_WRITE_OWN` : modifier ses préférences ou règles de visibilité (`PATCH /api/v1/preferences/me`, `PUT /api/v1/preferences/me/visibility`, `PATCH /api/v1/preferences/me/visibility/{fieldKey}`)
- `PREFERENCES_READ_USER` : consultation administrative des préférences et de la visibilité d'un tiers (`GET /api/v1/preferences/users/{userId}`)

## Permissions du module Professional — I9 (`DEC-CROSS-01` — ACTÉ pour lot Professional)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `PROFESSIONAL_READ_OWN` : consulter son profil professionnel, catalogues et historiques (`/api/v1/professional/me*`, `/api/v1/professional/catalog/*`)
- `PROFESSIONAL_WRITE_OWN` : créer, modifier, archiver ou supprimer logiquement ses éléments professionnels (`/api/v1/professional/me*`)
- `CERTIFICATION_VERIFY` : vérification administrative d'une certification utilisateur (`POST /api/v1/professional/users/{userId}/certifications/{certificationId}/verification`)

## Permissions du module Storage — I10 (`DEC-CROSS-01` — ACTÉ pour lot Storage)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `STORAGE_READ_OWN` : lister ses fichiers, consulter ses métadonnées ou obtenir une URL pré-signée de téléchargement (`/api/v1/profile-files/me`, `/{fileId}`, `/{fileId}/download`)
- `STORAGE_WRITE_OWN` : initialiser un upload pré-signé, finaliser la vérification ou attacher un justificatif à une certification (`/api/v1/profile-files/uploads`, `/{fileId}/complete`, `/{fileId}/certifications/{certificationId}`)
- `STORAGE_DELETE_OWN` : supprimer un de ses fichiers (`/api/v1/profile-files/{fileId}`)
- `STORAGE_READ_USER` : consultation et téléchargement administratifs des fichiers d'un tiers (`/api/v1/profile-files/users/{userId}*`)
- `STORAGE_DELETE_USER` : suppression administrative d'un fichier d'un tiers (`DELETE /api/v1/profile-files/users/{userId}/{fileId}`)

## Permissions du module I11 (`DEC-CROSS-01` — ACTÉ)
- **Directory (I11)** : `DIRECTORY_SEARCH`, `DIRECTORY_READ`, `DIRECTORY_SEARCH_BY_EMAIL`, `DIRECTORY_ADMIN_SEARCH`

### Exemptions à l'évaluation centralisée et anti-récursion (`ASP-ID-INC-05-005/006`, `WP-ID-011`)

- **Registre individuel** `configs/security/EndpointExemptions` : chaque endpoint non `PROTECTED_PERMISSION` (self-service, `/api/v1/internal/**`, sondes Actuator, observabilité, documentation) fait l'objet d'une entrée dédiée portant sa **justification** et ses **contrôles locaux** de remplacement. La cohérence registre ↔ `EndpointSecurityCatalog` est vérifiée par `EndpointClassificationGateTest` : chemins métier **exacts** (jamais de préfixe générique, `RG-ID-INC-05-004`), wildcards limités aux préfixes d'infrastructure gérés (`/actuator/**`, `/api-docs/**`, `/swagger-ui/**`).
- **Anti-boucle d'évaluation** : les endpoints self-service et internes ne déclenchent **jamais** d'appel à `POST /api/v1/authorization/decisions` (vérifié : aucun `@PreAuthorize`, `verify(0)` côté WireMock). `AuthorizationServiceProvider` rejette en outre toute évaluation **réentrante sur le même thread** (fail closed `false`, `ASP-ID-INC-05-006`). Security Service ne doit pas rappeler Identity pour évaluer une décision en cours : les informations internes nécessaires sont publiées via `POST /api/v1/internal/permissions` (appel unidirectionnel Security → Identity, sans réévaluation).

## Règles de résilience (fail closed)
- **Timeouts** : `connection-timeout`/`read-timeout` bornés via `RestClientSupport` (`aspen.integrations.security-service.*`).
- **Retry** : retries bornés (`aspen.operations.retry.*`) uniquement sur erreurs transitoires (`429`, `5xx`, timeout, erreur réseau) via l'exécuteur outbound mutualisé.
- **Isolation / circuit breaker** : bulkhead par dépendance et circuit breaker fail closed (`aspen.operations.resilience.*`) ; un circuit ouvert ou une saturation rejette l'appel en `503 DEPENDENCY_UNAVAILABLE` sans requête réseau.
- **Refus (`decision: "DENY"` ou toute valeur non littéralement `ALLOW`)** → `403 PERMISSION_DENIED`.
- **Timeout / erreur réseau / 5xx / 429 / réponse vide / JSON invalide / schéma inattendu / erreur 4xx technique** → retries bornés sur erreurs transitoires puis **`503 DEPENDENCY_UNAVAILABLE`** (jamais d'autorisation par défaut).
- Aucun jeton `Authorization` ni secret n'est journalisé lors des appels.

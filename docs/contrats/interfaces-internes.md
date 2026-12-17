# Interfaces internes — registre consolidé (`INC-18-025..036`)

Contrats internes du service : endpoints `/api/v1/internal/**`, jetons
interservices, décision d'autorisation Security, contextes d'appel, résilience.
Complète `API_CONTRACTS.md` (classification) et
`docs/contrats/security-service.md` + `security-service-openapi.json` (décision).

## 1. Classification (`18-025`)

Chaque interface interne est classée `INTERNAL_SERVICE_AUTHENTICATED` dans
`EndpointSecurityCatalog` (90 routes auditées, gate
`EndpointClassificationGateTest`) :

| Route | Contrôleur | Rôle |
|---|---|---|
| `POST /api/v1/internal/permissions` | `InternalPermissionsRestController` | Resynchronisation des permissions (account) |
| `POST /api/v1/internal/session-events` | `InternalSessionEventRestController` | Ingestion d'événements session (session) |

## 2. Audiences & catégories de jetons (`18-026`)

Chaîne de validation JWT (`SecurityConfig` → `NimbusJwtDecoder`) :

1. `JwtValidators.createDefaultWithIssuer` — signature, `iss`, `exp` ;
2. `AudienceJwtValidator` — `aud` **obligatoire** = audience configurée,
   échec sinon (fail closed, tous profils) ;
3. `JwtClaimsValidator` — `sub` non vide + `typ` = `Bearer` (access token) ;
   un ID token (`typ=ID`) est rejeté.

## 3. Permissions & portées (`18-027`)

`InternalServiceAuthGuard.requireAllowedServiceClient(jwt)` — double barrière
sur chaque endpoint interne :

- **client allowlist** : `azp`/`client_id` ∈
  `aspen.security.internal.allowed-client-ids` (défaut
  `aspen-security-service`, configurable `IDENTITY_INTERNAL_ALLOWED_CLIENT_IDS`) ;
- **scopes techniques** : claims `scope`/`scp` ⊇
  `aspen.security.internal.required-scopes`
  (`IDENTITY_INTERNAL_REQUIRED_SCOPES`).

`StartupConfigurationValidator` interdit qu'un client **appartenant à
Identity** (admin/service-auth Keycloak) figure dans l'allowlist — un service
ne peut pas s'appeler lui-même.

## 4. Authentification technique interservices (`18-028`)

Jeton `client_credentials` Keycloak du client autorisé — jamais de JWT
utilisateur réutilisé comme credential service, jamais de secret dans le code
(`SECRETS_MANAGEMENT.md`). Échec ⇒ `403 PERMISSION_DENIED`.

## 5. Preuve utilisateur & appels délégués (`18-029`)

- Le JWT utilisateur est propagé tel quel aux dépendances via
  `BearerTokenPropagationInterceptor` (`Authorization: Bearer <JWT>`).
- `DecisionContextFactory` construit un contexte **non sensible** dérivé du JWT
  validé + `X-Correlation-Id` — jamais de secret, jeton brut ou donnée
  frontend.
- `AuthorizationRequestFactoryProvider` construit la requête côté serveur :
  `actorId`/`action`/`resourceType`/`resourceId`/`scopeType`/`scopeId` ne
  proviennent jamais du frontend ; `clientService` n'est pas envoyé (déduit du
  JWT par Security).

## 6. Exemptions à l'évaluation Security (`18-030`)

`EndpointExemptions` : les routes `INTERNAL_SERVICE_AUTHENTICATED` sont
exemptées de l'appel `SecurityDecisionService` (l'authentification technique
§3 suffit — un appel Security pour du machine-to-machine créerait une
récursion). Chaque exemption est explicite et listée ; toute nouvelle route
interne doit être classée dans le catalogue.

## 7. Contrat de décision (`18-031`/`18-032`)

Réutilisation du contrat Security existant (`security-service-openapi.json`) :

- Requête : `AuthorizationDecisionRequest` — `actorId`, `action`,
  `resourceType`, `resourceId`, `scopeType`, `scopeId`, `context` ; règle de
  cohérence `scopeId` obligatoire pour ORGANIZATION/PROJECT, interdit pour
  PLATFORM (`@AssertTrue`).
- Réponse : `AuthorizationDecisionResponse` — `decision` (`ALLOW`/`DENY`),
  `decisionId`, `reasonCode` (codes stables : `ALLOWED`, `MISSING_PERMISSION`,
  `UNKNOWN_ACTION`, `INCOHERENT_SCOPE`, `ACCOUNT_INACTIVE`,
  `ACCOUNT_STATUS_UNAVAILABLE`), `policyVersion`, `evaluatedAt`,
  `correlationId`.
- **Fail closed strict** : `isAllowed()` ne vaut vrai que sur `ALLOW` littéral ;
  toute autre valeur, valeur absente ou indisponibilité ⇒ refus/503.

## 8. Contextes acteur/cible/ressource (`18-033`)

Normalisation unique dans `AuthorizationRequestFactoryProvider` +
`ActorIdResolver` + `DecisionContextFactory` : acteur = `sub` JWT (ou
`actorId` résolu serveur), cible = `resourceType`/`resourceId` métier, portée =
`scopeType`/`scopeId` (`PLATFORM`/`ORGANIZATION`/`PROJECT`/`USER`).

## 9. Restriction & révocation (`18-034`)

- Ingestion des événements Keycloak → `POST /api/v1/internal/session-events`
  (contrat `docs/contrats/synchronisation/catalogue-evenements-keycloak.md` +
  `inbox-evenements.md`) : révocations, suppressions, expirations propagées à
  `user_session`/`session_event`.
- Resynchronisation des permissions : `POST /api/v1/internal/permissions`
  (contrat permissions Security ↔ account).

## 10. Opérations sensibles & challenges (`18-035`)

- Opérations sensibles (cycle de vie compte, admin) : permission explicite +
  décision Security (`@PreAuthorize`/`SecurityDecisionService`) — jamais
  d'auto-autorisation.
- **Challenge Step-Up** : contrat formalisé — `ReasonCode`/réponse Security
  pourront porter un challenge ; la transmission effective relève d'`INC-04/05`
  (POC Keycloak `RISK-05`). En l'état, aucune opération ne contourne la
  décision Security.

## 11. Fail-closed sans récursion (`18-036`)

- `OutboundCallExecutorProvider` : retry borné sur erreurs transitoires,
  **bulkhead** (`Semaphore` par dépendance, `maxConcurrentCalls=16`),
  **circuit breaker** (`failureThreshold=3`, `openDuration=PT30S`, ouvert ⇒
  `503 DEPENDENCY_UNAVAILABLE` immédiat), métriques `aspen.outbound.calls`.
- Aucun endpoint interne n'appelle `SecurityDecisionService`/`SecurityServiceClient`
  (vérifié par gate) — pas de récursion Security→Identity→Security.
- `StartupConfigurationValidator` interdit les clients Identity dans
  l'allowlist interne (double protection anti-récursion).

# Documentation Technique Complète — ASPEN Identity Service (MVP)

> **Package racine** : `fr.ece.security_service` (`com.aspen:identity-service:0.1.0-SNAPSHOT`)  
> **Stack principale** : Java 25 · Spring Boot 4.2.0 · PostgreSQL · Flyway · Spring Security OAuth2 Resource Server · MapStruct 1.6.3 · Springdoc OpenAPI 3.2.1 · Micrometer / Actuator  
> **Statut** : Incréments `I0` → `I6` terminés (`72/72` tests automatisés verts via `.\mvnw.cmd spotless:apply verify`, couverture JaCoCo `88,8 %` lignes / `56,9 %` branches).

---

## 1. Architecture logicielle et graphe de dépendances

Le service suit une architecture modulaire stricte orientée domaine (`Controller` → `Interface Service` → `ServiceProvider` → `Mapper` / `Repository`) avec graphe de dépendances acyclique :

- Un contrôleur REST reste fin, ne manipule que des DTOs et délègue aux interfaces `*Service`.
- Un module n'appelle **jamais** le `Repository` d'un autre module (passage obligatoire par l'interface `*Service` exposant des DTOs sûrs).
- **Aucun appel réseau** (`Keycloak`, `Security Service`) n'est exécuté à l'intérieur d'une transaction SQL : le microservice utilise `TransactionTemplate` en 3 étapes courtes (`PENDING`/`PROCESSING` → appel HTTP hors transaction → persistance finale).

```mermaid
flowchart LR
  configs["configs (Security, OpenAPI, Erreurs, Propriétés, RestClientSupport)"]
  enums["enums (Statuts & Types métier)"]
  audit["audit (AuditService, AuditDataSanitizer, AuditEntry)"]
  identity["identity (UserIdentity, UserContact, /me, /admin/identities)"]
  keycloak["keycloak (KeycloakAdminService, client_credentials)"]
  integration_sec["integration/security (SecurityDecisionService)"]
  integration_pm["integration/project (ProjectMembershipService)"]
  account["account (Orchestration création, email, cycle de vie, reprise)"]

  audit --> configs
  audit --> enums
  identity --> configs
  identity --> enums
  identity --> audit
  keycloak --> configs
  keycloak --> enums
  integration_sec --> configs
  integration_pm --> configs
  account --> configs
  account --> enums
  account --> audit
  account --> identity
  account --> keycloak
  account --> integration_sec
```

---

## 2. Socle transverse (`fr.ece.security_service.configs` & `Application`)

### 2.1 Bootstrap & Horloge
- **`Application`** (`Application.java`) : point d'entrée `@SpringBootApplication` et `@ConfigurationPropertiesScan` activant les `record`s `@ConfigurationProperties`.
- **`TimeConfig`** (`configs/jpa/TimeConfig.java`) : expose le bean `Clock.systemUTC()` utilisé pour tous les horodatages `TIMESTAMPTZ` en UTC.

### 2.2 Propriétés externalisées (`configs/properties/`)
- **`AspenServiceProperties`** (`aspen.service`) : `name` (`identity-service`), `version` (`1.0.0`).
- **`SecurityProperties`** (`aspen.security`) :
  - `swaggerPublic` (`false` par défaut, `true` en profil `local`).
  - `jwt.audience` (`${KEYCLOAK_AUDIENCE:}`).
  - `cors.allowedOrigins` (`${CORS_ALLOWED_ORIGINS:}`).
- **`AspenIntegrationsProperties`** (`aspen.integrations`) :
  - `keycloak` : `baseUrl`, `realm`, `admin.clientId`, `admin.clientSecret`, `connectionTimeout` (`3000 ms` par défaut), `readTimeout` (`5000 ms` par défaut).
  - `securityService` & `projectManagementService` : `baseUrl`, `connectionTimeout` (`3000 ms`), `readTimeout` (`5000 ms`).
- **`AspenOperationsProperties`** (`aspen.operations.retry`) : `maxAttempts` (`3`), `initialInterval` (`1000 ms`), `multiplier` (`2.0`).
- **`AspenAccountProperties`** (`aspen.account`) : `defaultStatus` (`PENDING_VERIFICATION`), `emailVerificationRequired` (`true`), `deletionGracePeriod` (`P30D`).
- **`AspenAuditProperties`** (`aspen.audit`) : `enabled` (`true`), `retention` (`P1095D`, soit 3 ans).

### 2.3 Sécurité HTTP, Filtres & Utilitaires Web (`configs/security/`, `configs/web/`)

| Composant | Rôle des méthodes |
|---|---|
| **`CorrelationIdFilter`** | `doFilterInternal(...)` extrait ou génère (`UUID`) l'en-tête `X-Correlation-Id` via `sanitizeOrGenerate(...)` (`^[a-zA-Z0-9._-]{1,100}$`), alimente le MDC SLF4J (`traceId`), l'attribut requête et l'en-tête de réponse.<br>`resolveTraceId(request)` lit le MDC puis l'attribut requête (ou génère un UUID de secours). |
| **`SecurityConfig`** | `securityFilterChain(http)` configure l'API en `STATELESS`, CSRF désactivé, CORS activé, routes `/actuator/health/**` publiques (`Swagger` public uniquement si `aspen.security.swagger-public=true`), OAuth2 Resource Server JWT + handlers JSON `401`/`403`, et insère `ActiveAccountFilter` après `BearerTokenAuthenticationFilter`.<br>`corsConfigurationSource()` applique la liste blanche stricte d'origines (`allowCredentials = false`).<br>`jwtDecoder(...)` construit `NimbusJwtDecoder` avec validation d'émetteur (`iss`) + `AudienceJwtValidator`. |
| **`AudienceJwtValidator`** | `validate(Jwt jwt)` vérifie la présence de `expectedAudience` dans le claim `aud` du JWT (tolère une audience vide en configuration de dev avec log d'alerte au démarrage). |
| **`ActiveAccountChecker`** & **`ActiveAccountFilter`** | `ActiveAccountFilter.doFilterInternal(...)` intercepte toute requête authentifiée hors `/api/v1/identities/me` : appelle `activeAccountChecker.isAccountBlocked(subject)` et rejette en `403 PERMISSION_DENIED` si le compte local n'est pas `ACTIVE`. |
| **`RestAuthenticationEntryPoint`** & **`RestAccessDeniedHandler`** | Sérialisent respectivement les réponses JSON `401 AUTHENTICATION_REQUIRED` et `403 PERMISSION_DENIED` au format `ApiErrorResponse` avec `traceId`. |
| **`RestClientSupport`** | `buildRestClient(baseUrl, connectionTimeoutMs, readTimeoutMs)` instancie un `RestClient` adossé à `HttpClient` forcé en `HTTP_1_1` avec timeouts explicites de connexion et lecture. |
| **`PageResponse<T>`** | `from(Page<T>)` encapsule `content`, `page`, `size`, `totalElements`, `totalPages`. |
| **`OpenApiConfig`** | `identityServiceOpenApi(serviceProperties)` déclare les métadonnées OpenAPI, les tags et le schéma de sécurité `bearerAuth` (`HTTP` bearer `JWT`). |

### 2.4 Parcours complet d'authentification et d'autorisation d'un utilisateur `ACTIVE`

Dans cette architecture, **Identity Service ne gère ni formulaire de connexion, ni mot de passe, ni émission/rafraîchissement de JWT** (aucun endpoint `/api/auth/*` ni `UserDetailsService`). Le microservice agit exclusivement comme **OAuth2 Resource Server stateless** en s'appuyant sur **Keycloak** (identité/authentification) et **Security Service** (permissions RBAC).

#### Diagramme de séquence bout en bout

```mermaid
sequenceDiagram
    autonumber
    actor User as Utilisateur déjà enregistré (ACTIVE)
    participant KC as Keycloak (OIDC / JWKS)
    participant SecFilter as Spring Security & ActiveAccountFilter
    participant IdentitySvc as UserIdentityServiceProvider
    participant SecSvc as SecurityDecisionServiceProvider
    participant Ctrl as Contrôleur REST (/api/v1)

    User->>KC: Authentification OIDC (credentials / PKCE)
    KC-->>User: Access Token JWT signé RS256 (sub, iss, aud, exp)

    User->>SecFilter: Requête HTTP + Authorization Bearer JWT (+ X-Correlation-Id)
    SecFilter->>SecFilter: CorrelationIdFilter place traceId dans MDC et en-tête
    SecFilter->>KC: NimbusJwtDecoder valide signature via JWKS + iss + exp
    SecFilter->>SecFilter: AudienceJwtValidator vérifie claim aud (si configuré)
    alt JWT absent, expiré, mauvaise signature, mauvais iss ou aud
        SecFilter-->>User: 401 AUTHENTICATION_REQUIRED (RestAuthenticationEntryPoint)
    end

    Note over SecFilter,IdentitySvc: Étape exécutée juste après BearerTokenAuthenticationFilter
    alt URI != /api/v1/identities/me
        SecFilter->>IdentitySvc: activeAccountChecker.isAccountBlocked(jwt.sub)
        IdentitySvc-->>SecFilter: findByKeycloakUserId(sub) → status != ACTIVE ?
        alt Compte local présent avec statut != ACTIVE
            SecFilter-->>User: 403 PERMISSION_DENIED (RestAccessDeniedHandler)
        end
    end

    alt Endpoint personnel (/me, /me/contacts, /me/email)
        SecFilter->>Ctrl: Passe le JwtAuthenticationToken
        Ctrl->>IdentitySvc: findActiveBySubjectOrThrow(jwt.sub)
        alt Compte absent en base
            IdentitySvc-->>User: 404 IDENTITY_NOT_FOUND
        else Compte avec statut != ACTIVE (ex: PENDING_VERIFICATION, SUSPENDED)
            IdentitySvc-->>User: 403 PERMISSION_DENIED
        else Compte ACTIVE trouvé
            IdentitySvc-->>Ctrl: Profil/Vue interne résolu via sub
            Ctrl-->>User: 200 OK / 201 Created / 204 No Content
        end
    else Endpoint sensible ou admin (@PreAuthorize)
        SecFilter->>SecSvc: @PreAuthorize hasPermission(auth, permission, resourceId)
        SecSvc->>SecSvc: POST {SECURITY_SERVICE_URL}/api/v1/authorize (retries transitoires)
        alt Security Service indisponible ou réponse invalide (fail-closed)
            SecSvc-->>User: 503 DEPENDENCY_UNAVAILABLE
        else allowed == false
            SecSvc-->>User: 403 PERMISSION_DENIED
        else allowed == true
            SecSvc->>Ctrl: Autorisation accordée
            Ctrl-->>User: Réponse métier HTTP
        end
    end
```

#### Détail technique de chaque maillon

1. **Émission du jeton côté Keycloak (hors microservice)** :
   - L'utilisateur se connecte directement sur Keycloak (realm `KEYCLOAK_REALM`). Keycloak vérifie le mot de passe / MFA et génère un **JWT RS256** contenant le claim **`sub`** (identifiant unique côté Keycloak correspondant à `user_identity.keycloak_user_id`), **`iss`** (`KEYCLOAK_ISSUER_URI`), **`aud`** et **`exp`**.
2. **Validation cryptographique et des claims dans `SecurityConfig`** :
   - `SecurityFilterChain` fonctionne en `SessionCreationPolicy.STATELESS` sans session ni CSRF.
   - `NimbusJwtDecoder` (`SecurityConfig.jwtDecoder`) télécharge/met en cache les clés publiques depuis `KEYCLOAK_JWK_SET_URI` et exécute `DelegatingOAuth2TokenValidator` :
     - `JwtValidators.createDefaultWithIssuer(issuerUri)` vérifie la signature RS256, `exp`, `nbf` et l'égalité stricte de `iss`.
     - `AudienceJwtValidator.validate(Jwt)` exige la présence de `aspen.security.jwt.audience` (`KEYCLOAK_AUDIENCE`) dans `jwt.getAudience()` dès qu'elle est configurée.
   - Tout échec à ce stade déclenche `RestAuthenticationEntryPoint` → **`401 AUTHENTICATION_REQUIRED`**.
3. **Vérification du statut applicatif local `ACTIVE` (`ActiveAccountFilter` + `UserIdentityServiceProvider`)** :
   - Immédiatement après `BearerTokenAuthenticationFilter`, `ActiveAccountFilter` lit `jwt.getSubject()` (`sub`).
   - Sur toutes les routes authentifiées sauf exactement `GET/PATCH /api/v1/identities/me`, il appelle `ActiveAccountChecker.isAccountBlocked(sub)` implémenté par `UserIdentityServiceProvider.isAccountBlockedBySubject(sub)` (`findByKeycloakUserId(sub)`).
     - Si le compte local existe et que `status != AccountStatus.ACTIVE` (`PENDING_VERIFICATION`, `SUSPENDED`, `DISABLED`, `DELETED`, `ANONYMIZED`), la requête est immédiatement bloquée par `RestAccessDeniedHandler` en **`403 PERMISSION_DENIED`**.
     - *Cas particulier d'un jeton technique / admin sans ligne locale dans `user_identity`* : `findByKeycloakUserId` retourne `Optional.empty()` → `isAccountBlocked` retourne `false`, permettant aux comptes de service ou administrateurs centraux d'appeler les endpoints admin si `SecurityDecisionService` les autorise.
   - Sur `/api/v1/identities/me` (contourné par `ActiveAccountFilter` car le chemin exact correspond à `ME_PATH`), c'est **`UserIdentityServiceProvider.findActiveBySubjectOrThrow(sub)`** qui impose `status == AccountStatus.ACTIVE` (sinon **`403 PERMISSION_DENIED`**) et l'existence locale (sinon **`404 IDENTITY_NOT_FOUND`**). Un compte non `ACTIVE` est donc bloqué partout conformément à `DEC-CONF-08`.
4. **Résolution d'identité vs Contrôle RBAC (`@PreAuthorize`)** :
   - **Endpoints `/me`, `/me/contacts`, `/me/email`** : la liaison s'effectue sans appel externe supplémentaire via `jwt.getSubject() == user_identity.keycloak_user_id`.
   - **Endpoints admin / tiers** (`POST /api/v1/identities`, `GET /api/v1/identities/{id}`, `/api/v1/admin/**`, confirmation email) : `@EnableMethodSecurity` exécute `@PreAuthorize("@securityDecisionService.hasPermission(...)")` vers **Security Service** en stratégie **fail-closed** (`403` sur refus, `503 DEPENDENCY_UNAVAILABLE` sur panne réseau/5xx).

#### Matrice de synthèse des rejets d'authentification / autorisation

| Situation détectée | Composant déclencheur | HTTP & Code |
|---|---|---|
| Header `Authorization: Bearer` absent, malformé, expiré, signature/iss/aud invalide | `BearerTokenAuthenticationFilter` / `RestAuthenticationEntryPoint` | `401 AUTHENTICATION_REQUIRED` |
| Compte local présent mais `status != ACTIVE` (hors `/me`) | `ActiveAccountFilter` → `RestAccessDeniedHandler` | `403 PERMISSION_DENIED` |
| Appel `/me` avec compte local non `ACTIVE` | `UserIdentityServiceProvider.findActiveBySubjectOrThrow` | `403 PERMISSION_DENIED` |
| Appel `/me` par un JWT dont le `sub` n'a aucune fiche `user_identity` | `UserIdentityServiceProvider.findActiveBySubjectOrThrow` | `404 IDENTITY_NOT_FOUND` |
| Security Service retourne `allowed: false` | `@PreAuthorize` + `SecurityDecisionService` → `RestAccessDeniedHandler` | `403 PERMISSION_DENIED` |
| Security Service injoignable, timeout ou erreur 5xx après retries | `SecurityDecisionServiceProvider` (`ApiException`) | `503 DEPENDENCY_UNAVAILABLE` |

### 2.5 Gestion centralisée des erreurs (`configs/exception/`)
- **`ErrorCode`** : `VALIDATION_ERROR` (`400`), `AUTHENTICATION_REQUIRED` (`401`), `PERMISSION_DENIED` (`403`), `IDENTITY_NOT_FOUND` (`404`), `RESOURCE_NOT_FOUND` (`404`), `EMAIL_ALREADY_EXISTS` (`409`), `INVALID_STATE_TRANSITION` (`409`), `DEPENDENCY_UNAVAILABLE` (`503`), `INTERNAL_ERROR` (`500`).
- **`ApiException`** : exception métier portant un `ErrorCode`.
- **`ApiErrorResponse`** : record `{timestamp, status, code, message, path, traceId}`.
- **`GlobalExceptionHandler`** (`@RestControllerAdvice`) :
  - `handleApiException` → statut & message contrôlés d'`ApiException`.
  - `handleMethodArgumentNotValid` / `handleConstraintViolation` → agrège les champs invalides en `400 VALIDATION_ERROR`.
  - `handleBadRequest` / `handleUnreadableMessage` → `400 VALIDATION_ERROR`.
  - `handleAuthenticationException` → `401 AUTHENTICATION_REQUIRED`.
  - `handleAccessDeniedException` → `403 PERMISSION_DENIED`.
  - `handleNotFound` → `404 RESOURCE_NOT_FOUND`.
  - `handleUnexpected` → log serveur complet avec `traceId` et réponse générique `500 INTERNAL_ERROR` sans fuite interne.
  - `buildResponse(...)` fabrique le `ResponseEntity<ApiErrorResponse>` horodaté en UTC.

---

## 3. Énumérations métier (`fr.ece.security_service.enums`)

| Enum | Valeurs | Usage |
|---|---|---|
| `AccountStatus` | `PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `DISABLED`, `DELETED`, `ANONYMIZED` | Machine à états de `user_identity.status` et `target_status`. |
| `AccountType` | `STANDARD`, `ADMIN` | Type de compte ASPEN (`user_identity.account_type`). |
| `OperationType` | `CREATE_IDENTITY`, `LINK_KEYCLOAK`, `VERIFY_EMAIL_SYNC`, `CHANGE_EMAIL`, `REVOKE_SESSIONS`, `DISABLE_KEYCLOAK`, `ENABLE_KEYCLOAK` | Nature d'une `account_operation`. |
| `OperationStatus` | `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`, `CANCELLED` | Avancement d'une `account_operation`. |
| `TargetSystem` | `KEYCLOAK`, `SECURITY_SERVICE`, `PROJECT_SERVICE` | Cible externe d'une opération. |
| `ContactType` | `PHONE`, `ALTERNATE_EMAIL` | Catégorie de `user_contact`. |
| `AuditActorType` | `USER`, `SERVICE`, `SYSTEM` | Nature de l'acteur dans `audit_entry`. |
| `AuditResult` | `SUCCESS`, `FAILURE` | Issue de l'action auditée. |

---

## 4. Module `identity` (`fr.ece.security_service.identity`)

### 4.1 Modèle, DTOs, Mapper & Repositories
- **`UserIdentity`** (`entities/UserIdentity.java`, table `user_identity`) : `id` (`UUID`), `keycloakUserId` (unique nullable), `email` (unique normalisé `<= 320`), `pendingEmail` (nullable), `emailVerified`, `firstName`, `lastName`, `phoneNumber`, `status`, `accountType`, `createdAt`, `updatedAt`, `deletedAt`, `anonymizedAt`.
- **`UserContact`** (`entities/UserContact.java`, table `user_contact`) : `id` (`UUID`), `userId` (`UUID` FK vers `user_identity`), `contactType`, `contactValue`, `primary` (`is_primary`), `verifiedAt`, `createdAt`, `updatedAt`.
- **DTOs Request** :
  - `UserIdentityCreateRequest(email, firstName, lastName, phoneNumber, accountType)` — constructeur compact appliquant `strip()` sur `email` avant `@Email` (anti mass-assignment : aucun `status`, `keycloakUserId` ou rôle).
  - `UserIdentityUpdateRequest(firstName, lastName, phoneNumber)` — mise à jour partielle `PATCH /me`.
  - `UserIdentityEmailChangeRequest(newEmail)` — constructeur compact appliquant `strip()` sur `newEmail`.
  - `UserContactCreateRequest(contactType, contactValue, primary)`.
- **DTOs Response** :
  - `UserIdentityResponse` — vue publique sans `keycloakUserId`, `deletedAt` ni `anonymizedAt`, avec helper `withOperationId(UUID)`.
  - `UserIdentityAccountView` — vue interne inter-modules (`id`, `keycloakUserId`, `email`, `pendingEmail`, `emailVerified`, `firstName`, `lastName`, `status`, `deletedAt`).
  - `UserContactResponse(id, contactType, contactValue, primary, verifiedAt, createdAt, updatedAt)`.
- **Mappers** : `UserIdentityMapper` (`toEntity`, `toResponse`, `toAccountView`) et `UserContactMapper` (`toResponse`).
- **Repositories** :
  - `UserIdentityRepository` (`JpaRepository` + `JpaSpecificationExecutor`) : `existsByEmail`, `findByEmail`, `findByKeycloakUserId`.
  - `UserContactRepository` (`JpaRepository`) : `findByUserIdOrderByCreatedAtAsc`, `findByIdAndUserId`.

### 4.2 Détail des fonctions des Services (`identity/services/providers/`)

#### `UserIdentityServiceProvider` (`implements UserIdentityService, ActiveAccountChecker`)
| Fonction | Visibilité / Tx | Rôle exact |
|---|---|---|
| `create(request)` | Public / `@Transactional` | Normalise l'email (`strip` + minuscules), vérifie l'unicité (`EMAIL_ALREADY_EXISTS`), mappe vers `UserIdentity` en forçant `PENDING_VERIFICATION`, `emailVerified=false`, `STANDARD` par défaut, persiste via `saveAndFlush` et traduit toute `DataIntegrityViolationException` en `409 EMAIL_ALREADY_EXISTS`. |
| `getByKeycloakSubject(keycloakUserId)` | Public / `readOnly` | Résout l'identité active liée au `sub` JWT via `findActiveBySubjectOrThrow` et retourne `UserIdentityResponse`. |
| `updateProfileByKeycloakSubject(keycloakUserId, request)` | Public / `@Transactional` | Met à jour sélectivement `firstName`, `lastName`, `phoneNumber` d'un utilisateur `ACTIVE` ; en cas de modification effective, persiste, journalise un audit `PROFILE_UPDATE` via `AuditService.recordSuccess` et retourne le DTO mis à jour. |
| `getById(identityId)` | Public / `readOnly` | Charge une identité par UUID (`findIdentityOrThrow` → `404 IDENTITY_NOT_FOUND`) et la mappe en `UserIdentityResponse`. |
| `searchIdentities(status, accountType, emailQuery, page, size, sortParam)` | Public / `readOnly` | Recherche paginée par `Specification` JPA (filtres exacts `status` & `accountType`, `LIKE` échappé sur `email` normalisé), page bornée `[0..N]`, taille bornée `[1..100]` (`20` par défaut), tri via `parseSort`. |
| `getAccountViewById(identityId)` | Public / `readOnly` | Retourne la projection interne `UserIdentityAccountView` (incluant `keycloakUserId` et `deletedAt`) pour le module `account`. |
| `getActiveAccountViewByKeycloakSubject(keycloakUserId)` | Public / `readOnly` | Retourne `UserIdentityAccountView` uniquement si le sujet correspond à un compte existant `ACTIVE`. |
| `existsByNormalizedEmail(normalizedEmail)` | Public / `readOnly` | Vérifie l'existence en base d'un email après canonicalisation. |
| `linkKeycloakUserId(identityId, keycloakUserId)` | Public / `@Transactional` | Associe `keycloakUserId` de façon idempotente (tolère la reliaison du même ID ; rejette `409 INVALID_STATE_TRANSITION` si lié à un autre utilisateur ou si l'ID Keycloak est déjà pris en base). |
| `activateAfterEmailVerification(identityId)` | Public / `@Transactional` | Passe `PENDING_VERIFICATION` → `ACTIVE` avec `emailVerified=true` (idempotent si déjà `ACTIVE` et vérifié ; refuse sinon ou si `keycloakUserId` absent). |
| `applyLifecycleTransition(identityId, targetStatus, deletedAt)` | Public / `@Transactional` | Applique le nouveau `AccountStatus` en base et positionne `deletedAt` uniquement lorsque `targetStatus == DELETED` (`null` lors d'une réactivation). |
| `markPendingEmail(identityId, normalizedPendingEmail)` | Public / `@Transactional` | Vérifie que le compte est `ACTIVE`, enregistre `pendingEmail` normalisé sans altérer l'email actif courant. |
| `applyVerifiedEmailChange(identityId, normalizedNewEmail)` | Public / `@Transactional` | Vérifie `ACTIVE` et unicité du nouvel email, remplace `email`, efface `pendingEmail`, force `emailVerified=true`. |
| `isAccountBlockedBySubject(keycloakUserId)` | Public / `readOnly` | Retourne `true` si le sujet Keycloak existe localement et que son statut ≠ `ACTIVE` (`false` si absent ou `ACTIVE`). |
| `isAccountBlocked(keycloakSubject)` | Public / `readOnly` | Implémentation du SPI `ActiveAccountChecker` déléguant à `isAccountBlockedBySubject`. |
| `parseSort(sortParam)` | Privée | Valide le champ de tri contre la liste blanche (`createdAt`, `updatedAt`, `email`, `status`, `firstName`, `lastName`) et la direction (`ASC`/`DESC`) ; rejette `400 VALIDATION_ERROR` sinon. |
| `findActiveBySubjectOrThrow(keycloakUserId)` | Privée | Lève `401` si `sub` vide, `404` si identité absente, `403` si statut ≠ `ACTIVE`. |
| `findIdentityOrThrow(identityId)` | Privée | Lève `404 IDENTITY_NOT_FOUND` si l'UUID n'existe pas. |
| `normalizeEmail`, `normalizeOptional`, `escapeLike` | Privées statiques | Canonicalisent emails (`strip().toLowerCase(Locale.ROOT)`), champs optionnels (chaîne vide → `null`) et jokers SQL `\`, `%`, `_`. |

#### `UserContactServiceProvider` (`implements UserContactService`)
| Fonction | Visibilité / Tx | Rôle exact |
|---|---|---|
| `listByKeycloakSubject(keycloakSubject)` | Public / `readOnly` | Charge l'identité active du porteur du JWT et liste ses `UserContact` triés par `createdAt` croissant. |
| `addByKeycloakSubject(keycloakSubject, request)` | Public / `@Transactional` | Normalise/valide la coordonnée (`normalizeAndValidateValue`), crée le `UserContact` pour l'identité active et traduit les doublons uniques en `409 INVALID_STATE_TRANSITION`. |
| `deleteByKeycloakSubject(keycloakSubject, contactId)` | Public / `@Transactional` | Supprime un contact appartenant strictement au porteur du JWT (`findByIdAndUserId` → sinon `404 RESOURCE_NOT_FOUND`). |
| `normalizeAndValidateValue(contactType, rawValue)` | Privée statique | Applique les règles regex selon `ALTERNATE_EMAIL` (minuscules) ou `PHONE` (`^[+0-9().\-\s]{6,30}$`). |

### 4.3 Contrôleurs `identity`
- **`UserIdentityRestController`** (`/api/v1`) : `getMe` (`GET /identities/me`), `updateMe` (`PATCH /identities/me`), `getById` (`GET /identities/{id}`, `@PreAuthorize USER_READ`), `listAdminIdentities` (`GET /admin/identities`, `@PreAuthorize USER_LIST`).
- **`UserContactRestController`** (`/api/v1/identities/me/contacts`) : `listMyContacts` (`GET`), `addMyContact` (`POST`), `deleteMyContact` (`DELETE /{contactId}`).

---

## 5. Module `account` (`fr.ece.security_service.account`)

### 5.1 Modèle, DTOs, Mapper & Repositories
- **`AccountLifecycleHistory`** (`account_lifecycle_history`) : `id`, `userId`, `previousStatus`, `newStatus`, `reason`, `changedBy`, `changedAt`, `correlationId`.
- **`AccountOperation`** (`account_operation`) : `id`, `userId`, `operationType`, `targetSystem`, `targetStatus`, `status`, `attemptCount`, `idempotencyKey`, `requestHash`, `correlationId`, `lastErrorCode`, `lastErrorMessage`, `createdAt`, `updatedAt`, `nextRetryAt`, `completedAt`.
- **DTOs & Mapper** : `AccountLifecycleActionRequest(reason)` (max 500 car.), `AccountOperationResponse`, `AccountOperationMapper.toResponse`.
- **Repositories** :
  - `AccountLifecycleHistoryRepository` (`JpaRepository`) : `findByUserIdOrderByChangedAtAsc`.
  - `AccountOperationRepository` (`JpaRepository` + `JpaSpecificationExecutor`) : `findByOperationTypeAndIdempotencyKey`, `findByUserIdOrderByCreatedAtAsc`, `findByIdForUpdateSkipLocked` (`SELECT * FROM account_operation WHERE id = :id FOR UPDATE SKIP LOCKED` en SQL natif PostgreSQL).

### 5.2 Détail des fonctions des Services (`account/services/providers/`)

#### `AccountOperationServiceProvider` (`implements AccountOperationService`)
| Fonction | Rôle exact |
|---|---|
| `createIdentityAndLinkKeycloak(request, idempotencyKeyHeader, actorSubject, correlationId)` | Orchestre la création en 3 étapes sans appel réseau en SQL : vérifie le rejeu idempotent (`Idempotency-Key` + `request_hash`), crée localement `UserIdentity` (`PENDING_VERIFICATION`) + `AccountLifecycleHistory` + `AccountOperation` (`PENDING`) en transaction courte (avec rattrapage de race condition sur clé d'idempotence et métrique `aspen.identity.creations`), puis appelle `executeKeycloakLinkStep`. |
| `retryCreateIdentityOperation(operationId)` | Réclame une opération `CREATE_IDENTITY` éligible (`claimRetryOperation`) et relance `executeKeycloakLinkStep`. |
| `searchOperations(status, operationType, from, to, page, size, sortParam)` | (`@Transactional(readOnly = true)`) Recherche paginée/filtrée des opérations admin (taille max `100`, tri allowlisté : `createdAt`, `updatedAt`, `status`, `operationType`, `attemptCount`). |
| `retryOperation(operationId, actorSubject, correlationId)` | Reprise manuelle admin (`OPERATION_RETRY`) pour `CREATE_IDENTITY`, `DISABLE_KEYCLOAK`, `ENABLE_KEYCLOAK`, `REVOKE_SESSIONS` : verrouille via `claimRetryOperation`, exécute le rattrapage Keycloak puis la finalisation locale, incrémente `aspen.account.operations.retries` et retourne `AccountOperationResponse`. |
| `claimRetryOperation(operationId, supportedTypes)` | Transaction courte exécutant `findByIdForUpdateSkipLocked` : distingue absence (`404`) d'un verrou concurrent (`409`), vérifie le type supporté, le statut `FAILED` avec `nextRetryAt != null` et le plafond `maxAttempts`, passe l'opération à `PROCESSING` et incrémente `attemptCount`. |
| `executeLifecycleOperationRetry(claimed, actor, correlationId)` | Hors transaction SQL, rejoue l'appel Keycloak correspondant (`setUserEnabled(true/false)`, `revokeSessions`) ; en échec, passe l'opération à `FAILED` + audit `REQUIRES_NEW` (`OPERATION_RETRY`) ; en succès, applique la transition locale manquante si `targetStatus != identity.status()`, historise dans `AccountLifecycleHistory`, passe l'opération à `COMPLETED` et audite le succès. |
| `handleIdempotentReplay(existing, requestHash, actor, correlationId)` | Vérifie la concordance du `requestHash` SHA-256 (`409` si différent), retourne le résultat existant si `COMPLETED`, bloque si `PROCESSING` ou non rejouable, ou relance le step Keycloak si récupérable et sous `maxAttempts`. |
| `executeKeycloakLinkStep(operationId, identityId, actor, correlationId, auditAction)` | Passe l'opération en `PROCESSING` en tx courte ; si `keycloakUserId` est déjà lié localement, finalise via `completeOperationInShortTx` ; sinon exécute `resolveOrCreateKeycloakUser` + `sendVerifyEmail` hors transaction ; gère séparément les erreurs Keycloak (`KeycloakOperationException`), métier (`ApiException`) et de persistance post-Keycloak (`LOCAL_PERSISTENCE_ERROR` récupérable) avec marquage `FAILED` + `auditService.recordFailure` + métrique. |
| `resolveOrCreateKeycloakUser(identity)` | Recherche d'abord dans Keycloak par `aspenIdentityId` (anti-doublon `DEC-OPEN-02`), crée sinon l'utilisateur, et en cas de `409` Keycloak vérifie par email si l'entrée porte le même `aspenIdentityId` avant de réconcilier ou lever `409 EMAIL_ALREADY_EXISTS`. |
| `completeOperationInShortTx(...)` | Transaction courte liant `keycloakUserId`, clôturant `AccountOperation` à `COMPLETED`, enregistrant l'audit de succès et incrémentant `aspen.identity.creations{outcome=success}`. |
| `markOperationFailed(...)` / `markOperationFailedSafely(...)` | Marque l'opération `FAILED` avec `lastErrorCode`, message tronqué à `500` car. et `nextRetryAt` backoff si erreur transitoire sous `maxAttempts`. |
| `computeNextRetryAt`, `parseSort`, `resolveIdempotencyKey`, `computeRequestHash`, `truncate` | Calcul exponentiel `initialInterval * multiplier^(attempt-1)`, validation de tri, résolution d'idempotence (`<= 150` car.) et hash SHA-256 du payload. |

#### `AccountLifecycleServiceProvider` (`implements AccountLifecycleService`)
| Fonction | Rôle exact |
|---|---|
| `suspend(identityId, reason, idempotencyKey, actor, correlationId)` | Exige un motif non vide (`400 VALIDATION_ERROR`) et déclenche `executeTransition(..., SUSPENDED, DISABLE_KEYCLOAK, ...)`. |
| `reactivate(identityId, reason, idempotencyKey, actor, correlationId)` | Motif par défaut `"Administrative reactivation"`, déclenche `executeTransition(..., ACTIVE, ENABLE_KEYCLOAK, ...)`. |
| `disable(identityId, reason, idempotencyKey, actor, correlationId)` | Motif par défaut `"Administrative disablement"`, déclenche `executeTransition(..., DISABLED, DISABLE_KEYCLOAK, ...)`. |
| `softDelete(identityId, reason, idempotencyKey, actor, correlationId)` | Mode SAFE DELETE (`DEC-CONF-07`) sans suppression SQL : déclenche `executeTransition(..., DELETED, DISABLE_KEYCLOAK, ...)`. |
| `executeTransition(...)` | Vérifie l'idempotence (`Idempotency-Key` + `requestHash`), valide la transition (`validateTransition`), crée `AccountOperation` (`PROCESSING`, `targetStatus`) en tx courte, appelle Keycloak hors tx (`setUserEnabled(true)` ou `setUserEnabled(false)` + `revokeSessions`), puis applique en tx courte la transition `user_identity`, l'historique `AccountLifecycleHistory`, la clôture `COMPLETED` de l'opération et l'audit `SUCCESS`/`FAILURE` + métrique `aspen.identity.lifecycle.transitions`. |
| `validateTransition(current, targetStatus, now)` | Applique la matrice stricte d'états : interdit tout changement depuis `ANONYMIZED` ou vers le même état ; autorise `SUSPENDED` depuis `ACTIVE`, `DISABLED` depuis `{PENDING_VERIFICATION, ACTIVE, SUSPENDED}`, `DELETED` depuis `{PENDING_VERIFICATION, ACTIVE, SUSPENDED, DISABLED}`, et `ACTIVE` depuis `{SUSPENDED, DISABLED}` ou `DELETED` uniquement dans la période de grâce `accountProperties.deletionGracePeriod()` (`P30D`). |
| `markOperationFailed(...)` | Passe l'opération à `FAILED` avec `nextRetryAt` si transitoire. |
| `resolveIdempotencyKey`, `computeRequestHash`, `auditActionFor`, `truncate` | Utilitaires d'idempotence, hash SHA-256, mapping action d'audit (`ACCOUNT_SUSPEND`, `ACCOUNT_REACTIVATE`, `ACCOUNT_DISABLE`, `ACCOUNT_SOFT_DELETE`) et troncature. |

#### `EmailVerificationConfirmationServiceProvider` (`implements EmailVerificationConfirmationService`)
| Fonction | Rôle exact |
|---|---|
| `confirmEmailVerification(identityId, actorSubject, correlationId)` | Vérifie que le compte est `PENDING_VERIFICATION` et lié à Keycloak (idempotent si déjà `ACTIVE` + vérifié), interroge Keycloak (`findById`) hors transaction SQL : si `emailVerified == false`, incrémente la métrique d'échec et lève `409 INVALID_STATE_TRANSITION` ; sinon, active en tx courte, historise `PENDING_VERIFICATION → ACTIVE`, crée une opération `VERIFY_EMAIL_SYNC` `COMPLETED`, audite `EMAIL_VERIFICATION_CONFIRM` et incrémente `aspen.identity.lifecycle.transitions`. |

#### `EmailChangeServiceProvider` (`implements EmailChangeService`)
| Fonction | Rôle exact |
|---|---|
| `initiateEmailChange(keycloakSubject, request, correlationId)` | Normalise `newEmail`, vérifie que le compte est `ACTIVE`, que `newEmail` diffère de l'email actif et est disponible en base ; crée `AccountOperation` (`CHANGE_EMAIL`, `PROCESSING`) en tx courte ; appelle `keycloakAdminService.initiateEmailChange` hors tx ; en cas d'échec, marque `FAILED`, audite `EMAIL_CHANGE_INITIATE` en `REQUIRES_NEW` et incrémente `aspen.identity.email.changes` (`failure`) ; en succès, marque `pendingEmail` (sans écraser `email`), clôture l'opération, audite et incrémente `aspen.identity.email.changes` (`success`). |
| `confirmEmailChange(keycloakSubject, correlationId)` | Vérifie la présence de `pendingEmail` sur le compte `ACTIVE`, interroge Keycloak (`findById`) hors tx et exige `emailVerified == true` et `kcUser.email == pendingEmail` ; applique ensuite en tx courte le nouvel email actif, efface `pendingEmail`, crée une opération `VERIFY_EMAIL_SYNC` `COMPLETED`, audite `EMAIL_CHANGE_CONFIRM` et incrémente `aspen.identity.email.changes`. |
| `markOperationFailed(operationId, ex)` | Enregistre l'échec Keycloak sur l'`AccountOperation` avec `nextRetryAt` si transitoire. |

### 5.3 Contrôleurs `account`
- **`AccountOperationRestController`** (`/api/v1/identities`) : `create` (`POST`, `USER_CREATE`), `confirmEmailVerification` (`POST /{id}/email-verification/confirmation`, `USER_ENABLE`), `initiateMyEmailChange` (`PATCH /me/email`), `confirmMyEmailChange` (`POST /me/email/confirmation`).
- **`AccountLifecycleRestController`** (`/api/v1/admin/identities`) : `suspend` (`POST /{id}/suspension`, `USER_SUSPEND`), `reactivate` (`POST /{id}/reactivation`, `USER_ENABLE`), `disable` (`POST /{id}/disable`, `USER_DISABLE`), `softDelete` (`DELETE /{id}`, `USER_DELETE`).
- **`AdminAccountOperationRestController`** (`/api/v1/admin/account-operations`) : `listOperations` (`GET`, `ACCOUNT_OPERATION_READ`), `retryOperation` (`POST /{id}/retry`, `ACCOUNT_OPERATION_RETRY`).

---

## 6. Module `keycloak` (`fr.ece.security_service.keycloak`)

- **DTOs & Exception** :
  - `KeycloakCreateUserRequest(aspenIdentityId, email, firstName, lastName)`
  - `KeycloakUserRepresentation(id, username, email, emailVerified, enabled, firstName, lastName, attributes)` avec helpers null-safe `isEmailVerified()`, `isEnabled()` et `aspenIdentityId()`.
  - `KeycloakOperationException` : étend `ApiException` en portant `transientError` (retryable) et `safeCode` (jamais de détails bruts ni de jetons).

### `KeycloakAdminServiceProvider` (`implements KeycloakAdminService`)
| Fonction | Rôle exact |
|---|---|
| `createUser(request)` | `POST /admin/realms/{realm}/users` avec `enabled=true`, `emailVerified=false`, `requiredActions=["VERIFY_EMAIL"]` et attribut `aspenIdentityId` ; extrait l'ID depuis le header `Location` ou bascule sur `findByAspenIdentityId`. |
| `findByAspenIdentityId(aspenIdentityId)` | `GET .../users?q=aspenIdentityId:{id}&exact=true` avec filtrage exact côté client. |
| `findByEmail(normalizedEmail)` | `GET .../users?email={email}&exact=true` avec filtrage insensible à la casse. |
| `findById(keycloakUserId)` | `GET .../users/{id}` retournant `Optional.empty()` sur `KEYCLOAK_NOT_FOUND` (`404`). |
| `sendVerifyEmail(keycloakUserId)` | `PUT .../users/{id}/send-verify-email`. |
| `initiateEmailChange(keycloakUserId, newEmail)` | `PUT .../users/{id}` mettant à jour `username`/`email`, `emailVerified=false`, `requiredActions=["VERIFY_EMAIL"]`, suivi de `sendVerifyEmail`. |
| `setUserEnabled(keycloakUserId, enabled)` | `PUT .../users/{id}` mettant à jour `{"enabled": ...}`. |
| `revokeSessions(keycloakUserId)` | `POST .../users/{id}/logout`. |
| `executeWithAdminToken(operation, call)` | Exécute `call` avec le token admin courant ; sur HTTP `401`, force un unique renouvellement de token et retente ; mesure la latence via `recordTimedCall`. |
| `recordTimedCall(operation, supplier)` | Enregistre un `Timer` Micrometer `aspen.keycloak.calls` tagué `operation` et `outcome` (`success` / `failure`). |
| `getAdminAccessToken(forceRefresh)` | Cache thread-safe (`volatile CachedToken` + `ReentrantLock` double-checked locking) avec marge de sécurité de `30 s` avant expiration ; authentification `client_credentials` sans jamais journaliser `client_secret` ni `access_token`. |
| `mapHttpException` / `mapNetworkException` | Traduit `409` → `EMAIL_ALREADY_EXISTS` (non transitoire), `404` → `IDENTITY_NOT_FOUND` (non transitoire), `429`/`5xx`/réseau → `DEPENDENCY_UNAVAILABLE` (`transientError = true`). |

---

## 7. Module `audit` (`fr.ece.security_service.audit`)

- **`AuditEntry`** (`entities/AuditEntry.java`, table `audit_entry`) : `id`, `actorId`, `actorType`, `action`, `targetType`, `targetId`, `result`, `reason`, `beforeData` (`JSONB` via `@JdbcTypeCode(SqlTypes.JSON)`), `afterData` (`JSONB`), `correlationId`, `createdAt`.
- **`AuditRecordCommand`** : DTO d'entrée interne (`actorId`, `actorType`, `action`, `targetType`, `targetId`, `reason`, `beforeData`, `afterData`, `correlationId`).
- **`AuditEntryRepository`** : `JpaRepository<AuditEntry, UUID>` + `findByTargetTypeAndTargetIdOrderByCreatedAtDesc`.

| Composant / Fonction | Rôle exact |
|---|---|
| **`AuditServiceProvider.recordSuccess(command)`** | `@Transactional(propagation = Propagation.REQUIRED)` — enregistre l'entrée d'audit `SUCCESS` dans la transaction métier courante (`saveEntry`). |
| **`AuditServiceProvider.recordFailure(command)`** | `@Transactional(propagation = Propagation.REQUIRES_NEW)` — enregistre l'entrée d'audit `FAILURE` dans une transaction autonome afin qu'elle persiste même si la transaction métier appelante échoue ou effectue un rollback. |
| **`AuditServiceProvider.saveEntry(command, result)`** | Vérifie `auditProperties.enabled()`, normalise `actorId` (`SYSTEM` si vide), expurge texte et snapshots via `AuditDataSanitizer` et persiste via `saveAndFlush`. |
| **`AuditDataSanitizer.sanitizeSnapshot(raw)`** | Ne conserve que les clés de la liste blanche (`id`, `email`, `pendingEmail`, `emailVerified`, `firstName`, `lastName`, `phoneNumber`, `status`, `accountType`, `deletedAt`, `operationType`, `targetSystem`, `targetStatus`, `attemptCount`, `errorCode`) tout en rejetant toute clé contenant un motif interdit (`password`, `token`, `secret`, `authorization`, `credential`, `apikey`, `api_key`, `refresh`). |
| **`AuditDataSanitizer.sanitizeText(rawText, maxLength)`** | Remplace tout jeton `Bearer ...` ou JWT `eyJ...` par `[REDACTED]` et tronque à `maxLength`. |
| **`AuditDataSanitizer.sanitizeValue` / `isForbiddenKey`** | Appliquent l'expurgation récursivement sur les sous-maps/listes et détectent les clés sensibles insensibles à la casse. |

---

## 8. Modules `integration` (`security` & `project`)

### 8.1 `integration/security` (`SecurityDecisionService` & `SecurityDecisionServiceProvider`)
- **DTOs** : `AuthorizationDecisionRequest(subject, permission, resourceId)`, `AuthorizationDecisionResponse(allowed, reason)` avec `isAllowed()` null-safe (`Boolean.TRUE.equals(allowed)`).
- **`SecurityDecisionService.hasPermission(Authentication, permission[, resourceId])`** : méthodes SpEL par défaut utilisées dans `@PreAuthorize` ; vérifient `authentication.isAuthenticated()` et `getName()` puis délèguent à `isAuthorized(...)`.
- **`SecurityDecisionServiceProvider.isAuthorized(subject, permission, resourceId)`** :
  - Retourne `false` si `subject` ou `permission` est vide.
  - Appelle `POST /api/v1/authorize` avec timeouts configurés et retries bornés (backoff exponentiel `sleepBackoff`) uniquement sur `429`, `5xx` ou `ResourceAccessException`.
  - Stratégie **fail-closed** : réponse vide/nulle ou indisponibilité persistante → `ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE)` (`503`), jamais d'autorisation par défaut.
  - Enregistre le `Timer` Micrometer `aspen.security.authorization.checks` (`permission`, `outcome` = `allowed` / `denied` / `error`).
- **`SecurityDecisionServiceProvider.sleepBackoff(delayMs)`** : pause bornée entre tentatives avec restauration du flag d'interruption (`Thread.currentThread().interrupt()`).

### 8.2 `integration/project` (`ProjectMembershipService`)
- **`ProjectMembershipService.ensureOrganizationMembership(identityId, organizationId)`** : interface contractuelle prévue pour l'association organisationnelle vers Project Management Service ; aucune écriture ni appel bloquant n'est activé au MVP (`DEC-OPEN-04`).

---

## 9. Catalogue des Endpoints REST (`/api/v1`)

| Méthode & Chemin | Contrôleur | Autorisation | Rôle |
|---|---|---|---|
| `POST /api/v1/identities` | `AccountOperationRestController` | `USER_CREATE` | Création identité (`PENDING_VERIFICATION`) + compte Keycloak (`Idempotency-Key` supportée). |
| `POST /api/v1/identities/{id}/email-verification/confirmation` | `AccountOperationRestController` | `USER_ENABLE` | Vérifie `emailVerified == true` dans Keycloak et active (`ACTIVE`). |
| `GET /api/v1/identities/me` | `UserIdentityRestController` | JWT + compte `ACTIVE` | Consulte le profil ASPEN résolu depuis le claim `sub`. |
| `PATCH /api/v1/identities/me` | `UserIdentityRestController` | JWT + compte `ACTIVE` | Modifie `firstName`, `lastName`, `phoneNumber`. |
| `PATCH /api/v1/identities/me/email` | `AccountOperationRestController` | JWT + compte `ACTIVE` | Initie le changement d'email dans Keycloak (`pendingEmail` sans écraser `email`). |
| `POST /api/v1/identities/me/email/confirmation` | `AccountOperationRestController` | JWT + compte `ACTIVE` | Applique `pendingEmail` une fois vérifié dans Keycloak. |
| `GET /api/v1/identities/me/contacts` | `UserContactRestController` | JWT + compte `ACTIVE` | Liste les coordonnées complémentaires de l'utilisateur. |
| `POST /api/v1/identities/me/contacts` | `UserContactRestController` | JWT + compte `ACTIVE` | Ajoute un téléphone ou email secondaire (`user_contact`). |
| `DELETE /api/v1/identities/me/contacts/{contactId}` | `UserContactRestController` | JWT + compte `ACTIVE` | Supprime une coordonnée complémentaire du porteur. |
| `GET /api/v1/identities/{id}` | `UserIdentityRestController` | `USER_READ` | Consulte une identité tierce par UUID. |
| `GET /api/v1/admin/identities` | `UserIdentityRestController` | `USER_LIST` | Liste paginée (`size <= 100`) avec filtres `status`, `accountType`, `email`, `sort`. |
| `POST /api/v1/admin/identities/{id}/suspension` | `AccountLifecycleRestController` | `USER_SUSPEND` | Suspend un compte `ACTIVE` (`reason` obligatoire) + révocation sessions Keycloak. |
| `POST /api/v1/admin/identities/{id}/reactivation` | `AccountLifecycleRestController` | `USER_ENABLE` | Réactive `SUSPENDED`/`DISABLED` ou `DELETED` (dans `P30D`). |
| `POST /api/v1/admin/identities/{id}/disable` | `AccountLifecycleRestController` | `USER_DISABLE` | Désactive administrativement + révocation Keycloak. |
| `DELETE /api/v1/admin/identities/{id}` | `AccountLifecycleRestController` | `USER_DELETE` | Suppression logique SAFE DELETE (`DELETED` + `deleted_at`) sans effacement SQL. |
| `GET /api/v1/admin/account-operations` | `AdminAccountOperationRestController` | `ACCOUNT_OPERATION_READ` | Liste/filtre les opérations (`status`, `operationType`, `from`, `to`). |
| `POST /api/v1/admin/account-operations/{id}/retry` | `AdminAccountOperationRestController` | `ACCOUNT_OPERATION_RETRY` | Relance verrouillée (`FOR UPDATE SKIP LOCKED`) d'une opération récupérable. |

---

## 10. Schéma PostgreSQL & Migrations Flyway

| Migration | Contenu SQL |
|---|---|
| `V1__init_baseline.sql` | Baseline initiale Flyway. |
| `V2__create_user_identity.sql` | Table `user_identity` (`UUID` PK, `email` unique normalisé via `CHECK`, `keycloak_user_id` unique nullable, contraintes `status` / `account_type`, index sur `status` et `created_at`). |
| `V3__create_account_lifecycle_and_operation.sql` | Tables `account_lifecycle_history` (FK `user_identity`, index `(user_id, changed_at)`) et `account_operation` (FK `user_identity`, `CHECK attempt_count >= 0`, `UNIQUE (operation_type, idempotency_key)`, index `(status, next_retry_at)`). |
| `V4__create_user_contact_and_email_change_op.sql` | Table `user_contact` (`UNIQUE (user_id, contact_type, contact_value)`, index `user_id`), ajout `pending_email` normalisé sur `user_identity`, ajout de `CHANGE_EMAIL` à `chk_account_operation_type`. |
| `V5__create_audit_entry_and_operation_retry_support.sql` | Table `audit_entry` (`before_data`/`after_data` en `JSONB`, index `(target_type, target_id, created_at)`), ajout de `target_status` sur `account_operation`. |

# Journal de Développement — ASPEN Identity Service

## `[2026-12-15]` — Phase 0 : Initialisation, Indexation, Analyse Différentielle & Baseline (`INC-00`)

### Travaux réalisés (sans modification du code applicatif ni des migrations `V1`–`V9`)
1. **Inspection du dépôt & état Git** :
   - Branche `samo-simo-dev`, commit `HEAD` `7e5bda8`.
   - Modifications locales préexistantes conservées intactes : `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` (contient le Master Development Prompt), 8 anciens PRD/prompts supprimés localement, et ajout de `docs/ASPEN_Identity_PRD.pdf` + `docs/Referentiel.xlsx`.
   - Répertoire `docs/prd/` absent ; les sources normatives de travail se trouvent directement dans `docs/`.
2. **Extraction & Indexation documentaire (Phase 1)** :
   - Lecture intégrale du Master Development Prompt (`680` lignes), de `ASPEN_Identity_PRD.pdf` (`116` pages), et des `10` onglets de `Referentiel.xlsx` (`488` exigences, `470` règles de gestion, `468` critères d'acceptation, `80` work packages, `90` capacités existantes, `128` items non-régression, `28` diagrammes, `20` annexes, `20` règles IA, `643` historiques).
   - Calcul des empreintes SHA-256 pour les `38` fichiers documentaires/configuration/migrations (`SOURCE_MANIFEST.json`, `DOCUMENT_INDEX.json`, `DOCUMENT_INDEX.md`).
3. **Indexation du code source (Phase 2)** :
   - Inventaire complet dans `CODEBASE_INDEX.json` et `MODULE_MAP.md` : `239` classes Java de production sur `12` packages (`9` modules métier + `integration/*`, `configs`, `enums`), `50` fichiers de test/support (`152` `@Test`/`@ParameterizedTest`, `0` `@Disabled`), `11` contrôleurs REST (`79` opérations), `20` tables PostgreSQL (`V1`–`V9`).
4. **Analyse différentielle & Planification (Phases 3–5)** :
   - Production de `REQUIREMENTS_REGISTER.json`, `BUSINESS_RULES_REGISTER.json`, `ACCEPTANCE_CRITERIA_REGISTER.json`, `TRACEABILITY_MATRIX.csv`, `GAP_ANALYSIS.md`, `DEPENDENCY_GRAPH.md`, `IMPLEMENTATION_PLAN.md`, `IMPLEMENTATION_STATUS.json`, `OPEN_DECISIONS.md`, `RISK_REGISTER.md`.
   - Identification de `8` écarts critiques vérifiés dans le code et `4` contradictions/arbitrages ouverts (`OPEN-DEC-01..04`).
5. **Baseline technique (Phase 6)** :
   - `mvn test-compile spotless:check` : **PASS** (`239` main + `50` test files, `289` fichiers Spotless propres).
   - `24` classes unitaires & WireMock (`78/78` tests) : **PASS**.
   - `FlywayMigrationTest` (Testcontainers) : **BLOCKED_IN_SANDBOX** (`AccessDeniedException: \\.\pipe\docker_engine`).
6. **Gouvernance IA** :
   - Enrichissement de `AGENTS.md` (préservation intégrale des règles existantes §1–§6 + ajout des règles `DEV-AI-01..20`, protocole de reprise §7 et procédure de modification §8).

## `[2026-12-15]` — `WP-ID-003` (`INC-01`) : Sécurisation des configurations Spring & validation au démarrage

- **Modifications applicatives** :
  - `src/main/resources/application.yaml` : suppression du profil par défaut implicite `local` (`RG-ID-INC-01-001`) ; harmonisation `server.port: ${SERVER_PORT:8080}` et `aspen.integrations.keycloak.base-url: ${KEYCLOAK_BASE_URL:http://localhost:8081}` (`ASP-ID-INC-01-003`).
  - `src/main/resources/application-local.yaml` : ajout de `aspen.security.jwt.audience: ${KEYCLOAK_AUDIENCE:aspen-identity-api}`.
  - `src/main/java/fr/ece/identity_service/configs/properties/StartupConfigurationValidator.java` : validation explicite au démarrage du profil actif, des URI critiques, du rejet des jokers CORS `*`, et en `prod`/`staging` de l'HTTPS obligatoire, de l'audience, de `swagger-public=false` et du rejet des secrets placeholders.
  - `docs/RUNBOOK_LOCAL.md` & `README.md` : documentation de `SPRING_PROFILES_ACTIVE=local` explicite.
- **Tests** :
  - `src/test/java/fr/ece/identity_service/configs/properties/StartupConfigurationValidatorTest.java` (`7` tests unitaires).
  - `spotless:apply` (`291/291`) + `25` classes unitaires/WireMock (`85/85` tests PASS) ; IT Testcontainers à exécuter hors sandbox (`IMPLEMENTED_PENDING_DOCKER_IT`).

## `[2026-12-15]` — `ASP-ID-INC-07-016` (`WP-ID-014` partiel) : Verrouillage de l'attribution initiale d'`accountType`

- **Modifications applicatives** :
  - `src/main/java/fr/ece/identity_service/identity/mapper/UserIdentityMapper.java` : ajout de `@Mapping(target = "accountType", ignore = true)` sur `toEntity(UserIdentityCreateRequest)`.
  - `src/main/java/fr/ece/identity_service/identity/services/providers/UserIdentityServiceProvider.java` : refus (`403 PERMISSION_DENIED`) si `request.accountType()` est non nul et différent de `AccountType.STANDARD` ; `AccountType.STANDARD` forcé en création.
  - `src/main/java/fr/ece/identity_service/account/services/providers/AccountOperationServiceProvider.java` : garde préalable avec audit d'échec (`AuditService.recordFailure`), métrique d'échec et rejet `403 PERMISSION_DENIED` avant toute création d'opération/identité/utilisateur Keycloak.
- **Tests** :
  - `UserIdentityServiceProviderTest.shouldRejectPrivilegedAccountTypeAssignmentAtCreation` et `AccountOperationServiceProviderTest.shouldRejectPrivilegedAccountTypeBeforeCreatingOperationOrKeycloakUser`.
  - `spotless:apply` (`291/291`) + `25` classes unitaires/WireMock (`87/87` tests PASS).

## `[2026-12-15]` — `WP-ID-010` (`INC-01`) : Catalogue exhaustif, classification des endpoints & durcissement Actuator

- **Créations** :
  - `src/main/java/fr/ece/identity_service/configs/security/EndpointSecurityClassification.java` (`PUBLIC`, `SELF_SERVICE_EXEMPTED`, `PROTECTED_PERMISSION`, `INTERNAL_SERVICE`, `INFRASTRUCTURE_AUTHENTICATED`).
  - `src/main/java/fr/ece/identity_service/configs/security/EndpointSecurityCatalog.java` (inventaire complet des `79` opérations REST + `8` routes infrastructure).
  - `src/test/java/fr/ece/identity_service/configs/security/EndpointClassificationGateTest.java` (Quality Gate bloquant tout endpoint non classifié, incohérent avec `PermissionCode` ou `SelfServiceEndpoints`).
  - `src/test/java/fr/ece/identity_service/configs/security/ActiveAccountFilterTest.java` (`3` tests unitaires).
- **Modifications** :
  - `src/main/java/fr/ece/identity_service/configs/security/SecurityConfig.java` : restriction explicite `/actuator/health/**` (`permitAll`), `/actuator/{info,metrics,prometheus}` (`authenticated`), `/actuator/**` (`denyAll`).
  - `src/main/java/fr/ece/identity_service/configs/security/SelfServiceEndpoints.java` : référence croisée vers `EndpointSecurityCatalog`.
- **Tests** :
  - `spotless:apply` (`295/295`) + `27` classes unitaires/gate/WireMock (`92/92` tests PASS).

## `[2026-12-15]` — `WP-ID-039` (partiel) : Idempotence réelle du changement d'email (`ASP-ID-INC-13-013`)

- **Modifications applicatives** :
  - `src/main/java/fr/ece/identity_service/account/services/EmailChangeService.java` : ajout des surcharges acceptant `idempotencyKeyHeader` tout en conservant les signatures existantes par défaut (compatibilité `NR-ID-045`).
  - `src/main/java/fr/ece/identity_service/account/controllers/api/AccountOperationRestController.java` : lecture du header optionnel `Idempotency-Key` sur `PATCH /api/v1/identities/me/email` et `POST /api/v1/identities/me/email/confirmation`.
  - `src/main/java/fr/ece/identity_service/account/services/providers/EmailChangeServiceProvider.java` : validation `Idempotency-Key` (max `150` car.), isolation par utilisateur (`user:<uuid>:<key>` ou `uh:<sha256>`), calcul SHA-256 `requestHash`, rejeu idempotent `COMPLETED` sans appel Keycloak supplémentaire (y compris après vidage de `pendingEmail` en confirmation), rejet `409 INVALID_STATE_TRANSITION` si payload différent ou opération `PROCESSING`, reprise sur `FAILED`, gestion concurrence `DataIntegrityViolationException`, et garde sans doublon Keycloak lorsque `pendingEmail` correspond déjà sans header `Idempotency-Key`.
- **Tests** :
  - `src/test/java/fr/ece/identity_service/account/services/providers/EmailChangeServiceProviderTest.java` (`7` tests unitaires).
  - `spotless:apply` (`296/296`) + `28` classes unitaires/gate/WireMock (`99/99` tests PASS en `01:25 min`). IT `ProfileAndEmailChangeIntegrationTest` en attente d'exécution hors sandbox (Docker).

## `[2026-12-16]` — `WP-ID-001` (`INC-00`) : Clôture complète de la baseline technique (`.\mvnw.cmd verify`)

- **Contexte** : Docker Desktop désormais opérationnel dans l'environnement (`Server Version 29.9.3`, Testcontainers `2.0.5`) — le blocage `AccessDeniedException: \\.\pipe\docker_engine` consigné le `2026-12-15` est levé.
- **Exécution réelle** : `.\mvnw.cmd verify` → **`BUILD SUCCESS`** en `08:23 min`, `177` tests exécutés (`0` échec, `0` erreur, `0` ignoré), conteneurs `postgres:16-alpine` démarrés via Ryuk.
- **Couverture JaCoCo** : Instruction `81,23 %` (`22972/28281`), Branche `55,88 %` (`1212/2169`), Ligne `80,99 %` (`6446/7959`).
- **Traçabilité** : `WP-ID-001` → `DONE` ; `WP-ID-003`, `WP-ID-010` passent à `DONE` ; `WP-ID-039` (partie idempotence, `ASP-ID-INC-13-013`) validée en intégration. Aucune modification de code applicatif ni de migration.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §8, `target/site/jacoco/jacoco.csv`.

## `[2026-12-16]` — `WP-ID-015` + `WP-ID-016` (`INC-02` / `LOT-ID-07`) : `@Version` optimiste & `username` indépendant (`ASP-ID-INC-07-003..006`)

- **Nouvelle migration (`EXPAND_CONTRACT`, `V1`–`V9` intactes)** :
  - `src/main/resources/db/migration/V10__extend_user_identity_username_and_version.sql` : ajout de `username VARCHAR(64)` (+ backfill dérivé de la partie locale de l'email, complété si `< 3`, dédoublonné via suffixe UUID) puis `SET NOT NULL` + `UNIQUE (username)` + `CHECK` normalisation `username = LOWER(BTRIM(username))` + `CHECK` format `^[a-z0-9][a-z0-9._-]{2,63}$` ; ajout de `version BIGINT NOT NULL DEFAULT 0`.
- **Modifications applicatives (identité / keycloak / account)** :
  - `identity/entities/UserIdentity.java` : champ `username` (`NOT NULL UNIQUE`) + `@Version Long version`.
  - `configs/properties/AspenUsernameProperties.java` (nouveau) : `reserved`, `minLength`/`maxLength`, `pattern` (compilé fail-fast), `maxCollisionAttempts` ; `isReserved(String)`.
  - `configs/exception/ErrorCode.java` : `USERNAME_ALREADY_EXISTS` (`409`), `USERNAME_RESERVED` (`400`).
  - `identity/dtos/request/UserIdentityCreateRequest.java` (champ `username` optionnel), `identity/dtos/response/{UserIdentityResponse,UserIdentityAccountView}.java`, `identity/mapper/UserIdentityMapper.java` (ignore `username`/`version` en entrée), `identity/repository/UserIdentityRepository.java` (`existsByUsername`).
  - `identity/services/providers/UserIdentityServiceProvider.java` : `resolveUsername` (personnalisation initiale validée + liste réservée + unicité ; sinon génération `buildUsernameBase` + suffixe de collision borné).
  - `keycloak/dtos/request/KeycloakCreateUserRequest.java` + `KeycloakAdminServiceProvider.java` : `preferred_username` = `username` (`DEC-KCB-02`) au lieu de l'email.
  - `account/services/providers/AccountOperationServiceProvider.java` : `computeRequestHash` intègre désormais le `username` (idempotence).
- **Tests** :
  - `UserIdentityServiceProviderTest` : `4` nouveaux tests (`shouldAutoGenerateUsernameFromEmailAndResolveCollisionsWhenAbsent`, `shouldRejectReservedUsernameAtCreation`, `shouldRejectDuplicateUsernameAtCreation`, `shouldRejectInvalidUsernameFormatAtCreation`) → `14/14`.
  - Fixtures d'intégration (`UserIdentity.builder()` + INSERT JDBC) mises à jour avec `username` dans `19` fichiers de test.
  - `.\mvnw.cmd verify` → **`BUILD SUCCESS`** en `03:57 min`, `181` tests (`0` échec), Spotless `297/297`, JaCoCo Instruction `81,02 %` / Branche `56,14 %` / Ligne `80,95 %`.
- **Traçabilité** : `WP-ID-015` et `WP-ID-016` → `DONE` ; `ASP-ID-INC-07-003..006`, `RG-ID-INC-07-003..005`, `CA-ID-INC-07-002..005` → `IMPLEMENTED`. **Hypothèse `[À VALIDER]`** : format/reserved configurables (`OPEN-DEC-05`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §9.

## `[2026-12-16]` — `WP-ID-017` + `WP-ID-018` (`INC-02` / `LOT-ID-07`) : activation & vérification complètes (`ASP-ID-INC-07-007..015`)

- **Périmètre validé (option « A+B — complet »)** : renvoi d'activation + validité de lien `12h` + parcours combiné `VERIFY_EMAIL`+`UPDATE_PASSWORD` + ré-invitation sans doublon.
- **Nouvelle migration (`EXPAND_CONTRACT`, `V1`–`V10` intactes)** :
  - `src/main/resources/db/migration/V11__extend_activation_tracking_and_operation_type.sql` : ajout `user_identity.activation_last_sent_at TIMESTAMPTZ` (suivi anti-abus du dernier envoi) ; extension de `chk_account_operation_type` pour inclure `RESEND_ACTIVATION` (`V1`..`V10` inchangées).
- **Modifications applicatives (account / keycloak / configs / sécurité)** :
  - `configs/properties/AspenAccountProperties.java` : nouvelles propriétés `activationLinkValidity` (défaut `PT12H`) et `activationResendCooldown` (défaut `PT5M`), validées fail-fast (valeurs non positives/négatives rejetées).
  - `keycloak/services/KeycloakAdminService.java` + `providers/KeycloakAdminServiceProvider.java` : `executeActionsEmail(keycloakUserId, actions, lifespanSeconds)` → `PUT /admin/realms/{realm}/users/{id}/execute-actions-email?lifespan={lifespan}` (parcours combiné `VERIFY_EMAIL` + `UPDATE_PASSWORD`).
  - `account/services/ActivationService.java` (nouveau) + `account/services/providers/ActivationServiceProvider.java` (nouveau) : renvoi sécurisé du lien d'activation (`ASP-ID-INC-07-013`), réservé aux identités encore `PENDING_VERIFICATION` et liées à Keycloak (`INVALID_STATE_TRANSITION` sinon), anti-abus via `activationResendCooldown` (`RATE_LIMIT_EXCEEDED`), appel Keycloak **hors transaction SQL** (modèle en 3 étapes, `DEC-006`), transaction courte `markActivationSent` + `account_operation` `RESEND_ACTIVATION` `COMPLETED`, audit `ACTIVATION_RESEND` (succès/échec), métrique `aspen.identity.activation.resends` (`success`/`rate_limited`/`failure`).
  - `account/controllers/api/AccountOperationRestController.java` : nouvel endpoint `POST /api/v1/identities/{id}/activation/resend` (`@PreAuthorize` `USER_ENABLE`).
  - `account/services/providers/AccountOperationServiceProvider.java` : création appelle désormais `executeActionsEmail(ACTIVATION_ACTIONS, activationLinkValidity)` (`ASP-ID-INC-07-011`/`012`) ; **ré-invitation idempotente** — un `POST /identities` visant un email déjà rattaché à une identité encore `PENDING_VERIFICATION` **renvoie le lien à l'identité existante** au lieu de créer un doublon (`ASP-ID-INC-07-015`), un email déjà rattaché à un compte `ACTIVE` restant rejeté `EMAIL_ALREADY_EXISTS` (`409`).
  - `configs/security/EndpointSecurityCatalog.java` : enregistrement du nouvel endpoint protégé (`USER_ENABLE`, module `account`) — catalogue porté à `80` endpoints.
- **Tests** :
  - `ActivationServiceProviderTest` (nouveau, `4` tests) : renvoi nominal, refus hors `PENDING_VERIFICATION`, refus anti-abus `RATE_LIMIT_EXCEEDED`, échec Keycloak audité.
  - `AccountOnboardingIntegrationTest` : `3` → `5` tests (parcours combiné `VERIFY_EMAIL`+`UPDATE_PASSWORD`, renvoi d'activation, ré-invitation sans doublon) ; statut `BLOCKED_IN_SANDBOX` → `PASS`.
  - `UserIdentityRestControllerIntegrationTest` : le test de doublon active l'identité avant le second `POST` (le chemin de ré-invitation ne concerne que `PENDING_VERIFICATION`) — `PASS`.
  - `AccountOperationServiceProviderTest` et `KeycloakAdminServiceProviderTest` : `6` → `7` tests (`executeActionsEmail`+`lifespan`, ré-invitation).
  - `EndpointClassificationGateTest` : découverte `79` → `80` endpoints REST.
  - `.\mvnw.cmd spotless:apply` puis `.\mvnw.cmd verify` → **`BUILD SUCCESS`** en `03:36 min`, `188` tests (`0` échec, `0` erreur, `0` ignoré), `postgres:16-alpine` via Ryuk, migrations `V10`+`V11` (`ddl-auto=validate` OK), Spotless `300/300`.
  - **Couverture JaCoCo** : Instruction `81,53 %`, Branche `56,24 %`, Ligne `81,25 %`.
- **Traçabilité** : `WP-ID-017` et `WP-ID-018` → `DONE` ; `ASP-ID-INC-07-007..015` → `IMPLEMENTED`, `CA-ID-INC-07-007..013`/`RG-ID-INC-07-007..014` → `VALIDATED`. **Points ouverts** : `CA-ID-INC-07-014` `PARTIALLY_IMPLEMENTED` (pas d'endpoint de modification d'`username`) et `OPEN-DEC-06` (portée de la validité `12h` par appel vs `actionTokenGeneratedByUserLifespan` du realm ; `201` renvoyé par `POST /identities` sur le chemin de ré-invitation).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §10, `target/site/jacoco/jacoco.csv`.

## `[2026-12-16]` — `WP-ID-004` + `WP-ID-005` (`INC-01` / `LOT-ID-03`) : durcissement de la validation JWT & audience obligatoire (`ASP-ID-INC-03-001..010,012`)

- **Périmètre** : validation JWT locale renforcée (algorithmes, claims obligatoires, distinction des jetons) + audiens obligatoires dans **tous** les profils (`ASP-ID-INC-03-001`), sans nouvelle migration (correctifs code/config uniquement ; `V1`–`V11` intactes).
- **Nouveaux composants (`configs/security`)** :
  - `JwtHeaderValidator.java` : restreint les algorithmes de signature à une liste blanche (`RS256/384/512`, `PS256/384/512`) — `ASP-ID-INC-03-003` ; exige un `kid` non vide — `ASP-ID-INC-03-005` ; refuse les `kid` listés comme **compromis** (comparaison insensible à la casse) — `ASP-ID-INC-03-009`. Erreurs `INVALID_ALGORITHM`, `MISSING_KEY_ID`, `BLOCKED_KEY`.
  - `JwtClaimsValidator.java` : exige un `sub` non vide — `ASP-ID-INC-03-002` ; refuse un jeton de type `ID` présenté comme Bearer (claim `typ` ≠ `Bearer`, insensible à la casse) — `ASP-ID-INC-03-004`. Erreurs `MISSING_SUBJECT`, `INVALID_TOKEN_TYPE`.
- **Modifications applicatives** :
  - `configs/security/SecurityConfig.java` : assemblage du `DelegatingOAuth2TokenValidator` = `JwtValidators.createDefaultWithIssuer(issuerUri)` (signature, `iss`, `exp`, `nbf`) + `AudienceJwtValidator` + `JwtClaimsValidator` + `JwtHeaderValidator(blockedKeyIds)` ; audience désormais **obligatoire à la création du bean** (`IllegalStateException` si vide, `FAIL_CLOSED`) ; suppression du champ `Environment` devenu inutile.
  - `configs/security/AudienceJwtValidator.java` : une audience attendue vide/blanche est désormais un **échec** (`INVALID_AUDIENCE`) au lieu d'un `success()` — `ASP-ID-INC-03-001`.
  - `configs/properties/SecurityProperties.java` : `JwtProperties` porte `blockedKeyIds` (`List<String>`) ; l'audience est trimée et documentée comme obligatoire dans tous les profils.
  - `configs/properties/StartupConfigurationValidator.java` : contrôle `aspen.security.jwt.audience` non vide déplacé dans le bloc de validation générique (tous profils) — `ASP-ID-INC-03-001`.
  - `src/main/resources/application.yaml` : ajout `aspen.security.jwt.blocked-key-ids: ${KEYCLOAK_BLOCKED_KEY_IDS:}` (CSV vide par défaut).
- **Tests** :
  - `JwtHeaderValidatorTest` (nouveau, `4` tests) : alg autorisé + `kid`, alg interdit (`none`/`HS256`/absent), `kid` manquant, `kid` bloqué (casse ignorée).
  - `JwtClaimsValidatorTest` (nouveau, `3` tests) : jeton d'accès valide (avec/sans `typ`), `sub` manquant, ID token refusé.
  - `AudienceJwtValidatorTest` : `shouldSucceedWhenExpectedAudienceIsBlank` → `shouldFailWhenExpectedAudienceIsBlank` (`3/3`).
  - `SecurityFoundationTest` : nouveau test de bout en bout `idTokenPresentedAsAccessTokenAndTokenWithoutSubjectAreRejected` (chaîne de filtres Security complète + WireMock JWKS) — `14` tests.
  - `StartupConfigurationValidatorTest` : constructeurs `JwtProperties` mis à jour (`7/7`).
  - `.\mvnw.cmd spotless:apply` puis `.\mvnw.cmd -o verify` → **`BUILD SUCCESS`** en `02:40 min`, **`196`** tests (`0` échec, `0` erreur, `0` ignoré), `postgres:16-alpine` via Ryuk, migrations `V1`–`V11` (`ddl-auto=validate` OK), Spotless `304/304`.
  - **Couverture JaCoCo** : Instruction `81,23 %`, Branche `56,52 %`, Ligne `81,23 %`.
- **Traçabilité** : `WP-ID-004` et `WP-ID-005` → `DONE` ; `ASP-ID-INC-03-001,002,003,004,005,006,009,010,012` → `IMPLEMENTED` ; `ASP-ID-INC-03-007` (jeton invalide vs JWKS indisponible) et `ASP-ID-INC-03-011` (`permissions` dynamiques) restent **`PRESERVE`/assumés** conformément à `OPEN-DEC-01`/`OPEN-DEC-02` (écart documenté, non bloquant). **Hypothèses `[À VALIDER]`** : valeur littérale des audiences par API (`DEC-KCB-01`, `DEC-INT-SEC-04`) et liste réelle des `kid` compromis (`KEYCLOAK_BLOCKED_KEY_IDS`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §11, `target/site/jacoco/jacoco.csv`.

## `[2026-12-16]` — `WP-ID-006` + `WP-ID-007` (`INC-01` / `LOT-ID-04`) : contrat de décision Security enrichi & évaluation centralisée généralisée (`ASP-ID-INC-04-001..004,007,010..012`)

- **Périmètre** : enrichir `AuthorizationDecisionRequest.context` d'un contexte **serveur vérifiable** (fraîcheur + corrélation) et **généraliser/durcir** l'évaluation centralisée (fail-closed, refus `403` vs indisponibilité `503`, anti-contournement des exemptions), **sans aucune migration** (`V1`–`V11` intactes). Aucun nouveau champ de contrat externe : `context` existait déjà (toujours `null`) → enrichissement **additif/optionnel** (`PRESERVE_EXTEND`, `DEV-AI-11`).
- **Nouveaux composants (`integration/security`)** :
  - `services/DecisionContextFactory.java` (interface) + `services/providers/DecisionContextFactoryProvider.java` : dérive **côté serveur uniquement**, depuis le JWT **déjà validé** et le `MDC` (`traceId`), un contexte **non sensible** — `authTime` (claim `auth_time`, accepté `Instant` ou epoch `Number`), `tokenIssuedAt`, `tokenAgeSeconds` (via `Clock` injecté, ramené à `0` si négatif), `correlationId`. Retourne `null` si aucune information exploitable (`FAIL_CLOSED` ; jamais de contexte fabriqué, jamais de frontend/secret).
  - Injection dans `SecurityDecisionServiceProvider` (constructeur `3` args) : `buildContext(jwt)` puis `isPermitted(actorId, permission, resourceId, context)`.
  - `services/AuthorizationService.java` / `providers/AuthorizationServiceProvider.java` / `providers/AuthorizationRequestFactoryProvider.java` : surcharge `Map<String,String> context` propagée jusqu'à `AuthorizationDecisionRequest.context`.
- **Tests (WP-ID-006)** :
  - `DecisionContextFactoryProviderTest` (nouveau, `9` tests, `Clock` fixé + `MDC.clear()` en `@AfterEach`) : jwt `null` → `null` ; aucun timestamp/corrélation → `null` ; fraîcheur `issuedAt`+clock ; `auth_time` `Instant` et epoch `Number` ; âge négatif ramené à `0` ; corrélation depuis `MDC` ; corrélation blanche ignorée ; immuabilité de la `Map`.
  - `SecurityDecisionServiceProviderTest` : propagation du contexte serveur (`shouldPropagateServerDerivedContextToAuthorizationService`) + `verifyNoInteractions(decisionContextFactory)` sur les chemins fail-closed/non authentifié.
  - `AuthorizationServiceProviderTest` : transmission du contexte sur la requête de décision + `context` `null` en l'absence d'indice.
  - `SecurityObservabilityIntegrationTest` : le corps de la requête de décision contient `context.correlationId`/`tokenIssuedAt`/`tokenAgeSeconds` (bout en bout WireMock).
- **Tests (WP-ID-007, garde anti-contournement durcie)** :
  - `EndpointClassificationGateTest` : chaque endpoint `PROTECTED_PERMISSION` doit référencer le SpEL central `securityDecisionService.hasPermission(` ; nouveau test `selfServiceExemptionsMustBeExactMatchAndNeverCoverProtectedPaths` (exemptions exact-match ne couvrant jamais un endpoint protégé — `ASP-ID-INC-04-012`).
- **Contrat & documentation** :
  - `docs/contrats/security-service.md` : exemple `AuthorizationDecisionRequest.context` mis à jour (`authTime`, `tokenIssuedAt`, `tokenAgeSeconds`, `correlationId`), omission si aucun indice, section « Traçabilité des décisions (`ASP-ID-INC-04-011`) ».
- **Validation** : `.\mvnw.cmd -o spotless:apply` puis `.\mvnw.cmd -o verify` → **`BUILD SUCCESS`** en `03:48 min`, **`210`** tests (`0` échec, `0` erreur, `0` ignoré), Spotless `307/307`, Testcontainers `postgres:16-alpine` (migrations `V1`–`V11`, `ddl-auto=validate` OK). **JaCoCo** : Instruction `81,35 %`, Branche `56,91 %`, Ligne `81,35 %`.
- **Traçabilité** : `WP-ID-006` & `WP-ID-007` → `DONE` ; `ASP-ID-INC-04-001,002,003,004,007,010,011,012` → `IMPLEMENTED` (`PRESERVE`) ; `ASP-ID-INC-04-008` (révocations) & `ASP-ID-INC-04-009` (Step-Up) restent **`PARTIALLY_IMPLEMENTED`** (préparation design uniquement) → points ouverts `OPEN-DEC-07`/`OPEN-DEC-08`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §12, `target/site/jacoco/jacoco.csv`.

## `[2026-12-15]` — `WP-ID-008` + `WP-ID-009` (`INC-01` / `LOT-ID-06`) : auth interservices hybride & résilience fail-closed mutualisée (`ASP-ID-INC-06-001..012`)

- **Périmètre** : authentification sortante hybride (`USER_BEARER`/`TECHNICAL`) et mutualisation de la résilience des appels interservices (timeouts, retry borné, circuit breaker, bulkhead, fail closed), **sans migration** (`V1`–`V11` intactes) et **sans nouvelle dépendance** (`DEV-AI-07`).
- **Auth sortante (`WP-ID-008`)** :
  - `enums/ServiceAuthMode.java` (nouveau) : `USER_BEARER` (défaut) / `TECHNICAL`.
  - `configs/web/ServiceTokenService.java` + `ServiceTokenServiceProvider.java` (nouveau) : jeton `client_credentials` Keycloak via client dédié `aspen.integrations.service-auth.*` (distinct du client admin `keycloak.admin.*`, `ASP-ID-INC-06-002`), cache mémoire borné (marge `30 s`), `ReentrantLock` double-check, fail closed `503 DEPENDENCY_UNAVAILABLE`, aucun jeton/secret journalisé.
  - `configs/web/OutboundAuthInterceptor.java` (nouveau) : `TECHNICAL` → jeton service ; sinon propagation du JWT utilisateur (`BearerTokenPropagationInterceptor`).
  - `configs/OutboundServiceAuthConfiguration.java` (nouveau) : bean `ServiceTokenService` (RestClient Keycloak dédié + `CorrelationIdPropagationInterceptor`) + `OutboundAuthInterceptor`.
  - `configs/SecurityClientConfiguration.java`, `ProjectMembershipServiceProvider`, `NotificationPreferenceServiceProvider`, `ObjectStorageServiceProvider` : intercepteurs `OutboundAuthInterceptor` + `CorrelationIdPropagationInterceptor` sur les clients REST sortants.
  - `configs/properties/AspenIntegrationsProperties.java` : `ServiceAuthProperties(mode, clientId, clientSecret, audience, scopes)` ; `application.yaml` bloc `aspen.integrations.service-auth.*` ; `.env.example` (`SERVICE_AUTH_*`, `OUTBOUND_*`).
- **Résilience mutualisée (`WP-ID-009`)** :
  - `configs/properties/AspenOperationsProperties.java` : ajout `ResilienceProperties(enabled, maxConcurrentCalls, failureThreshold, openDuration)` (`aspen.operations.resilience.*`) ; `application.yaml` + `application-test.yaml` (`enabled=false` en test).
  - `configs/web/OutboundCallExecutor.java`, `OutboundFailurePolicy.java`, `OutboundFailurePolicies.java`, `OutboundCallExecutorProvider.java` (nouveaux) : retry borné sur erreurs transitoires (`429`/`5xx`/timeout/réseau), bulkhead par dépendance (semaphore), circuit breaker `CLOSED/OPEN/HALF_OPEN` fail closed (`503 DEPENDENCY_UNAVAILABLE`, jamais de fallback permissif), métrique `aspen.outbound.calls{dependency,operation,outcome}`.
  - `configs/OutboundResilienceConfiguration.java` (nouveau) : bean `OutboundCallExecutor`.
  - Refactor des providers sortants (`SecurityServiceClientProvider`, `ProjectMembershipServiceProvider`, `NotificationPreferenceServiceProvider`, `ObjectStorageServiceProvider`, `ServiceTokenServiceProvider`) : suppression des boucles de retry dupliquées au profit de l'exécuteur mutualisé ; `404 inspect_metadata` → `RESOURCE_NOT_FOUND` préservé.
- **Tests** :
  - `OutboundCallExecutorProviderTest` (nouveau, `5` tests) : retry transitoire, `5xx` borné, non-rejeu `ApiException`, circuit open→half-open→close, saturation bulkhead.
  - `ServiceTokenServiceProviderTest` (nouveau, `6` tests) : fetch/cache/refresh `client_credentials`, fail closed, aucun secret journalisé (WireMock).
  - `OutboundAuthInterceptorTest` (nouveau, `4` tests) : `USER_BEARER` vs `TECHNICAL`, fail closed.
  - `SecurityObservabilityIntegrationTest` : propagation du JWT utilisateur vers Security Service vérifiée.
  - `UserIdentityServiceProviderTest` : `14` → `18` tests.
  - `docs/contrats/security-service.md` : propagation hybride + règles de résilience mutualisées documentées.
  - `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `03:47 min`, **`230`** tests (`0` échec, `0` erreur, `0` ignoré), Spotless `321/321`, Testcontainers `postgres:16-alpine` (migrations `V1`–`V11`, `ddl-auto=validate` OK). **JaCoCo** : Instruction `82,30 %`, Branche `58,21 %`, Ligne `82,23 %`.
- **Traçabilité** : `WP-ID-008` & `WP-ID-009` → `DONE` ; `ASP-ID-INC-06-001,002,003,006..012` → `IMPLEMENTED` ; `ASP-ID-INC-06-004` (permissions granulaires côté destinataire) `PARTIALLY_IMPLEMENTED` ; `ASP-ID-INC-06-005` (Token Exchange) `PARTIALLY_IMPLEMENTED`/`INVESTIGATE` ; `RG-ID-INC-06-001..012` → `IMPLEMENTED`/`VALIDATED` ; `CA-ID-INC-06-007..012` → `VALIDATED`/`IMPLEMENTED` (critères `CA-ID-INC-06-001..006` côté destinataire `NOT_ASSESSED`, `RISK-05`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §13, `target/site/jacoco/jacoco.csv`.

## `[2026-12-15]` — `WP-ID-011` (`INC-01` / `LOT-ID-05`) : exemptions individuelles & prévention des boucles d'évaluation (`ASP-ID-INC-05-005/006`)

- **Périmètre** : exemptions à l'évaluation centralisée définies individuellement et prévention des boucles d'évaluation entre microservices. **Sans migration** (`V1`–`V11` intactes), **sans dépendance**.
- **Registre d'exemptions (`05-005`)** :
  - `configs/security/EndpointExemptions.java` (nouveau) : `16` entrées individuelles — `7` self-service (chemins exacts), `1` `INTERNAL_SERVICE` (`POST /api/v1/internal/permissions`), `8` infra/docs (`PUBLIC`/`INFRASTRUCTURE_AUTHENTICATED`) — chacune portant `justification` + `localControls`.
  - `EndpointClassificationGateTest.exemptionsMustBeIndividuallyRegisteredJustifiedAndConsistentWithCatalog` (nouveau) : cohérence 1-to-1 registre ↔ catalogue, justifications/contrôles non vides, chemins métier exacts sans `*` (`RG-ID-INC-05-004`), wildcards limités à `^/(actuator|api-docs|swagger-ui)` sur classifications infra (`RG-ID-INC-05-006/007`).
- **Anti-récursion (`05-006`)** :
  - `AuthorizationServiceProvider` : garde `ThreadLocal` `EVALUATION_IN_PROGRESS` — toute évaluation réentrante sur le même thread est rejetée `false` sans appel réseau (fail closed, warn log `ASP-ID-INC-05-006`).
  - Endpoints exemptés sans `@PreAuthorize` (déjà gate-enforced) ; `InternalPermissionsControllerIntegrationTest` prouve `0` appel `POST /api/v1/authorization/decisions` pendant le traitement interne (`CA-ID-INC-05-006`).
- **Tests** : `EndpointClassificationGateTest` `3→4`, `AuthorizationServiceProviderTest` `13→14` (`shouldFailClosedOnNestedEvaluationWithinSameThread`), `InternalPermissionsControllerIntegrationTest` `+verify(0)` ; `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `03:11 min`, **`232`** tests (`0` échec), Spotless `322/322`. **JaCoCo** : Instruction `82,34 %`, Branche `58,15 %`, Ligne `82,25 %`.
- **Traçabilité** : `WP-ID-011` → `DONE` ; `ASP-ID-INC-05-005,006` → `IMPLEMENTED` ; `RG-ID-INC-05-001..010` → `IMPLEMENTED` ; `CA-ID-INC-05-001..010` → `VALIDATED` (LOT-ID-05 couvert ; validation formelle restante `WP-ID-012`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §14.

## `[2026-12-15]` — `WP-ID-002` (`INC-01` / `LOT-ID-01`) : gouvernance Keycloak & référentiel versionné (`ASP-ID-INC-01-006..012`)

- **Périmètre** : référentiel versionné de configuration du realm `aspen`, catalogue des clients Keycloak, politiques différenciées, restrictions URI/origines, moindre privilège admin, détection d'écarts et contrôles de conformité automatisés. **Sans migration**, **sans dépendance**.
- **Référentiel (`01-006..010`)** :
  - `docs/contrats/keycloak/realm-referentiel.md` (nouveau, `keycloak-realm-v1.0`) : invariants realm (nom, issuer, JWKS, TLS, secrets), catalogue clients (admin `manage-users`, `service-auth`, entrants allowlist+scopes, publics OIDC/PKCE), politiques par catégorie, règles redirect URIs/web origins, procédure de réconciliation et traçabilité (`RG-010`).
  - `configs/security/KeycloakGovernanceReferential.java` (nouveau) : constantes machine (version, realm `aspen`, suffixes issuer/JWKS, document).
- **Détection d'écarts & conformité (`01-011/012`)** :
  - `StartupConfigurationValidator.validateKeycloakGovernance` : realm ≠ `aspen` → erreur ; issuer doit finir par `/realms/{realm}` ; JWKS doit contenir `/realms/{realm}/protocol/openid-connect/certs` ; clients admin/service-auth identiques → erreur ; client Identity-owned (`admin`, `service-auth`) présent dans `allowed-client-ids` → erreur. Fail closed au démarrage, tous profils.
  - `KeycloakGovernanceGateTest` (nouveau, `4` tests) : document référentiel versionné présent ; **aucun secret littéral** dans `.env.example`/`application*.yaml` (placeholders `${ENV}` ou valeurs documentées — `CA-ID-INC-01-007`) ; invariants realm/issuer/jwks/clients ; profil `test` conserve les paramètres de sécurité (`RG-006`).
- **Tests** : `StartupConfigurationValidatorTest` `7→12` (+5 cas drift) ; `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `04:18 min`, **`241`** tests (`0` échec), Spotless `324/324`. **JaCoCo** : Instruction `82,41 %`, Branche `58,42 %`, Ligne `82,33 %`.
- **Traçabilité** : `WP-ID-002` → `DONE` ; `ASP-ID-INC-01-006..012` → `IMPLEMENTED` ; `RG-ID-INC-01-001..010` → `IMPLEMENTED` ; `CA-ID-INC-01-001..004,006..008` → `VALIDATED` ; `CA-ID-INC-01-005` (refus redirect URI côté realm) `NOT_ASSESSED` — enforcement Keycloak non testable sans instance réelle.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §15.

## `[2026-12-16]` — `WP-ID-012` (`INC-01`) : validation des fondations de sécurité

- **Périmètre** : porte de non-régression `INC-01` — prouver que le contexte complet démarre et que chaque brique de sécurité livrée par `WP-ID-002..011` est câblée. **Aucun code métier**, un seul test d'intégration.
- **Livraison** :
  - `configs/security/SecurityFoundationsWiringTest` (nouveau, `1` test, `@SpringBootTest` + Testcontainers) : assert beans `JwtDecoder`, `SecurityFilterChain`, `SecurityDecisionService`, `AuthorizationService`, `SecurityServiceClient`, `KeycloakAdminService`, `ActiveAccountChecker`, `StartupConfigurationValidator`, `OutboundCallExecutor`, `ServiceTokenService`, `OutboundAuthInterceptor`, `securityServiceRestClient`.
- **Tests** : `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `03:39 min`, **`242`** tests (`0` échec), Spotless `325/325`. **JaCoCo** : Instruction `82,41 %`, Branche `58,42 %`, Ligne `82,33 %`.
- **Traçabilité** : `WP-ID-012` → `DONE` ; `INC-01` validé côté Identity Service ; `CA-ID-INC-01-005` reste `NOT_ASSESSED` (enforcement realm-side, `RISK-05`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §16.

## `[2026-12-16]` — `WP-ID-013` (`INC-02` / `LOT-ID-08`) : catalogue versionné des attributs (`ASP-ID-INC-08-001..003`)

- **Périmètre** : catalogue versionné des attributs `user_identity`/`user_contact`, source d'autorité unique par attribut, règles de réplication sélective vers Keycloak. **Sans migration**, **sans dépendance**.
- **Livraison** :
  - `docs/contrats/attributs/catalogue-attributs-utilisateur.md` (nouveau, `attributs-utilisateur-v1.0`) : 17 + 8 attributs avec autorité (`IDENTITY_DB`/`KEYCLOAK_EXTERNAL_ID`/`SYSTEM`), politique de réplication (`NOT_REPLICATED`/`REPLICATE_ON_PROVISIONING`/`REPLICATE_ON_WRITE`/`KEYCLOAK_TO_IDENTITY_READ_ONLY`) et sensibilité ; attributs Keycloak `aspenIdentityId`/`permissions` documentés comme répliques.
  - `configs/identity/UserAttributeCatalogue.java` (nouveau) : constantes machine + enums + `all()`.
  - `configs/identity/UserAttributeCatalogueGateTest` (nouveau, `4` tests) : document versionné, entrées uniques, **couverture exhaustive des colonnes JPA** (réflexion `@Column`), whitelist de réplication `{email, username, firstName, lastName}` + rejet des noms secret-like.
- **Tests** : `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `04:19 min`, **`246`** tests (`0` échec), Spotless `327/327`. **JaCoCo** : Instruction `82,61 %`, Branche `58,42 %`, Ligne `82,45 %`.
- **Traçabilité** : `WP-ID-013` → `DONE` ; `ASP-ID-INC-08-001..003` → `IMPLEMENTED` ; `RG-ID-INC-08-001..003,006` → `IMPLEMENTED` ; `CA-ID-INC-08-005` → `VALIDATED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §17.

## `[2026-12-16]` — `WP-ID-014` (`INC-02` / `LOT-ID-08`) : propriété et permissions des attributs (`ASP-ID-INC-08-005..007`)

- **Périmètre** : permissions de consultation/modification par attribut + distinction visibilité/autorisations. **Sans migration**, **sans dépendance**, catalogue `attributs-utilisateur-v1.1`.
- **Livraison** :
  - `UserAttributeCatalogue` : `AttributeReadAccess` (`SELF_OR_PERMISSION`/`SELF_ONLY`/`NONE`) + `AttributeWriteAccess` (`SELF_SERVICE`/`NONE`) sur chaque entrée ; `SELF_SERVICE_WRITABLE_ATTRIBUTES = {firstName, lastName, phoneNumber, pendingEmail}`.
  - `UserAttributeCatalogueGateTest` `4→7` : droits cohérents avec l'autorité (SYSTEM jamais writable, `keycloakUserId` `NONE`/`NONE`), `readAccess` == exposition DTO exacte (réflexion records), `writeAccess` == whitelist DTO self-service.
  - Doc catalogue §4 (matrice droits) + §4.3 (visibilité ≠ modification) ; version `v1.1`.
- **Tests** : `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `04:15 min`, **`249`** tests (`0` échec), Spotless `327/327`. **JaCoCo** : Instruction `82,67 %`, Branche `58,42 %`, Ligne `82,48 %`.
- **Traçabilité** : `WP-ID-014` → `DONE` ; `ASP-ID-INC-08-005..007` → `IMPLEMENTED` ; `RG-ID-INC-08-004` → `IMPLEMENTED` ; `CA-ID-INC-08-006` → `VALIDATED` ; `ASP-ID-INC-07-016` confirmé `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §18.

## `[2026-12-16]` — `WP-ID-020` (`P0`) : préservation des modules et données existants

- **Périmètre** : porte de non-régression `NR-ID`/`CA-NR` — modules `professional`/`preferences`/`storage`/`directory` intacts, migrations `V1`–`V11` préservées, zéro artefact interdit. **Aucun code métier**.
- **Livraison** : `configs/ModulePreservationGateTest` (nouveau, `4` tests) : contrôleurs + entités par module (`directory` = services only, `I11`), couverture catalogue endpoints par `ownerModule`, présence unique des migrations `V1`–`V11` (pas de `V0`), scan des patterns interdits (`auth`, `jjwt`, `BCrypt`, `UserDetailsService`, Redis/Kafka/RabbitMQ, `/api/auth/*`, `password` dans les entités, deps `pom.xml`).
- **Tests** : `./mvnw.cmd spotless:apply` puis `./mvnw.cmd verify` → **`BUILD SUCCESS`** en `03:34 min`, **`253`** tests (`0` échec), Spotless `328/328`. **JaCoCo** : Instruction `82,67 %`, Branche `58,42 %`, Ligne `82,48 %`.
- **Traçabilité** : `WP-ID-020` → `DONE` ; pas de `ASP-ID` dédié (validation transverse `NR-ID`/`CA-NR`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §19.

## `[2026-12-16]` — `WP-ID-022` (`INC-03` / `LOT-ID-09`) : évaluation et extension `account_operation` (Outbox)

- **Périmètre** : `account_operation` confirmé comme support Outbox ; cycle de vie formalisé ; jitter + claim worker. **Sans migration**, **sans dépendance**.
- **Livraison** :
  - `docs/contrats/synchronisation/account-operation-outbox.md` (`sync-outbox-v1.0`) : évaluation réutilisation, cycle de vie, politique de reprise, claim worker, reports (`WP-ID-023/029/030/069/070`).
  - `AspenOperationsProperties.RetryProperties` : `jitterRatio` (défaut `0.2`, clamp `[0,1]`, ctor 3 args conservé) + `jitter-ratio` dans `application*.yaml`.
  - `AccountOperationServiceProvider.computeBackoffDelayMs` : backoff exponentiel × jitter `ThreadLocalRandom` (`09-009`).
  - `AccountOperationRepository.findDueFailedOperationsForUpdateSkipLocked` + `AccountOperationService.claimDueOperations(now, limit≤100)` : réservation atomique des opérations `FAILED` échues (`09-007/008` groundwork worker).
- **Tests** : provider `2→5` (bornes jitter, claim→PROCESSING, cap) ; repo IT `3→4` (claim filtré FAILED+échu) ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:40 min`, **`257`** tests, Spotless `328/328`. **JaCoCo** : `82,69 %`/`58,38 %`/`82,49 %`.
- **Traçabilité** : `WP-ID-022` → `DONE` ; `ASP-ID-INC-09-001,004,005,009` → `IMPLEMENTED` ; `09-007/008` evidence actualisée.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §20.

## `[2026-12-16]` — `WP-ID-023` (`INC-03` / `LOT-ID-09`) : atomicité Outbox (`09-002/003`)

- **Périmètre** : garantir l'atomicité modification locale ↔ intention de synchronisation et l'exécution des appels distants après commit local. **Sans migration, sans dépendance.**
- **Constat** : `AccountOperationServiceProvider` (`CREATE_IDENTITY`, retry) respectait déjà le pattern 3 transactions ; `ProfileFileServiceProvider` violait `09-002` — `profile_file` et `account_operation` commités dans **deux transactions distinctes** (fenêtre d'orphelin), et résultat d'échec/succès non atomique.
- **Livraison** :
  - `initiateUpload` : `ProfileFile(INITIATED)` + `startExternalOperation` dans **un seul** `transactionTemplate.execute` (`AtomicReference<UUID>`) ; appel `createPresignedUpload` strictement post-commit.
  - Échec presign : `failExternalOperation` + `markFileStatus(FAILED)` regroupés en un commit.
  - `performDeletion` : transition `DELETED` + `completeExternalOperation` regroupées en un commit.
  - Jointure `PROPAGATION_REQUIRED` : le service `account_operation` participe à la tx ambiante de l'appelant.
  - Contrat `account-operation-outbox.md` → `sync-outbox-v1.1` §4 (tableau des flux + garanties + limite lease `WP-ID-029`).
- **Tests** : `ProfileFileServiceProviderTest` `2→6` ; `AccountOperationServiceProviderTest` `5→6` ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `05:12 min`, **`262`** tests, Spotless `328/328`. **JaCoCo** : `82,97 %`/`58,47 %`/`82,74 %`.
- **Traçabilité** : `WP-ID-023` → `DONE` ; `ASP-ID-INC-09-002/003` → `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §21.

## `[2026-12-16]` — `WP-ID-024` (`INC-03` / `LOT-ID-10`) : Inbox persistante des événements

- **Périmètre** : réception durable + déduplication + acquittement des événements entrants Keycloak. Migration `V12` (`EXPAND_CONTRACT`).
- **Livraison** :
  - `V12__create_inbox_event.sql` : table `inbox_event` (`dedup_key` UNIQUE, `source`, `event_type`, `status` `RECEIVED/PROCESSED/FAILED`, `attempt_count`, erreurs bornées, `received_at`/`processed_at`).
  - `enums/InboxEventStatus`, `session/entities/InboxEvent`, `session/repository/InboxEventRepository`.
  - `SessionSyncServiceProvider.ingestSingleEvent` refactoré : `[Tx1]` réception `RECEIVED` dédupliquée → résolution identité → `[Tx2]` `session_event` + session + `PROCESSED` atomique ; échec → `[Tx3]` `FAILED(code)` rejouable ; `UNKNOWN_IDENTITY` explicite ; exception unitaire isolée (ne bloque plus le poll).
  - Contrat `docs/contrats/synchronisation/inbox-evenements.md` (`inbox-events-v1.0`).
- **Tests** : `InboxEventRepositoryIntegrationTest` `2` ; `SessionSyncServiceProviderTest` `4` ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:38 min`, **`268`** tests, Spotless `333/333`. **JaCoCo** : `83,06 %`/`58,60 %`/`82,90 %`.
- **Traçabilité** : `WP-ID-024` → `DONE` ; `ASP-ID-INC-10-007/008` → `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §22.

## `[2026-12-16]` — `WP-ID-028` (`INC-03` / `LOT-ID-09` + `LOT-ID-18`) : déduplication des opérations & conventions d'idempotence

- **Périmètre** : `ASP-ID-INC-09-011` (résultats distants incertains — anti double exécution) + `ASP-ID-INC-18-051` (conventions d'idempotence mutualisées). Aucun changement de schéma.
- **Livraison** :
  - `configs/idempotency/IdempotencySupport` : `MAX_IDEMPOTENCY_KEY_LENGTH` (150), `sha256Hex` (payloads canoniques), `resolveKeyOrAuto` / `resolveOptionalKey` — jamais de secret dans les clés.
  - `AccountOperationRepository.findByOperationTypeAndIdempotencyKeyForUpdateSkipLocked` : lecture verrouillée `FOR UPDATE SKIP LOCKED` sur `(operation_type, idempotency_key)`.
  - `AccountOperationServiceProvider.startExternalOperation` durci : `COMPLETED` → id existant sans nouvel insert ; `PROCESSING`/`CANCELLED` → `INVALID_STATE_TRANSITION` ; `FAILED`/`PENDING` → `PROCESSING` + `attemptCount+1` ; insert concurrent perdu sur `uq_account_operation_type_idempotency` → relecture et rejeu des règles sur la ligne gagnante.
  - Refactor délégué vers `IdempotencySupport` : `AccountOperationServiceProvider`, `AccountLifecycleServiceProvider`, `EmailChangeServiceProvider`, `ProfileFileServiceProvider`, `SessionSyncServiceProvider` (hash de déduplication d'événements `hash:` préservé).
  - Contrat `docs/contrats/synchronisation/account-operation-outbox.md` → `sync-outbox-v1.2` §4bis.
- **Tests** : `AccountOperationServiceProviderTest` `6→10` (COMPLETED idempotent, PROCESSING rejeté, FAILED reclaim, race contrainte unique) ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:28 min`, **`272`** tests, Spotless `334/334`. **JaCoCo** : `83,22 %`/`58,80 %`/`83,09 %`.
- **Traçabilité** : `WP-ID-028` → `DONE` ; `ASP-ID-INC-09-011` + `ASP-ID-INC-18-051` → `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §23.

## `[2026-12-16]` — `WP-ID-032` (`INC-03` / `LOT-ID-12`) : révocation Security-First (`ASP-ID-INC-12-010/013`)

- **Périmètre** : ordre « restriction durable avant révocations » pour les transitions restrictives du cycle de vie. Aucun changement de schéma ni dépendance.
- **Livraison** :
  - `AccountLifecycleServiceProvider.executeTransition` réordonnée : pour `SUSPEND`/`DISABLE`/`DELETE`, `applyLifecycleTransition` (statut) + `account_lifecycle_history` commit dans une transaction **avant** `setUserEnabled(false)` + `revokeSessions` + hook sessions. Échec distant ⇒ compte déjà restreint (`ActiveAccountChecker`), op `FAILED` + `next_retry_at`, retry rejoue la partie distante (transition sautée si déjà appliquée). `ACTIVE` (réactivation) inchangé.
  - Contrat `account-operation-outbox.md` → `sync-outbox-v1.3` §4 (ligne lifecycle restrictif + note Security-First).
- **Tests** : `AccountLifecycleServiceProviderTest` `2→4` (`InOrder` restriction avant Keycloak ; échec distant garde la restriction + op FAILED) ; `AdminLifecycleAndQueryIntegrationTest` attente mise à jour (`SUSPENDED` au lieu de `ACTIVE` après échec revoke — nouveau comportement nominal) ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:05 min`, **`274`** tests, Spotless `334/334`. **JaCoCo** : `83,26 %`/`58,98 %`/`83,15 %`.
- **Traçabilité** : `WP-ID-032` → `DONE` ; `ASP-ID-INC-12-010` + `ASP-ID-INC-12-013` → `IMPLEMENTED` ; restriction Security-side dédiée reste `OPEN-DEC-07`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §24.

## `[2026-12-16]` — `WP-ID-029` (`INC-03` / `LOT-ID-09`) : worker Outbox & reprises mutualisées (`ASP-ID-INC-09-006/007/008`)

- **Périmètre** : worker planifié de traitement des `account_operation` + récupération des opérations abandonnées. Aucune migration ; une propriété de configuration ajoutée.
- **Livraison** :
  - `AspenOperationsProperties.WorkerProperties` (`enabled`, `fixed-delay` `PT15S`, `batch-size` `20`≤100, `stale-processing-timeout` `PT5M`) + `@ConstructorBinding` (record multi-constructeurs) ; `application.yaml`/`application-test.yaml` (`worker.enabled=false` en test).
  - `AccountOperationRepository.findStaleProcessingOperationsForUpdateSkipLocked` : `PROCESSING` dont `updated_at` dépasse la lease.
  - `AccountOperationServiceProvider.processDueOperations` (`@Scheduled`) : `recoverStaleProcessingOperations` → `FAILED`/`LEASE_EXPIRED` + backoff borné (définitif si `max-attempts`) puis `claimDueOperations` + `dispatchClaimedOperation` mutualisé avec le retry admin ; exécution isolée par opération.
  - Contrat `account-operation-outbox.md` → `sync-outbox-v1.4` §5bis.
- **Tests** : `AccountOperationServiceProviderTest` `10→15` (lease recovery retryable/exhausted, drain batch, isolation panne, worker désactivé) ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `03:13 min`, **`279`** tests, Spotless `334/334`. **JaCoCo** : `83,19 %`/`59,07 %`/`83,04 %`.
- **Traçabilité** : `WP-ID-029` → `DONE` ; `ASP-ID-INC-09-006/007/008` → `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §25.

## `[2026-12-16]` — `WP-ID-033` (`INC-03`) : validation concurrence & pannes (`ASP-ID-INC-09-006/007/008`, `10-007/008`)

- **Périmètre** : preuves d'intégration Testcontainers de la concurrence et des pannes sur `account_operation` (Outbox) et `inbox_event` (Inbox). Aucun changement de code métier.
- **Livraison** :
  - `AccountOperationWorkerIntegrationTest` (nouveau, `account/services/providers`) : double claim concurrent `claimDueOperations` (2 threads, `SKIP LOCKED`) → ensembles disjoints + union exhaustive ; cycle lease `PROCESSING` abandonné → `FAILED`/`LEASE_EXPIRED` → reclaim avec `attemptCount+1`.
  - `InboxEventRepositoryIntegrationTest` `2→3` : insertion concurrente même `dedup_key` → 1 succès + 1 `DataIntegrityViolationException`, single row.
- **Tests** : `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:05 min`, **`282`** tests, Spotless `335/335`. **JaCoCo** : `83,19 %`/`59,07 %`/`83,06 %`.
- **Traçabilité** : `WP-ID-033` → `DONE` ; evidences `09-006/007/008` + `10-007/008` enrichies (statuts `IMPLEMENTED` inchangés).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §26.

## `[2026-12-16]` — `WP-ID-025` (`INC-03` / `LOT-ID-10`) : normalisation des événements Keycloak (`ASP-ID-INC-10-001/002`)

- **Périmètre** : catalogue des événements Keycloak utiles + contrat événementiel versionné. Aucune migration ni dépendance.
- **Livraison** :
  - `KeycloakEventCatalogue` (`session/services`) : `evenements-keycloak-v1.0`, mapping canonique 7 types Keycloak → `SessionEventType`, bornes (`RAW_TYPE` 60, `EXTERNAL_EVENT_ID` 200), `isConsumed`.
  - `KeycloakEventNormalizer` (`@Component`) : `KeycloakUserEventRepresentation` → `NormalizedEvent` (type, `externalEventId` `id`|`hash:` SHA-256 inchangé, `occurredAt` fallback horloge, `result` SUCCESS/FAILURE, `userAgent` borné, `metadata.clientId`) ; `null` si non consommé/incomplet.
  - `SessionSyncServiceProvider` refactoré : helpers dupliqués supprimés, injection du normaliseur ; upsert session basé sur `NormalizedEvent`.
  - Contrat `docs/contrats/synchronisation/catalogue-evenements-keycloak.md` ; `inbox-evenements.md` avant-rapport mis à jour.
- **Tests** : `KeycloakEventNormalizerTest` (8) ; `SessionSyncServiceProviderTest` inchangé 4/4 (non-régression) ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:00 min`, **`290`** tests, Spotless `338/338`. **JaCoCo** : `83,50 %`/`59,96 %`/`83,36 %`.
- **Traçabilité** : `WP-ID-025` → `DONE` ; `ASP-ID-INC-10-001`/`10-002` → `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §27.

## `[2026-12-16]` — `WP-ID-026` (`INC-03` / `LOT-ID-10`) : Event Listener SPI & interface interne (`ASP-ID-INC-10-003` partiel, `10-006`)

- **Périmètre** : contrat SPI `event-listener-spi-v1.0` + endpoint interne sécurisé de réception des événements poussés. Aucune migration ni dépendance.
- **Livraison** :
  - `InternalServiceAuthGuard` (`configs/security`) : double barrière allowlist `azp`/`client_id` + `required-scopes` extraite d'`InternalPermissionsRestController` (réutilisée par les deux endpoints internes).
  - `POST /api/v1/internal/session-events` (`InternalSessionEventRestController`) : batch `@NotEmpty @Size(max=200)` de `KeycloakUserEventRepresentation` → `SessionSyncService.ingestPushedEvents` → pipeline Inbox `ingestSingleEvent` (même `dedup_key` que le polling ⇒ doublons SPI/polling neutralisés) ; `202 {received, ingested}`.
  - DTOs `SessionEventsIngestRequest`/`SessionEventsIngestResponse` ; enregistrement `EndpointSecurityCatalog` + `EndpointExemptions` (`INTERNAL_SERVICE`, gate 80→81).
  - Contrat `docs/contrats/synchronisation/event-listener-spi.md` : payload, auth `RG-10-001`, at-least-once `RG-10-004`, non-blocage `ASP-10-005`, dédup §5, artefact SPI Keycloak documenté §6 (hors dépôt).
- **Tests** : `InternalSessionEventControllerIntegrationTest` (4 : ingestion Inbox complète, dédup push×3, 403 client, 400/ignoré) ; `SessionSyncServiceProviderTest` `4→5` (batch count) ; `InternalPermissionsRestControllerTest` adapté à la garde ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `03:30 min`, **`295`** tests, Spotless `343/343`. **JaCoCo** : `83,59 %`/`60,21 %`/`83,44 %`.
- **Traçabilité** : `WP-ID-026` → `DONE` ; `ASP-ID-INC-10-006` → `IMPLEMENTED`, `10-003` → `PARTIALLY_IMPLEMENTED` ; `RG-10-001/002/003/004/005/006/011/012` → `IMPLEMENTED` ; `CA-10-001..006,014` → `VALIDATED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §28.

## WP-ID-027 — Polling natif étendu & checkpoints persistés (`LOT-ID-10`, `P1`, 2026-12-16)
- **Contexte** : `ASP-ID-INC-10-011/012/013` — le polling `GET /events` ne lisait qu'une page unique `0..200` sans état durable ni chevauchement ; `RG-10-007/010`.
- **Livraison** :
  - Migration `V13__create_session_poll_checkpoint.sql` (EXPAND_CONTRACT) : `checkpoint_key` PK (`KEYCLOAK_EVENTS`), `window_from/to`, `max_event_time`, `events_seen`, `scan_complete`, `CHECK` fenêtre/volume.
  - `SessionPollCheckpoint` + `SessionPollCheckpointRepository` ; `AspenSessionProperties` étendu (`polling-lookback-days` défaut 1 borné `0..7`, `polling-max-pages` défaut 10 borné `1..50`).
  - `SessionSyncServiceProvider.pollKeycloakEvents` : fenêtre `[today-lookback, today]`, pagination `first=page*200`/`max=200` jusqu'à page courte/vide ou plafond (plafond pleine ⇒ `scan_complete=false`, re-scan au prochain poll), checkpoint persisté **après** ingestion complète — échec checkpoint journalisé sans bloquer.
  - Contrat `docs/contrats/synchronisation/polling-checkpoints.md` (`polling-checkpoints-v1.0`) : fenêtre/chevauchement, pagination, checkpoint post-persistance, concurrence advisory lock `700_001`.
- **Tests** : `SessionSyncServiceProviderTest` `5→8` (pagination multi-pages, plafond → `scan_complete=false`, checkpoint après ingest, relecture dédupliquée) ; `SessionPollCheckpointRepositoryIntegrationTest` (2 : upsert + contraintes CHECK) ; `./mvnw.cmd verify` → **`BUILD SUCCESS`** `03:42 min`, **`300`** tests, Spotless `346/346`. **JaCoCo** : `83,65 %`/`60,22 %`/`83,48 %`.
- **Traçabilité** : `WP-ID-027` → `DONE` ; `ASP-ID-INC-10-011/012/013` → `IMPLEMENTED` ; `RG-10-007/010` → `IMPLEMENTED` ; `CA-10-009/010/011` → `VALIDATED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §29.

## `[2026-12-16]` — `WP-ID-030` (`INC-03` / `LOT-ID-10`) : Ordonnancement des événements hors-ordre (`ASP-ID-INC-10-014`)

- **Contexte** : `ASP-ID-INC-10-014` — traiter les événements reçus dans un ordre différent de leur production ; `RG-10-007/008/009/014`, `CA-10-008`.
- **Constat** : l'implémentation existait déjà (`WP-ID-027`) — tri `occurredAt` à l'ingestion (polling paginé + `ingestPushedEvents` SPI), watermark `user_session.last_event_at` (V14), stale ignoré pour la projection avec `metadata.ignoreReason=STALE_EVENT`, réconciliation 60 min source d'autorité. **Aucun changement de code métier requis** (`REUSE_FIRST`) ; la crainte d'une régression watermark sur `occurredAt` null est levée : `KeycloakEventNormalizer` substitue l'horloge (`occurredAt` jamais null).
- **Livraison** : 5 tests de preuve dans `SessionSyncServiceProviderTest` (`8→13`) — stale `LOGIN` ignoré + motif tracé, stale `REMOVE_SESSION` ne révoque pas, événement plus récent avance le watermark, batch SPI désordonné trié (`LOGOUT`/`LOGIN` inversés ⇒ `REVOKED` final), `occurredAt` absent ⇒ horloge réception.
- **Tests** : `./mvnw.cmd verify` → **`BUILD SUCCESS`** `04:01 min`, **`305`** tests, Spotless `346/346`. **JaCoCo** : `83,76 %`/`60,53 %`/`83,64 %`.
- **Traçabilité** : `WP-ID-030` → `DONE` ; `ASP-ID-INC-10-014` → `IMPLEMENTED` ; `RG-10-008/009/014` → `IMPLEMENTED` ; `CA-10-008` → `VALIDATED` ; contrat `inbox-events-v1.1`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §29.

## `[2026-12-16]` — `WP-ID-031` (`INC-03` / `LOT-ID-10`) : Métriques événementielles & administration des échecs (`ASP-ID-INC-10-015/016`)

- **Périmètre** : harmoniser traçabilité/métriques (`10-015` EXTEND) + administration contrôlée des événements Inbox en échec (`10-016` BUILD, `RG-10-013`). Migration `V15`, contrat `inbox-events-v1.2`.
- **Livraison** :
  - `V15__extend_inbox_event_payload.sql` : `inbox_event.payload` jsonb (snapshot normalisé sans secret, nullable — pré-V15 non rejouable).
  - `SessionSyncServiceProvider` : `payloadMap`/`normalizedFromPayload`, extraction `processInboxReceipt` mutualisé (ingestion + rejeu), compteur `aspen.session.events` (`outcome`/`type`), `searchInboxEvents`/`getInboxEvent`/`retryInboxEvent` (claim `FOR UPDATE SKIP LOCKED`, audit `INBOX_EVENT_RETRY`).
  - `InboxEventResponse` + `InboxEventMapper` (MapStruct) ; `AdminInboxEventRestController` `/api/v1/admin/inbox-events` (GET liste bornée, GET détail, POST `/{id}/retry`) ; `PermissionCode.INBOX_EVENT_READ/RETRY` ; catalogue 81→84.
- **Tests** : `SessionSyncServiceProviderTest` `13→19` (retry payload→PROCESSED+audit, 409 non-FAILED/sans payload, 404, recherche bornée/filtre/tri, métriques) ; `AdminInboxEventIntegrationTest` (2 : cycle complet FAILED→PROCESSED+audit+403 DENY) ; gate 84 endpoints ; `./mvnw.cmd verify` → **`BUILD SUCCESS`**, **`313`** tests, Spotless `350/350`. **JaCoCo** : `83,91 %`/`60,53 %`/`83,83 %`.
- **Traçabilité** : `WP-ID-031` → `DONE` ; `ASP-ID-INC-10-015`/`10-016` → `IMPLEMENTED` ; `RG-10-013` → `IMPLEMENTED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §30.

## `[2026-12-16]` — `WP-ID-019` (`INC-02` / `LOT-ID-08`) : Harmonisation de la validation des profils (`ASP-ID-INC-08-004/008/009/011/012/013`)

- **Périmètre** : harmoniser les validations FE/Identity/Keycloak/PG (`08-004`), synchroniser les noms vers Keycloak post-provisionnement (`08-008`), renforcer la normalisation des coordonnées (`08-009`), distinguer vérifié/déclaratif (`08-011`), contrôle de concurrence (`08-012`), état de sync consultable (`08-013`). Migration `V16`, contrat `attributs-utilisateur-v1.2`.
- **Constat** : `@Version` existait sur `user_identity` (V10) mais pas `user_contact` ; aucune sync post-provisioning des noms ; normalisation téléphone = `strip` seul ; aucun état de sync exposé.
- **Livraison** :
  - `V16__extend_profile_sync_and_contact_version.sql` : `user_identity.keycloak_sync_status` (`SYNCED`/`PENDING`/`FAILED`, CHECK) + `keycloak_profile_synced_at` ; `user_contact.version` (`@Version`) ; CHECK `names_normalized`/`phone_normalized`/`contact_value_normalized` après normalisation des données existantes (EXPAND_CONTRACT).
  - `KeycloakAdminService.updateUserProfile(keycloakUserId, firstName, lastName)` (`PUT /admin/realms/{realm}/users/{id}`) ; `firstName`/`lastName` → `REPLICATE_ON_WRITE` dans le catalogue.
  - `UserIdentityServiceProvider.updateProfileByKeycloakSubject` refondu en **3 phases** `TransactionTemplate` (AGENTS §5) : (1) tx courte application locale + `PENDING` si noms changés ; (2) appel Keycloak hors tx ; (3) tx courte `SYNCED`+`syncedAt` ou `FAILED` — échec KC non bloquant (`IDENTITY_DB` font foi), métrique `aspen.identity.profile.syncs`.
  - `ContactNormalizer` (`configs/identity`) : source unique email `trim`+lower, téléphone `+`+chiffres `^\+?[0-9]{6,15}$`, noms `trim`+espaces consolidés — partagée identity/contact ; `ErrorCode.CONCURRENT_MODIFICATION` + `GlobalExceptionHandler` (`OptimisticLockingFailureException` → `409`).
  - `UserIdentityResponse` expose `keycloakSyncStatus`/`keycloakProfileSyncedAt` ; `verifiedAt`/`emailVerified` restent `writeAccess=NONE` (déclaratif par défaut).
- **Tests** : `UserIdentityServiceProviderTest` `18→20` (sync SYNCED+appel KC, FAILED sans échec local, pas d'appel si noms inchangés, normalisation téléphone) ; `ContactNormalizerTest` (5) ; `KeycloakAdminServiceProviderTest` `7→8` (+`updateUserProfile`, timeouts test robustes) ; `GlobalExceptionHandlerTest` `2→3` (409) ; `UserAttributeCatalogueGateTest` (catalogue v1.2, `REPLICATE_ON_WRITE` `{firstName,lastName}`) ; `ProfileAndEmailChangeIntegrationTest` (stub PUT KC + `keycloakSyncStatus=SYNCED`) ; `UserIdentityRestControllerIntegrationTest` (téléphone normalisé `+33612345678`).
- **Tests** : `./mvnw.cmd verify` → **`BUILD SUCCESS`**, **`322`** tests, Spotless `353/353`. **JaCoCo** : voir VALIDATION_REPORT §31.
- **Traçabilité** : `WP-ID-019` → `DONE` ; `ASP-ID-INC-08-004/008/009/011/012/013` → `IMPLEMENTED` ; `RG-08-005/007/009/012` → `IMPLEMENTED` ; `CA-08-001..012` → `VALIDATED` ; `DEC-IMPL-38` acté.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §31.

## `[2026-12-16]` — `WP-ID-021` (`INC-02` solde) : Validation des migrations Flyway & non-régression provisionnement

- **Périmètre** : tests Flyway + non-régression `INC-02`. `REUSE_FIRST` — aucun code métier modifié.
- **Livraison** : `FlywayMigrationTest` `1→4` tests — ordre `V1..V16` appliqué `SUCCESS`, 22 tables métier, 7 colonnes clés (`username`, `version`, `keycloak_sync_status`, `keycloak_profile_synced_at`, `user_contact.version`, `inbox_event.payload`, `last_event_at`), 7 contraintes (`chk_*`/`uq_*`) via `information_schema`.
- **Non-régression** : provisionnement couvert par `AccountOnboardingIntegrationTest` (idempotence, ré-invitation, activation `12h`, anti-abus) + repository ITs unicité/CHECK ; `RG-08-010`/`011` prouvés par gate catalogue + fail-closed security.
- **Tests** : `./mvnw.cmd verify` → **`BUILD SUCCESS`**, **`325`** tests, Spotless `353/353`. **JaCoCo** : `84,09 %`/`60,88 %`/`84,01 %`.
- **Traçabilité** : `WP-ID-021` → `DONE` ; `RG-07-001/002/006`, `RG-08-008/010/011` → `IMPLEMENTED` ; `CA-07-001/006` → `VALIDATED` ; **`INC-02` soldé**.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §32.

## `[2026-12-16]` — `LOT-ID-11` phase 1 : Moteur de réconciliation Identity ↔ Keycloak (`ASP-ID-INC-11-001..014`)

- **Périmètre** : moteur de réconciliation incrémentale (`INC-03`). Migration `V17` EXPAND_CONTRACT, contrat `reconciliation-v1.0`, `DEC-IMPL-39`.
- **Constat** : aucune infrastructure de réconciliation n'existait ; `UserAttributeCatalogue` (`attributs-utilisateur-v1.2`) fournit autorité + politique de réplication par attribut — socle de comparaison (`11-004`).
- **Livraison** :
  - `V17__create_reconciliation_tables.sql` : `reconciliation_run` (type `INCREMENTAL`/`FULL`/`TARGETED`, statut, fenêtre, compteurs `CHECK>=0`) + `reconciliation_divergence` (attribut, valeurs assainies, sévérité, politique, statut, résolution) ; unicité `(run_id, identity, attribute)`.
  - `ReconciliationService`/`ReconciliationServiceProvider` : runs incrémental (depuis dernier run + `keycloak_sync_status=FAILED`), full planifié `P1D`, ciblé ; comparaison limitée aux attributs `REPLICATE_*` du catalogue ; politiques `AUTO_FIX_LOCAL` (noms → `updateUserProfile`/`updateUserAccountFields` **hors transaction**, `AUTO_FIX_FAILED` si échec KC), `HUMAN_REVIEW` (email/username → `PENDING_HUMAN`, jamais auto), `ESCALATE_SECURITY` (lien `keycloakUser` cassé → `ESCALATED`) ; pipeline `TransactionTemplate` 3 phases (AGENTS §5) ; lot borné `batch-size` ≤1000.
  - `AdminReconciliationRestController` `/api/v1/admin/reconciliation/*` : `POST /runs`, `GET /runs[/{id}]`, `GET /divergences[/{id}]` (filtres `runId`/`status`, tri whitelisté, `size`≤100), `POST /divergences/{id}/resolve` (`APPLY_LOCAL`/`APPLY_REMOTE` noms/`IGNORE`, `400`/`409` gardes) — permissions `RECONCILIATION_READ`/`RUN`/`RESOLVE` ; `AspenReconciliationProperties` + `application.yaml`.
  - Métriques `aspen.reconciliation.runs`/`auto_fixes`, audit `RECONCILIATION_RUN`/`RECONCILIATION_DIVERGENCE_RESOLVE`.
- **Tests** : `ReconciliationServiceProviderTest` (11) ; `AdminReconciliationIntegrationTest` (2, Testcontainers + WireMock, scheduling désactivé) ; `FlywayMigrationTest` `V16→V17` ; `EndpointClassificationGateTest` `84→90` endpoints.
- **Tests** : `.\mvnw.cmd verify` → **`BUILD SUCCESS`**, **`338`** tests, Spotless `353/353`. **JaCoCo** : `83,87 %`/`60,46 %`/`83,94 %`.
- **Traçabilité** : `ASP-ID-INC-11-001..014` → `IMPLEMENTED` ; `RG-ID-INC-11-001..005/007/008/009/010/011/012` → `IMPLEMENTED`, `RG-11-006` → `PARTIALLY_IMPLEMENTED` (garde de statut, pas de relecture de valeur distante) ; `CA-ID-INC-11-001..004/007..012` → `VALIDATED`, `CA-11-005/006` → `PARTIALLY_IMPLEMENTED` (escalade = statut local, pas d'appel Security ; obsolescence partiellement gardée).
- **Phase 2 reportée** : conflits `user_contact`, escalade Security formelle, `APPLY_REMOTE` email/username, rétention des runs, UI.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §33.

## `[2026-12-16]` — `LOT-ID-11` phase 2 : Garde d'obsolescence & rétention (`RG-11-006`, `CA-11-005/006`, `11-014` EXTEND)

- **Périmètre** : solder les `PARTIALLY_IMPLEMENTED` de phase 1 sans inventer de contrat (`DEV-AI-11`). Contrat `reconciliation-v1.1`, `DEC-IMPL-40`, `OPEN-DEC-09`.
- **Livraison** :
  - `ensureResolutionNotStale` : avant `APPLY_LOCAL`/`APPLY_REMOTE` (`IGNORE` exempté), relecture `GET /users/{id}` — `remote_value` modifié ou utilisateur disparu ⇒ divergence rafraîchie (`remote_value` courant, statut `OPEN`) + `409 CONCURRENT_MODIFICATION`, aucun appel KC d'écriture.
  - `purgeExpiredRuns` : `@Scheduled` quotidien (`retention-purge-interval`), runs > `aspen.reconciliation.retention` (`P90D` défaut) supprimés par lot de 500 (divergences d'abord, FK cascade en filet), métrique `aspen.reconciliation.purged_runs`.
  - `OPEN-DEC-09` : escalade Security formelle des divergences `ESCALATE_SECURITY` — aucun contrat existant, statut local `ESCALATED` + audit conservés.
- **Tests** : `ReconciliationServiceProviderTest` `11→14` (rejet 409 + refresh `OPEN` + zéro écriture KC, purge suppression, purge no-op) ; IT `AdminReconciliationIntegrationTest` 2/2 inchangée (`IGNORE` exempté de la garde).
- **Tests** : `.\mvnw.cmd verify` → voir §34 (VALIDATION_REPORT).
- **Traçabilité** : `RG-ID-INC-11-006` → `IMPLEMENTED` ; `CA-ID-INC-11-006` → `VALIDATED` ; `CA-ID-INC-11-005` reste `PARTIALLY_IMPLEMENTED` (`OPEN-DEC-09`).
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §34.

## `[2026-12-16]` — Reports `INC-03` : worker Inbox asynchrone & backoff (`ASP-ID-INC-10-009/010`)

- **Périmètre** : traitement asynchrone des événements Inbox (`10-009`) + reprises/échecs avec backoff (`10-010`). Migration `V18`, contrat `inbox-events-v1.3`.
- **Constat** : les `FAILED`/`RECEIVED` étaient retentés au poll suivant sans backoff ni plafond — un événement empoisonné était retraité à chaque poll.
- **Livraison** :
  - `V18__extend_inbox_event_retry_schedule.sql` : `inbox_event.next_attempt_at` + index partiel `(next_attempt_at) WHERE status IN ('RECEIVED','FAILED')` (EXPAND_CONTRACT).
  - `SessionSyncServiceProvider.processDueInboxEvents`/`drainDueInboxEvents` : `@Scheduled` `inbox-worker-interval` (`PT30S`) + advisory lock `700_004`, claim `FOR UPDATE SKIP LOCKED` (`findDueIdsForUpdateSkipLocked` : `RECEIVED` ou `FAILED` sous `max-attempts`, backoff échu, `payload IS NOT NULL`, lot ≤500), pipeline `processInboxReceipt` mutualisé — aucun appel Keycloak.
  - Backoff borné : échec ⇒ `next_attempt_at = now + min(base*2^(attempts-1), max)` (`PT1M`/`PT1H`) ; claim worker incrémente `attempt_count` ; `>= inbox-max-attempts` (20) ⇒ échec définitif ; `PROCESSED`/rejeu admin ⇒ échéance effacée ; payload non rejouable ⇒ `FAILED(UNREPLAYABLE_PAYLOAD)`.
  - `AspenSessionProperties` +5 champs (`inbox-worker-*`, `inbox-backoff-*`, `inbox-max-attempts`) + `application.yaml`.
- **Tests** : `SessionSyncServiceProviderTest` `19→23` (drain FAILED→PROCESSED, backoff 2 min, cap 1 h, skip non éligible) ; `FlywayMigrationTest` `V17→V18` ; IT existantes inchangées.
- **Tests** : `.\mvnw.cmd verify` → voir §35 (VALIDATION_REPORT).
- **Traçabilité** : `ASP-ID-INC-10-009/010` → `IMPLEMENTED` ; `CA-ID-INC-10-007/012` → `VALIDATED`.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §35.

## `[2026-12-16]` — Audit & clôture des résidus `INC-03` (Outbox/Inbox/Session)

- **Périmètre** : 19 exigences `PARTIALLY_IMPLEMENTED` (`ASP-ID-INC-09-010/014/015/016`, `10-003/004/005`, `12-002..016`). Migration `V19`, contrat `evenements-keycloak-v1.1`.
- **Audit** (`DEV-AI-01`) : classification transitoire/définitif Outbox, atomicité publication, non-blocage auth, endpoints révocation, statuts session, rétention et permissions déjà livrés par `WP-ID-019/022..033` + `LOT-ID-11`.
- **Vrais gaps implémentés** :
  - `12-005` : `SessionStatus.TERMINATED` (V19, CHECK élargi) — `LOGOUT`→`TERMINATED` (fin naturelle) vs `REMOVE_SESSION`/`SESSION_REVOKED`→`REVOKED` (administratif) ; états terminaux étendus dans `SessionServiceProvider`.
  - `12-016` : compteur Micrometer `aspen.session.revocations` (`scope`×`outcome`) sur les 4 chemins de révocation.
- **Upgrades par preuve** (aucun code) : `09-010` (transitoire/définitif), `09-014` (`@Version`→409 + `request_hash` + réconciliation), `10-004/005` (commit avant claim worker, auth non bloquée), `12-002..004/007..009/011/012/014/015`.
- **Reports assumés** : `09-015`→`WP-ID-069`, `09-016`/`CA-09-014`→`WP-ID-070`, `10-003`→jar SPI externe.
- **Tests** : `SessionSyncServiceProviderTest` `23→24` (`shouldDistinguishRevokedFromTerminatedSession`), `SessionServiceProviderTest` `3→4` (métriques), `FlywayMigrationTest` V19, `KeycloakEventNormalizerTest` contrat v1.1 ; `mvnw verify` → §36.
- **Traçabilité** : 16 exigences `IMPLEMENTED`, 28 règles `IMPLEMENTED`, 28 critères `VALIDATED` ; **`INC-03` soldé** hors dépendances externes déclarées.
- **Preuve** : [`VALIDATION_REPORT.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/VALIDATION_REPORT.md) §36.

## 2026-12-16 — `WP-ID-069`/`WP-ID-070` : conservation & métriques synchronisation (`INC-03` soldé)

- **`09-015` conservation** : purges planifiées quotidiennes sous verrous consultatifs — `account_operation` `COMPLETED`/`CANCELLED` > `aspen.operations.retention.completed-retention` (`P180D`, verrou `700_005`, métrique `aspen.operations.purged`) ; `audit_entry` > `aspen.audit.retention` (`P1095D` — clé yaml existante désormais appliquée, verrou `700_006`) ; `inbox_event` `PROCESSED` > `history-retention` (`P90D`, verrou `700_003` existant). États non terminaux conservés. Aucune migration.
- **`09-016`/`CA-09-014` métriques** : jauges `aspen.operations.backlog` + `aspen.session.inbox.backlog` ( AtomicReference alimentées par les workers), compteur `aspen.account.operations.worker{operation_type,outcome}`.
- **Propriétés** : `AspenOperationsProperties.retention` + `AspenAuditProperties.retention` dans `application.yaml`.
- **Tests** : `AccountOperationServiceProviderTest` `15→17`, `AuditServiceIntegrationTest` `1→2` ; `mvnw verify` → §37 (**350/350**, Spotless 374/374).
- **Traçabilité** : `09-015/016`, `CA-09-014` clos ; contrat `sync-outbox-v1.5` ; **`INC-03` intégralement soldé** (hors `10-003` SPI externe, `WP-ID-071` alertes).

## 2026-12-16 — `WP-ID-071` : supervision, alertes et runbook (`INC-19` observabilité)

- **Livrables** (`docs/observabilite/`) : `alertes-prometheus.yml` (3 groupes, 11 règles warning/critical sur métriques réelles `aspen_*`), `dashboard-identity-service.json` (10 panneaux Grafana), `runbook-identity-service.md` (8 procédures de diagnostic/incident).
- **Test** : `ObservabilityAndOpenApiIntegrationTest` — assertions scrape `aspen_operations_backlog` + `aspen_session_inbox_backlog` (drain worker forcé, la jauge Inbox n'est enregistrée qu'au premier passage).
- **Preuve** : `mvnw verify` → **350/350**, Spotless 374/374 (`VALIDATION_REPORT` §38).
- **Traçabilité** : `INC-19-043/048/055/056/057/059/060` `IMPLEMENTED`. Reste : `INC-19-051/052` OpenTelemetry (dépendance `DEV-AI-07` + collecteur), `CA-19-*` `NOT_ASSESSED` (plateforme réelle requise).

## 2026-12-16 — `WP-ID-066` : seuils JaCoCo bloquants & baseline (`INC-19`)

- **`pom.xml`** : exécution `jacoco:check` en phase `verify` — seuils `INSTRUCTION`/`LINE`/`METHOD` ≥ 0,80, `BRANCH` ≥ 0,55 (BUNDLE).
- **Preuve blocage** : `BRANCH=0.99` → `BUILD FAILURE` ; `0.55` → `BUILD SUCCESS` (`All coverage checks have been met`).
- **`COVERAGE_BASELINE.md`** : baseline versionnée (84,09 %/60,49 %/84,17 %/85,10 %, 350 tests) + conditions d'exécution.
- **Traçabilité** : `19-005/006/010` `IMPLEMENTED`, `CA-19-010` `VALIDATED` ; `mvnw verify` 350/350.

## 2026-12-16 — `WP-ID-065` : consolidation du patrimoine de tests (`INC-19`)

- **`TEST_BASELINE.md`** : baseline reproductible (versions, commande, inventaire 76 fichiers/350 tests/33 contextes/28 Testcontainers+WireMock), compatibilité versions, anomalies documentées.
- **Reclassement** : `19-001..009` `IMPLEMENTED` ; **31 `CA-19-*` `VALIDATED`** avec preuves exécutables. Maintenus `NOT_ASSESSED` : Keycloak/Security réels (`RISK-05`), Step-Up/récupération (`INC-04/05`), E2E, tracing OTel, alertes plateforme.
- **Aucun code modifié** — preuve = `mvnw verify` §39 (350/350).

## 2026-12-16 — `WP-ID-072` : consolidation des preuves de validation (`INC-20-060`)

- **`VALIDATION_EVIDENCE_INDEX.md`** : index des 38 WP `DONE` → sections `VALIDATION_REPORT` + 9 contrats versionnés + quality gates + écarts résiduels documentés + règle de consolidation.
- **Traçabilité** : `INC-20-060` `IMPLEMENTED`, `CA-20-060` `VALIDATED`. Aucun code modifié.

## 2026-12-16 — `WP-ID-073` : profils Spring & secrets (`INC-20-001..012`)

- **`application-staging.yaml`** créé (durcissement = prod) ; `KeycloakGovernanceGateTest` gouverne désormais 5 fichiers.
- **`docs/ENVIRONMENT_VARIABLES.md`** : catalogue 72 variables `${VAR}` (défauts, contraintes prod, ISO-8601, secrets).
- **`docs/SECRETS_MANAGEMENT.md`** : inventaire secrets, interdiction code/contrats, isolation par env, procédures rotation (§4) et révocation compromis (§5).
- **Test** : `shouldApplyStrictChecksToStagingProfile` (staging = HTTPS/secrets/swagger stricts).
- **Preuve** : `mvnw verify` → **351/351**, JaCoCo seuils verts (§42). `INC-20-001..012` `IMPLEMENTED`, `CA-20-001..009` `VALIDATED`.

## 2026-12-16 — `WP-ID-074` : pipeline GitHub Actions & quality gates (`INC-20-013..018`)

- **`.github/workflows/ci.yml`** : job `verify` JDK 25 Temurin — `./mvnw -B verify` (compile+Spotless+351 tests Testcontainers/WireMock+seuils JaCoCo+gate tests contractuels) ; artefacts surefire/jacoco.
- **`docs/CI_CD.md`** : description pipeline + procédure d'activation branch protection (status check requis) pour `20-018`.
- **Traçabilité** : `INC-20-013..018` `IMPLEMENTED`, `CA-20-013..017` `VALIDATED` ; `CA-20-018` `NOT_ASSESSED` (activation GitHub réelle).

## 2026-12-16 — `WP-ID-075` : supply chain — scans, SBOM, exceptions, traçabilité (`INC-20-019..024`)

- **`pom.xml`** : `cyclonedx-maven-plugin` 2.9.3 (`makeAggregateBom`/package → `META-INF/sbom/application.cdx.json`, CycloneDX 1.5, 126 composants) ; `git-commit-id-maven-plugin` 10.0.2 (`revision` → `git.properties`) + `spring-boot:build-info` ; profil `supply-chain` avec OWASP `dependency-check-maven` 13.0.0 (`failBuildOnCVSS=7`, suppressions gouvernées).
- **`.github/dependabot.yml`** : alertes Maven + GitHub Actions hebdomadaires.
- **`dependency-check-suppressions.xml`** + **`docs/VULNERABILITY_EXCEPTIONS.md`** : registre d'exceptions (justification, CVSS ≤7, EXPIRY trimestrielle).
- **`SupplyChainGateTest`** (5 tests) : câblage pom, profil scan, Dependabot, format notes, registre.
- **CI** : artefact `sbom-cyclonedx` (SBOM + git.properties + build-info, 90 j).
- **`INC-20-021` reporté** `WP-ID-076` (pas d'image Docker).
- **Preuves** : `mvnw verify` BUILD SUCCESS, 356/356 tests, Spotless 375/375, JaCoCo OK.

## 2026-12-16 — `WP-ID-076`/`WP-ID-077` : conteneurisation & déploiement (`INC-20-021/025..036`)

- **`Dockerfile`** multi-stage : `maven:3.9-eclipse-temurin-25@sha256` → `eclipse-temurin:25-jre-noble@sha256`, `USER aspen` (10001), `HEALTHCHECK` bash `/dev/tcp` sur liveness, ENTRYPOINT exec (PID 1 → graceful shutdown).
- **`.dockerignore`**, **`docker-compose.yml`** : service `identity-service` profil `app` (postgres healthy, read_only/tmpfs/no-new-privileges, healthcheck, Keycloak `host.docker.internal`).
- **`scripts/smoke-test.sh`** (5 contrôles, exit code) + **`scripts/deploy.sh`** (garde `DEPLOY_CONFIRM=I_UNDERSTAND` pour prod) + **`docs/DEPLOYMENT.md`** (versioning, migrations EXPAND_CONTRACT, rollback, scan Trivy).
- **CI** : job `image-scan` (build + Trivy v0.68.2, HIGH/CRITICAL fixables, SARIF) ; `.trivyignore` gouverné.
- **`ContainerizationGateTest`** (5 tests).
- **Bugs réels corrigés** : cron placeholders `${VAR:"..."}` guillemets littéraux (crash startup scheduling) ; vars compose vides écrasant défauts yaml.
- **Preuves réelles** : `docker build` OK, image 564 MB, `id -u`=10001, compose up → `healthy`, smoke 5/5, `mvnw verify` 361/361 BUILD SUCCESS.
- **`INC-20` intégralement soldé.**

## 2026-12-16 — `WP-ID-078` : performance, disponibilité & résilience (`INC-20-037..048`)

- **`docs/PERFORMANCE_SLO.md`** : cibles p95/p99 par opération, SLO/budgets erreur, procédures charge/soak, inventaire verrous multi-instance, fail-closed.
- **`scripts/load-test.sh`** : charge curl concurrentielle + percentiles — **baseline réelle** : api-docs p50=68/p95=123/p99=149 ms (376 req, 0 err) ; liveness p50=55/p95=88/p99=123 ms.
- **`V20`** : index purges `audit_entry.created_at`, `account_operation` terminal `updated_at`, `inbox_event` `PROCESSED.processed_at`.
- **`HIKARI_MAX_POOL_SIZE`/`HIKARI_MIN_IDLE`** externalisés.
- **Gap réel comblé (`20-047`)** : advisory lock `700_007` sur runs réconciliation planifiés (double-exécution multi-instance).
- **Preuves** : `mvnw verify` BUILD SUCCESS, 361/361 tests, V20 OK, Spotless 376/376, JaCoCo vert.

## 2026-12-16 — `WP-ID-079`/`WP-ID-080` : sauvegardes, PITR, restauration & exploitation (`INC-20-049..059`)

- **`scripts/backup.sh`** : `pg_dump -Fc` compressé + manifeste SHA-256 + rétention + **chiffrement GPG optionnel** (`BACKUP_GPG_RECIPIENT`) ; **exécuté réellement** sur postgres:16 (dump+manifeste OK).
- **`scripts/restore.sh`** : gardes `--confirm`/`RESTORE_CONFIRM`/`DEPLOY_CONFIRM` prod, déchiffrement `.gpg`, `pg_restore --clean --exit-on-error` ; **drill réel** : DROP TABLE → restauration → données vérifiées.
- **`docs/BACKUP_RESTORE.md`** : RPO/RTO par composant (`20-049`), planification, PITR pgBackRest (`20-051`, non provisionné → `RISK-11`), chiffrement/isolation (`20-052`), procédure drills (`20-053`), anti-résurrection (`20-054`).
- **Anti-résurrection implémentée** : `KeycloakAdminService.countRealmUsers()` (`GET /users/count`) + `detectRemoteOnlyUsers()` run `FULL` → jauge `aspen.reconciliation.remote_only_users` + audit `remoteOnlyUsers` + alerte `AspenRemoteOnlyUsersDetected` + runbook §5bis ; indisponibilité KC non bloquante ; aucune action auto Keycloak.
- **`docs/OPERATIONS.md`** : exploitation (`20-055`), incidents SEV-1/2/3 (`20-056`), dépendances Dependabot/supply-chain (`20-057`), sinistre (`20-058`).
- **`RISK_REGISTER.md`** : `RISK-09/10/11` ajoutés, `RISK-06` MITIGÉ.
- **Bugs réels corrigés** : `trap cleanup` supprimait le dump en succès ; `pipefail`+glob `.dump.gpg` → rétention ; CRLF→LF sur `scripts/*.sh`.
- **`BackupRestoreGateTest`** (5 tests). **Preuves** : `mvnw verify` BUILD SUCCESS, **370/370** tests, Spotless 377/377, JaCoCo vert. `CA-20-049/051/058` `NOT_ASSESSED` (approbation, PITR réel, exercice sinistre).
- **`INC-20` intégralement traité.**

## 2026-12-16 — `WP-ID-068` : intégrité du module Audit (`INC-19-032..042`)

- **V21 `audit_entry_append_only`** : trigger BEFORE UPDATE OR DELETE — UPDATE toujours rejeté ; DELETE uniquement sous `SET LOCAL aspen.audit_purge='on'` (posé par la purge de rétention). Prouvé par IT (UPDATE/DELETE rejetés).
- **Auto-audit des purges** : `AUDIT_RETENTION_PURGE` (deletedCount/cutoff) à chaque purge >0 — `19-040/042`.
- **`docs/contrats/audit/catalogue-actions-audit.md`** : 25+ actions recensées avec sensibilité et données autorisées — `19-032/034/036/037/041`.
- **Sanitizer étendu** : `cookie`, `private_key`, `passphrase`, `otp` ajoutés à la liste noire — `19-038`.
- **`AuditTestCleaner`** (support test) : DELETE sous GUC pour les 13 IT nettoyant `audit_entry`.
- **`AuditIntegrityGateTest`** (6 tests) : trigger, entité immutable, provider, sanitizer, aucun endpoint, catalogue.
- **Preuves** : `mvnw verify` BUILD SUCCESS, **379/379** tests, V21 OK, Spotless 379/379, JaCoCo vert.

## 2026-12-16 — `WP-ID-058` : consolidation des contrats (`INC-18-002..012`)

- **`docs/API_CONTRACTS.md`** : registre consolidé — classification 5 classes, owners/consommateurs par module, nomenclature `identities` (+5 préfixes `users` figés), compat ascendante, politique dépréciation, 3 barrières anti-rupture.
- **`ContractConsolidationGateTest`** (3 tests) : routes `/api/v1`, nomenclature à préfixes autorisés, sections du registre.
- **IT `shouldExposeEveryCataloguedRouteInOpenApi`** : les 90 routes du catalogue présentes dans `/api-docs` — détection de rupture route-level (`18-012`).
- **Réparation connexe** : statuts `INC-20-001..018` + `CA-20-001..017` restaurés (perdus lors d'une réécriture antérieure du registre).
- **Preuves** : `mvnw verify` BUILD SUCCESS, **383/383** tests, Spotless 380/380, JaCoCo vert.

## 2026-12-16 — `WP-ID-059` : conventions DTO/validation/pagination (`INC-18-014..018`)

- **`docs/API_CONVENTIONS.md`** : conventions contraignantes — DTO request/response/entities, `@Valid` systématique, Bean Validation, exemption documentée `UserLanguageUpdateRequest`, formats JSON (ISO-8601/UUID/camelCase), pagination bornée (100) + tri whitelist + `PageResponse`, PATCH=merge / PUT=remplacement, anti mass-assignment.
- **`ApiConventionsGateTest`** (4 tests) : `@Valid` sur 100 % des `@RequestBody`, Bean Validation sur DTO REST, interdiction champs techniques en entrée, sections du doc.
- **Correction registre** : `CA-18-014..018` requalifiés par critère réel — `016` (curseur) et `018` (RFC 9457) restent `NOT_ASSESSED`.
- **Preuves** : `mvnw verify` BUILD SUCCESS, **387/387** tests, Spotless 381/381, JaCoCo vert.

## 2026-12-16 — `WP-ID-060` : erreurs RFC 9457 progressives (`INC-18-019..024`)

- **`ProblemDetails`** : négociation `Accept: application/problem+json` → `ProblemDetail` (type URN, title/status/detail/instance, extensions `code`/`traceId`) ; format `ApiErrorResponse` historique préservé par défaut.
- **`GlobalExceptionHandler`** : retour `ResponseEntity<?>` + bascule problem+json ; **`RestAuthenticationEntryPoint`** : + `WWW-Authenticate: Bearer` et négociation ; **`RestAccessDeniedHandler`** : négociation.
- **`docs/contrats/errors/catalogue-codes-erreur.md`** : 14 codes ↔ statuts/usages ; `API_CONVENTIONS.md` §5 mis à jour.
- **Tests** : `GlobalExceptionHandlerTest` 3→5, `RestSecurityErrorResponsesTest` 4 (challenge 401, problem+json 401/403, legacy), `ErrorContractGateTest` 4 (catalogue bidirectionnel, négociation 3 points d'entrée, pas de fuite 500, dépendances normalisées).
- **Preuves** : `mvnw verify` BUILD SUCCESS, **397/397** tests, Spotless 384/384, JaCoCo vert.

## 2026-12-16 — `WP-ID-061` : interfaces internes (`INC-18-025..036`)

- **`docs/contrats/interfaces-internes.md`** : registre consolidé — classification `INTERNAL_SERVICE`, chaîne JWT (iss/aud/typ/sub), double barrière client+scopes, auth `client_credentials`, preuve utilisateur déléguée, exemptions anti-récursion, contrat décision ALLOW/DENY fail-closed, contextes normalisés, restriction/révocation, challenges, résilience outbound.
- **`InternalInterfacesGateTest`** (6 tests) : garde `requireAllowedServiceClient` sur chaque route interne (routes reconstruites depuis les mappings), validateurs JWT enregistrés, `isAllowed()` fail-closed, zéro appel Security depuis contrôleurs internes, résilience activée par défaut, sections du doc.
- **Aucun code métier modifié** — l'existant (guards, validateurs, contrat décision, résilience) était déjà conforme ; le WP fige et prouve.
- **Preuves** : `mvnw verify` BUILD SUCCESS, **403/403** tests, Spotless 385/385, JaCoCo vert.

## 2026-12-16 — `WP-ID-062` : schémas événementiels versionnés (`INC-18-049/050`)

- **`docs/contrats/evenements/registre-schemas-evenements.md`** : index des 7 contrats événementiels versionnés (doc + source machine + transport), enveloppe harmonisée, règles de versioning, garanties transverses.
- **`contractVersion`** persisté dans `inbox_event.payload` (`payloadMap`) = `KeycloakEventCatalogue.CATALOGUE_VERSION` ; `normalizedFromPayload` rejette un majeur incompatible — détection machine de version (`CA-18-042`).
- **Contrat `inbox-events-v1.4`** : changelog + champ documenté ; entrée `v1.3` manquante comblée.
- **`EventSchemaGateTest`** (4 tests) : version machine↔doc, contractVersion + rejet dans le provider, documents référencés versionnés, sections registre.
- **Preuves** : `mvnw verify` BUILD SUCCESS, **408/408** tests, Spotless, JaCoCo vert.


## WP-ID-064 — Tests contractuels (INC-18-057..060)
- `docs/contrats/TESTS_CONTRACTUELS.md` : registre bidirectionnel contrat→test producteur/consommateur/gate/traçabilité (15 docs `docs/contrats/` + contrats transverses).
- `ContractTestsGateTest` (4 tests) : exhaustivité registre↔docs, tests WireMock consommateurs, test `/api-docs` producteur, lignes `CONTRACT-*` matrice.
- `TRACEABILITY_MATRIX.csv` : +8 lignes `CONTRACT-API-V1/ERRORS/INTERNAL/EVENTS/SECURITY-CLIENT/KEYCLOAK/JWT/AUDIT`.
- **Preuves** : `mvnw verify` BUILD SUCCESS, **412/412** tests, Spotless, JaCoCo vert.

## 2026-12-17 — Correctifs L5 : vivacité de session `sid` & révocations admin Keycloak (`GAP-SESS-01/02`, `DEC-IMPL-41`)

- **`SessionLivenessService`/`SessionLivenessServiceProvider`** (`session/`) : rapproche le claim `sid` du JWT de la projection `user_session` — session connue non `ACTIVE` ⇒ `401 AUTHENTICATION_REQUIRED` ; session absente (propagation polling ~1 min) tolérée pendant `aspen.session.liveness-grace` (`PT90S`, env `SESSION_LIVENESS_GRACE`) à compter de `iat`, puis refus fail-closed. Aucun appel réseau.
- **`SecurityDecisionServiceProvider.hasPermission`** : `assertSessionActive(jwt)` avant l'appel Security — borne la fenêtre JWT résiduelle (~300 s `exp`) sur tous les endpoints `PROTECTED_PERMISSION` ; `isAuthorized` interne (sans JWT) et self-service exemptés non concernés.
- **`GET /api/v1/sessions/me/liveness`** : sonde self-service (`SessionLivenessResponse{active}`) pour les autres services ASPEN ; classée `selfService` dans `EndpointSecurityCatalog`/`EndpointExemptions`/`SelfServiceEndpoints` (91 routes).
- **`GAP-SESS-02`** : `KeycloakAdminService.listAdminEvents` (`/admin-events`) + `KeycloakAdminEventRepresentation` ; `SessionSyncServiceProvider.ingestAdminRevocationEvents` traduit `users/{id}/logout`, `DELETE users/{id}` et `DELETE users/{id}/sessions/{sid}` en `REVOKED` via `SessionServiceProvider.revokeSessionsFromAdminEvent` (transaction courte, `SESSION_REVOKED`/`ADMIN_ACTION`, garde anti-événement périmé).
- **Tests** : `SessionLivenessServiceProviderTest` (8), `SessionSyncServiceProviderTest` 25→29 (admin logout/session-delete/ignore/inconnu), `SecurityDecisionServiceProviderTest` recâblé, `EndpointClassificationGateTest` 90→91 routes ; correction test flaky `shouldPaginateEventWindowAndPersistCompleteCheckpoint` (dates dérivées de `FIXED_NOW`, plus de `LocalDate.now()`).
- **Preuves** : `mvnw verify` BUILD SUCCESS, **424/424** tests, Spotless, JaCoCo vert ; exécution réelle observée (`identity-run*.log` : `401 Session is not active or not yet synchronized`).

## WP-ID-063 — Préserver la compatibilité Frontend (INC-18-051..056)
- **`docs/contrats/frontend-compatibilite.md`** (`frontend-contract-v1.0`) : inventaire figé des **68 routes** consommées par `aspen-frontend/src/services/identity/client.ts` (par producteur), contrat d'erreurs, pointeurs async/versionnement/challenges.
- **`docs/contrats/suivi-operations-async.md`** (`async-ops-v1.0`) : cycle `OperationStatus`, endpoints admin consultation/reprise, champs `AccountOperationResponse`, règles consommateur (pas de retry client).
- **`docs/contrats/openapi-versioning.md`** (`openapi-v1.0`) : double versionnement `/api/v1` + `info.version` semver, compat ascendante, dépréciation RFC 8594/9745, barrières de détection.
- **`docs/contrats/appels-sortants.md`** (`outbound-resilience-v1.0`) : `OutboundCallExecutor` mutualisé, table des intercepteurs par client, exception documentée Keycloak Admin (`DEC-IMPL-42`).
- **Code** : `CorrelationIdPropagationInterceptor` ajouté au `RestClient` Keycloak Admin (propagation `X-Correlation-Id` uniforme) ; commentaire catalogue 90→91.
- **`FrontendCompatibilityGateTest`** (6 tests) : routes consommées ⊆ `EndpointSecurityCatalog`, docs plateforme enregistrées dans `TESTS_CONTRACTUELS.md`, endpoints async catalogués, règles OpenAPI/outbound, intercepteurs sur les 6 clients sortants.
- **Preuves** : `FrontendCompatibilityGateTest` 6/6 ; `vitest run src/services/identity/client.test.ts` **10/10** (frontend) ; `mvnw verify` BUILD SUCCESS.

## WP-ID-034 — Formaliser les opérations sensibles (LOT-ID-13, INC-13-001/002)
- **`SensitiveOperationCriticality`** : `MEDIUM`/`HIGH`/`CRITICAL` portant la fraîcheur max `auth_time` (`PT30M`/`PT5M`/`PT2M`, `RG-ID-INC-13-008..010`).
- **`SensitiveOperationsCatalog`** (`operations-sensibles-v1.0`) : 15 opérations sensibles classifiées — CRITICAL (changement email + confirmation, suppression admin), HIGH (suspend/réactivate/disable, revoke-all sessions, resolve divergence), MEDIUM (create, confirmations activation, retries, run réconciliation, revoke session). Classification proposée `DEC-IMPL-43`, exclusions documentées.
- **`docs/contrats/operations-sensibles-v1.0.md`** : principe `RG-13-001/002/006`, table criticité↔fraîcheur, catalogue, exclusions, règles futures (preuves liées à l'opération, réévaluation, audit sans secrets, anti-contournement WP-ID-047).
- **`SensitiveOperationsGateTest`** (5 tests) : endpoint réel + permission/module alignés, clés uniques, criticité↔fraîcheur, doc complète + enregistrée `TESTS_CONTRACTUELS.md`, **toute écriture `/api/v1/admin/` classée sensible**, ancres CRITICAL.
- **Portée** : formalisation uniquement — émission/consommation des challenges différée à `WP-ID-035..037` (`POC-AD-ADV-01..12` Keycloak réel).
- **Preuves** : `SensitiveOperationsGateTest` 5/5 ; `mvnw verify` BUILD SUCCESS.

## WP-ID-039 — Corriger le changement d'email (LOT-ID-13, INC-13-010..016, DEC-IMPL-44)

- **`INC-13-011` FIX** : `KeycloakAdminServiceProvider.initiateEmailChange` n'envoie plus `username` dans le payload `PUT /admin/realms/{realm}/users/{id}` — email + `emailVerified=false` + `VERIFY_EMAIL` uniquement ; le username de login Keycloak est préservé (`RG-13-015`, `CA-13-014`).
- **`INC-13-014` EXTEND** : migration `V22__add_pending_email_expires_at.sql` (`pending_email_expires_at TIMESTAMPTZ`) + `AspenAccountProperties.emailChangeValidity` (`aspen.account.email-change-validity`, défaut `PT12H`, env `ACCOUNT_EMAIL_CHANGE_VALIDITY`) ; `UserIdentity`/`UserIdentityAccountView`/`UserIdentityServiceProvider.markPendingEmail` posent l'expiration ; `EmailChangeServiceProvider.isPendingEmailExpired` — confirm expiré → `clearPendingEmailChange` + `INVALID_STATE_TRANSITION`, ré-initiation autorisée (annulation par supersession) ; lignes sans expiration (pré-V22) traitées expirées (fail-safe).
- **`INC-13-016` EXTEND** : `revokeSessionsAfterEmailChange` post-commit best-effort (`POST /users/{id}/logout`) après `applyVerifiedEmailChange` — échec loggé + compteur `aspen.identity.email.changes{outcome=revoke_failed}`, jamais bloquant.
- **`INC-13-015`** : notification non implémentable sans contrat d'envoi → `OPEN-DEC-10`, exigence `NOT_IMPLEMENTED`.
- **Tests** : `EmailChangeServiceProviderTest` 7→10 (confirm expiré refusé+purgé, ré-initiation sur pending expiré, confirm OK malgré échec révocation) ; `KeycloakAdminServiceProviderTest` 9→10 (payload sans `username`) ; `ProfileAndEmailChangeIntegrationTest` renforcé (expires_at persisté, zéro `username` observé, logout vérifié).
- **Catalogues** : `UserAttributeCatalogue` → `attributs-utilisateur-v1.3` (+`pendingEmailExpiresAt`, `SYSTEM`/`NONE`) ; `FlywayMigrationTest` 21→22 migrations + colonne V22.
- **Registres** : `INC-13-010..014/016` `IMPLEMENTED`, `015` `NOT_IMPLEMENTED` ; `RG-13-014/015/016` `IMPLEMENTED` ; `CA-13-011..016/018` `VALIDATED` ; `WP-ID-039` `DONE`, `nextRecommendedWorkPackage` → `WP-ID-040`.
- **Preuves** : `mvnw verify` BUILD SUCCESS (cf. VALIDATION_REPORT §58).

## WP-ID-040 — Intégrer la récupération native (LOT-ID-14, INC-14-001..006/016/017/019/020, DEC-IMPL-45)

- **Contrat `docs/contrats/recuperation-native-v1.0.md`** : récupération mot de passe **100 % déléguée au flux natif Keycloak** `reset credentials` — aucun endpoint Identity, aucun credential manipulé (`DEV-AI-12`, `RG-ID-INC-14-015`) ; enregistrée dans `TESTS_CONTRACTUELS.md`.
- **`realm-referentiel.md` → `keycloak-realm-v1.1`** (+ `KeycloakGovernanceReferential.REFERENTIAL_VERSION`) : §6 paramètres realm constatés dans `realm_full.json` — `resetPasswordAllowed=true`, `actionTokenGeneratedByUserLifespan=300s` (**plus strict** que les 15 min exigées, divergence documentée), `bruteForceProtected`/`failureFactor=5`, `smtpServer`, `passwordPolicy`, `otpPolicyType=totp`, `eventsEnabled`/`adminEventsEnabled`.
- **`INC-14-017` IMPLEMENTED** : `UPDATE_PASSWORD`/`UPDATE_CREDENTIAL` ajoutés au catalogue → `SessionEventType.CREDENTIAL_UPDATED` (`evenements-keycloak-v1.2`) ; `SessionSyncServiceProvider.revokeAllActiveSessions` révoque **toutes** les sessions `ACTIVE` de l'utilisateur (`REVOKED`, `ended_at=occurredAt`, `session_event.session_id=NULL`) — y compris la session à l'origine du changement ; watermark `last_event_at` anti-`STALE_EVENT` ; rejeu Inbox couvert par le snapshot `payload` (majeur `v1` compatible).
- **`INC-14-001/016` IMPLEMENTED** (délégation native actée) ; **`INC-14-002..005/019/020` `EXTERNAL_DEPENDENCY`** (comportements realm natifs — anti-énumération, rate-limit, MFA préservé, email SMTP, échéances/reprises — validation live `POC-AD-ADV`) ; **`INC-14-006` `NOT_IMPLEMENTED`** → `OPEN-DEC-11` (moyens alternatifs préenregistrés, à arbitrer avant `WP-ID-041`).
- **Tests** : `KeycloakEventNormalizerTest` 8→9 (`shouldMapCredentialEventsToCredentialUpdated`, catalogue 9 types, doc v1.2) ; `SessionSyncServiceProviderTest` 29→31 (`shouldRevokeAllActiveSessionsOnCredentialUpdate` — 2 ACTIVE révoquées + TERMINATED intacte + `session_id NULL` ; `shouldNotRevokeNewerSessionOnStaleCredentialUpdate` — watermark).
- **Registres** : `ASP-ID-INC-14-001/016/017` `IMPLEMENTED`, `002..005/019/020` `EXTERNAL_DEPENDENCY`, `006` `NOT_IMPLEMENTED` ; `CA-ID-INC-14-018/022` `VALIDATED`, `001..006/021` `PARTIALLY_IMPLEMENTED` ; 10 lignes `TRACEABILITY_MATRIX` ; `WP-ID-040` `DONE`, `nextRecommendedWorkPackage` → `WP-ID-041`.
- **Preuves** : `mvnw verify` BUILD SUCCESS (cf. VALIDATION_REPORT §59).

## ID-S01 — Nom d'affichage local auto-modifiable (items *Should* `PRD_03_IDENTITY_SERVICE.md`, `DEC-IMPL-46`)

- **Migration `V23__add_display_name_to_user_identity.sql`** (`EXPAND_CONTRACT`) : `ALTER TABLE user_identity ADD COLUMN display_name VARCHAR(150)` — colonne **nullable**, **sans backfill** (`NULL` = nom d'affichage non personnalisé, les lignes existantes restent valides). Aucune migration appliquée n'est réécrite (`DEV-AI-05`).
- **`UserIdentity`** : champ `displayName` (`@Column(name = "display_name", length = 150)`).
- **`UserIdentityUpdateRequest`** : `displayName` (`@Size(max=150)` + `@Pattern("^$|.*\\S.*")` rejet du blanc) accepté par `PATCH /api/v1/identities/me` ; **`UserIdentityResponse`** l'expose (`displayName`) ; `UserIdentityMapper.toEntity` l'ignore (absent de la création).
- **`UserIdentityServiceProvider.applyProfileUpdate`** : normalisation via `ContactNormalizer.normalizePersonName` (trim + espaces consolidés), chaîne vide ⇒ `NULL`. **Purement local** : `namesChanged` non déclenché ⇒ **aucun** appel `KeycloakAdminService.updateUserProfile` (`NOT_REPLICATED`, `R05`, `DEV-AI-12`).
- **Annuaire** : `displayName` exposé dans `DirectoryUserSummaryResponse` et `DirectoryUserProfileResponse` (composition `DirectoryServiceProvider`, sans N+1).
- **Catalogue `attributs-utilisateur-v1.4`** (`UserAttributeCatalogue` + `docs/contrats/attributs/catalogue-attributs-utilisateur.md`) : entrée `displayName` (`user_identity`/`display_name`, `IDENTITY_DB`, `NOT_REPLICATED`, `readAccess=SELF_OR_PERMISSION`, `writeAccess=SELF_SERVICE`, `PERSONAL`) ; ajout à `SELF_SERVICE_WRITABLE_ATTRIBUTES`.
- **Tests** : `UserIdentityServiceProviderTest.shouldUpdateDisplayNameLocallyWithoutReplicatingToKeycloak` (normalisation + `never()` sur Keycloak) ; `ProfileAndEmailChangeIntegrationTest` (`PATCH` avec normalisation `"  Alice  the  Brave "` → `"Alice the Brave"`, `verify` WireMock qu'aucun `displayName` n'est envoyé à Keycloak, effacement `{"displayName":""}` → `200` + `doesNotExist()`) ; `UserAttributeCatalogueGateTest` (`displayName` dans `exposedIdentity`) ; `FlywayMigrationTest` (`23` migrations `1..23` + colonne `user_identity.display_name`).
- **Preuves** : `mvnw verify` **BUILD SUCCESS** (`07:35 min`, `2026-12-18`) — `443/443` tests (`0` échec/erreur/skip), JaCoCo seuils verts (instruction `84,34 %` / branche `60,60 %` / ligne `84,48 %`), Spotless `405/405`, `V1..V23` appliquées (`ddl-auto=validate` OK). Gouvernance : `DEC-IMPL-46`, `docs/INDEX.md`, `docs/implementation/{CURRENT_CONTEXT,IMPLEMENTATION_STATUS}`.

## `[2026-12-18]` — Acceptation runtime MVP `ID-T01..ID-T07` (`PRD_03_IDENTITY_SERVICE.md` §6)

- **Pile réelle** : Keycloak `26.8.2` (`8080`, healthy) + Mailpit + PostgreSQL `16` (`5432`, `identity_db`) ; Identity **relancé profil `local` sur `8082` avec le code `ID-S01`** → **`V23` appliquée** (`flyway_schema_history` = `23`, `user_identity.display_name VARCHAR(150) NULL`), corrigeant l'écart d'instance pré-`ID-S01` (base observée à `22` migrations). Security Service `8081` healthy.
- **Jetons de recette** : `owner`/`member`/`external` via `client_id=aspen-frontend` (grant `password`), sous `b3cb0a10…`/`8d033402…`/`a0a33e03…`.
- **Résultats** : `ID-T01` PASS (`health`/`liveness`/`readiness` `200`, `23` migrations, identité conservée après redémarrage) ; `ID-T02` PASS (`200` valide / `401` absent+signature altérée+bidon) ; `ID-T03` PASS partiel (**3** références distinctes `20137488…`/`d1617162…`/`6977256b…`) ; `ID-T05` PASS partiel (`owner`→`member` `403`, sans jeton `401`) ; `ID-T07` PASS (`audit_entry` `19` lignes, `0` occurrence `bearer/password/secret/token/authorization` ; baseline `443/443`).
- **Chemins non exerçables au runtime** : `ID-T04` (conflit `409 EMAIL_ALREADY_EXISTS`) et le **positif** de `ID-T06` (résolution PM `USER_READ`) → aucun compte de recette ne détient `USER_CREATE`/`USER_READ` ; bloquant structurel **`DEC-ALIGN-01`/`C3`** côté Security Service (catalogue seedé en codes pointés `identity.read`/`account.manage` vs `USER_READ`/`USER_CREATE` envoyés par Identity). Couverture assurée par `AccountOnboardingIntegrationTest` et `AdminLifecycleAndQueryIntegrationTest` (`USER_READ` → `200` sans `keycloakUserId` ; `DENY` → `403`).
- **Complément `ID-S01` runtime** : `PATCH /api/v1/identities/me` `displayName` → `200` + persistance `display_name`, `/api-docs` expose `displayName` ; donnée de test restaurée (`NULL`).
- **Preuves** : `docs/implementation/VALIDATION_REPORT.md` §60 ; `IMPLEMENTATION_STATUS.json` (`acceptanceRuntime`). Verdict : `ID-T01/T02/T05/T07` PASS runtime ; `ID-T03` PASS+négatif ; `ID-T04/T06` (positifs) couverts par IT en attente d'arbitrage `DEC-ALIGN-01` + d'un compte à privilèges.

## `[2026-12-18]` — Présentation du contrat Project Management Service (`PROMPT_03_IDENTITY_SERVICE.md` §9)

- **Nouveau livrable `docs/contrats/project-management-service.md`** : présentation au PM Service de (a) la **référence stable** `user_identity.id` (UUID ASPEN résolu via `keycloak_user_id`, jamais le `sub` JWT — `DEC-KCB-02`) ; (b) le **contrat réel** d'appel sortant `POST /api/v1/memberships/verify` (`ContextMembershipVerifyRequest`/`ContextMembershipVerifyResponse`, `ProjectMembershipService`/`ProjectMembershipServiceProvider`, sémantique `subject` vide ⇒ `403`, réponse vide/`member` absent ⇒ `503`, `ensureOrganizationMembership` **inactif** `DEC-OPEN-04`) ; (c) résilience `outbound-resilience-v1.0` (`PROJECT_SERVICE_URL` `8083`, timeouts `3000`/`5000`, fail-closed `503`, métriques `aspen.project.calls`) ; (d) **état des comptes fictifs** `owner`/`member`/`external` (références stables + statut, emails `*.local`, **sans PII réelle ni secret**).
- **Aucun code modifié** — livrable documentaire issu du code/config existants ; aucun autre service modifié.
- **Indexation** : `docs/INDEX.md` §5 (périmètre « contrat documenté »).
- **Preuves** : `docs/contrats/{project-management-service.md,appels-sortants.md,interfaces-internes.md}` ; `docs/DECISIONS.md` (`DEC-OPEN-04`) ; `docs/implementation/VALIDATION_REPORT.md` §60.

## `[2026-12-18]` — Alignement des codes de permission Identity sur le catalogue Security (`DEC-INT-SEC-02`/`OPEN-05`) + endpoint interne statut de compte

- **Arbitrage retenu** (`OPEN-05`) : **Option A — Identity s'aligne** sur le catalogue pointé du Security Service, en **notation pointée fine `identity.*`** (mêmes principes que `V8`/`GAP-CONTRACT-01` côté Security pour le PM). Correction **côté Identity seule** (aucun autre service modifié).
- **Renommage des 12 codes socle** (`integration/security/PermissionCode.java`, valeurs uniquement, noms de constantes conservés) :
  - `USER_CREATE`→`identity.create` ; `USER_READ`→`identity.read` ; `USER_LIST`→`identity.list` ; `USER_SUSPEND`→`identity.suspend` ; `USER_ENABLE`→`identity.enable` ; `USER_DISABLE`→`identity.disable` ; `USER_DELETE`→`identity.delete` ;
  - `ACCOUNT_OPERATION_READ`→`identity.operation.read` ; `ACCOUNT_OPERATION_RETRY`→`identity.operation.retry` ;
  - `RECONCILIATION_READ`→`identity.reconciliation.read` ; `RECONCILIATION_RUN`→`identity.reconciliation.run` ; `RECONCILIATION_RESOLVE`→`identity.reconciliation.resolve`.
  - Propagation : `configs/security/EndpointSecurityCatalog.java` (12 littéraux), `configs/security/SensitiveOperationsCatalog.java` (8 littéraux) ; contrats `docs/contrats/security-service.md` et `docs/contrats/operations-sensibles-v1.0.md` (colonne Permission / exemple JSON `action`).
  - **Hors périmètre assumé** : les occurrences `"RECONCILIATION_RUN"` de `ReconciliationServiceProvider.java` sont des **actions d'audit** (`AuditRecordCommand.action`/`targetType`), pas des codes de permission — inchangées.
- **Endpoint interne service-à-service** `GET /api/v1/internal/subjects/{subject}/status` : lecture du **statut applicatif** d'un sujet, consommée par le Security Service pour les **décisions sensibles** (vérification de compte, fail-closed côté appelant). Le paramètre `{subject}` accepte le `sub` Keycloak **ou** l'identifiant métier `user_identity.id` (UUID), via la nouvelle méthode `UserIdentityService.findAccountViewBySubjectOrId` (résolution `sub` d'abord, puis UUID ; vide ⇒ `Optional.empty`). Double barrière réutilisée `InternalServiceAuthGuard` (allowlist `aspen.security.internal.allowed-client-ids` + `required-scopes`) ; `404 IDENTITY_NOT_FOUND` si le sujet n'a pas d'identité ASPEN. Nouveaux : `account/controllers/api/InternalAccountStatusRestController.java`, `account/dtos/response/InternalAccountStatusResponse.java` (`{subject, status}`) ; méthode `findAccountViewBySubjectOrId` dans `UserIdentityService`/`UserIdentityServiceProvider` ; catalogués `EndpointSecurityCatalog` (`INTERNAL_SERVICE`) + `EndpointExemptions`.
- **Tests** : 10 classes de tests adaptées au renommage (`EndpointClassificationGateTest` — gate désormais comparée par **valeur** de constante via `collectPermissionConstantNamesByValue()`, contrôle du SpEL conservé ; `AdminReconciliationIntegrationTest`, `AdminLifecycleAndQueryIntegrationTest`, `AdminAccountOperationIntegrationTest`, `AccountOnboardingIntegrationTest`, `InternalPermissionsControllerIntegrationTest`, `ObservabilityAndOpenApiIntegrationTest`, `SecurityDecisionServiceProviderTest`, `AuthorizationServiceProviderTest`, `AuthorizationRequestFactoryProviderTest`).
- **Preuve** : `.\mvnw.cmd -DskipITs=false verify` **BUILD SUCCESS** (`2026-12-18`) — **`443/443` tests** (`0` échec/erreur/skip, 89 classes), JaCoCo seuils verts, Spotless OK.
- **Résidu (partie Security, hors périmètre Identity)** : pour qu'un `ALLOW` réel soit possible, le **catalogue du Security Service** doit seeder les nouveaux codes `identity.*` (nouvelle migration `EXPAND_CONTRACT` côté Security, comme `V8`). Tant que ce n'est pas fait, tout `action=identity.*` reçu par Security reste `UNKNOWN_ACTION` ⇒ `DENY` (fail-closed) : les chemins positifs de recette `ID-T03`/`ID-T04`/`ID-T06` restent conditionnés à cette évolution côté Security.
- **Résidu (Identity)** : l'endpoint interne `/api/v1/internal/subjects/{subject}/status` est livré **sans test d'intégration dédié** ni mise à jour de `docs/contrats/interfaces-internes.md` — dette tracée `OPEN-DEC-12`.


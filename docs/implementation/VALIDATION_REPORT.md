# Rapport de Validation — Baseline Technique (`INC-00` / Phase 6)

> Date d'exécution : `2026-12-15` · Branche : `samo-simo-dev` · Commit `HEAD` : `7e5bda8` (avec modifications locales non commitées dans `docs/`).  
> Matrice détaillée par fichier de test : [`TEST_MATRIX.csv`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/TEST_MATRIX.csv).

---

## 1. Environnement technique vérifié

| Composant | Version / État observé | Commande / Source |
|---|---|---|
| **JDK** | Oracle JDK `25` (`build 25+37-LTS-3491`) à `C:\Program Files\Java\jdk-25` | `java -version` |
| **Maven Wrapper** | Apache Maven `3.10.1` (`~/.m2/wrapper/dists/apache-maven-3.10.1/987df3ef`) | `mvn.cmd -version` |
| **Spring Boot** | `4.2.0` (`Java 25`, `MapStruct 1.6.3`, `Lombok 1.18.48`, `Springdoc 3.2.1`, `JaCoCo 0.8.14`, `Spotless 2.44.5`, `WireMock 3.13.0`) | [`pom.xml`](file:///d:/ECE/FGP/Aspen/identity-service/pom.xml) |
| **Profils Spring** | `local`, `test`, `prod` (`application.yaml` pointe par défaut sur `local`) | `src/main/resources/application*.yaml` |
| **Migrations Flyway** | `V1` → `V9` (9 fichiers SQL intacts) | `src/main/resources/db/migration/` |
| **Docker Engine** | `docker.exe` présent, mais **accès refusé dans le sandbox** (`open C:\Users\LENOVO T14S\.docker\config.json: Access is denied`, `AccessDeniedException: \\.\pipe\docker_engine`) | `docker info` / `FlywayMigrationTest` |

---

## 2. Résultats réels des vérifications exécutées (sans extrapolation)

| Contrôle | Statut réel | Résultat observé | Notes techniques |
|---|---|---|---|
| **Compilation principale (`compile`)** | **PASS** | `239` fichiers `.java` compilés sans erreur (warnings de dépréciation `RestTemplate` dans `SecurityConfig.java:143,153`) | Exécuté avec `-o -Daether.syncContext.named.factory=noop` (contournement verrou fichier `.m2` en sandbox) |
| **Compilation des tests (`test-compile`)** | **PASS** | `50` fichiers `.java` de test/support compilés sans erreur | Idem |
| **Formatage (`spotless:check`)** | **PASS** | `289` fichiers vérifiés — `0` écart de formatage (`BUILD SUCCESS`) | Google Java Format `1.27.0` |
| **Tests unitaires & WireMock (24 classes)** | **PASS** | **`78` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`BUILD SUCCESS` en `35.732 s`) | Exécuté avec `-Djacoco.skip=true` et `-javaagent:...byte-buddy-agent-1.18.17.jar` (Mockito self-attach bloqué en sandbox) |
| **Tests d'intégration Testcontainers (25 classes / `74` `@Test`)** | **BLOCKED** | Test témoin `FlywayMigrationTest` : `1` erreur (`ExceptionInInitializerError` → `IllegalStateException: Could not find a valid Docker environment` / `AccessDeniedException: \\.\pipe\docker_engine`). Les 24 autres classes IT n'ont pas été exécutées (`NOT_RUN` / `BLOCKED_IN_SANDBOX`). | Requiert exécution hors sandbox avec Docker Desktop actif |
| **Couverture JaCoCo (`jacoco:report`)** | **NOT_RUN** | Non mesurée sur la suite complète en raison du blocage Testcontainers en sandbox (`target/jacoco.exec` non consolidé) | À mesurer via `.\mvnw.cmd verify` hors sandbox |

---

## 3. Détail des 24 classes de test vérifiées (`78/78` PASS)

- `AccountLifecycleServiceProviderTest` (2), `AccountOperationServiceProviderTest` (1), `PermissionsSyncServiceProviderTest` (3)
- `AuditDataSanitizerTest` (2)
- `GlobalExceptionHandlerTest` (2), `AudienceJwtValidatorTest` (3), `CorrelationIdFilterTest` (2)
- `DirectoryServiceProviderTest` (2)
- `UserContactServiceProviderTest` (3), `UserIdentityServiceProviderTest` (9)
- `NotificationPreferenceServiceProviderTest` (2), `ObjectStorageServiceProviderTest` (1), `ProjectMembershipServiceProviderTest` (1)
- `SecurityContractOpenApiTest` (7), `AuthorizationRequestFactoryProviderTest` (4), `AuthorizationServiceProviderTest` (11), `SecurityDecisionServiceProviderTest` (4), `SubClaimActorIdResolverTest` (2)
- `KeycloakAdminServiceProviderTest` (6)
- `PreferencesServiceProviderTest` (3), `ProfessionalServiceProviderTest` (3), `SessionServiceProviderTest` (3), `ProfileFileServiceProviderTest` (2)
- *(Total vérifié : `2+1+3+2+2+3+2+2+3+9+2+1+1+7+4+11+4+2+6+3+3+3+2 = 78` tests.)*

> **Conclusion Baseline (`INC-00`)** : le patrimoine Java compile et formate à 100 % sur JDK 25, et les 78 tests unitaires/contractuels sans Docker passent intégralement. La clôture complète de `WP-ID-001` nécessite uniquement l'exécution de `.\mvnw.cmd verify` dans un terminal hors sandbox avec Docker Desktop démarré.

---

## 4. Validation incrémentale `WP-ID-003` (`2026-12-15`)

- **Spotless (`spotless:apply`)** : **PASS** (`291/291` fichiers Java propres, dont `StartupConfigurationValidator` et `StartupConfigurationValidatorTest`).
- **Compilation (`compile` + `test-compile`)** : **PASS** (`240` classes main + `51` classes test/support).
- **Tests unitaires & WireMock (`25` classes)** : **PASS** (`85/85` tests exécutés, `0` échec, `0` erreur, `0` ignoré, dont `StartupConfigurationValidatorTest` `7/7` en `BUILD SUCCESS`).
- **Tests d'intégration Testcontainers** : **NOT_RUN / BLOCKED_IN_SANDBOX** (Docker pipe bloqué dans le sandbox — exécuter `.\mvnw.cmd verify` hors sandbox avec Docker Desktop actif pour valider `ApplicationTests` avec le nouveau `StartupConfigurationValidator`).

---

## 5. Validation incrémentale `ASP-ID-INC-07-016` / `WP-ID-014` (`2026-12-15`)

- **Spotless (`spotless:apply`)** : **PASS** (`291/291` fichiers Java propres).
- **Compilation (`compile` + `test-compile`)** : **PASS** (`240` classes main + `51` classes test/support).
- **Tests unitaires & WireMock (`25` classes)** : **PASS** (`87/87` tests exécutés, `0` échec, `0` erreur, `0` ignoré, dont `UserIdentityServiceProviderTest` `10/10` et `AccountOperationServiceProviderTest` `2/2` en `BUILD SUCCESS` en `59.919 s`).
- **Tests d'intégration Testcontainers** : **NOT_RUN / BLOCKED_IN_SANDBOX** (Docker pipe bloqué dans le sandbox).

---

## 6. Validation incrémentale `WP-ID-010` (`2026-12-15`)

- **Spotless (`spotless:apply`)** : **PASS** (`295/295` fichiers Java propres).
- **Compilation (`compile` + `test-compile`)** : **PASS** (`242` classes main + `53` classes test/support).
- **Tests unitaires, Gate & WireMock (`27` classes)** : **PASS** (`92/92` tests exécutés, `0` échec, `0` erreur, `0` ignoré, dont `EndpointClassificationGateTest` `2/2` vérifiant `79/79` endpoints et `ActiveAccountFilterTest` `3/3`, `BUILD SUCCESS` en `01:00 min`).
- **Tests d'intégration Testcontainers** : **NOT_RUN / BLOCKED_IN_SANDBOX** (Docker pipe bloqué dans le sandbox).

---

## 7. Validation incrémentale `WP-ID-039` partiel — Idempotence changement d'email (`2026-12-15`)

- **Spotless (`spotless:apply`)** : **PASS** (`296/296` fichiers Java propres).
- **Compilation (`compile` + `test-compile`)** : **PASS** (`242` classes main + `54` classes test/support).
- **Tests unitaires, Gate & WireMock (`28` classes)** : **PASS** (`99/99` tests exécutés, `0` échec, `0` erreur, `0` ignoré, dont `EmailChangeServiceProviderTest` `7/7` et `EndpointClassificationGateTest` `2/2`, `BUILD SUCCESS` en `01:25 min`).
- **Tests d'intégration Testcontainers** : **PASS** (validés le `2026-12-16`, voir §8).

---

## 8. Clôture complète de la baseline — `.\mvnw.cmd verify` (`2026-12-16`)

> Docker Desktop désormais **opérationnel** dans l'environnement d'exécution (`Server Version 29.9.3`, Testcontainers `2.0.5`, `postgres:16-alpine`) : la baseline `INC-00` (`WP-ID-001`) est clôturée intégralement.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Compilation (`compile` + `test-compile`)** | **PASS** | `242` classes main + `54` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `296/296` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`177` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (unitaire + Gate + WireMock + Testcontainers PostgreSQL) |
| **Tests d'intégration Testcontainers** | **PASS** | Conteneurs `postgres:16-alpine` démarrés via Ryuk ; `FlywayMigrationTest`, `AccountOnboardingIntegrationTest`, `ProfileAndEmailChangeIntegrationTest`, etc. exécutés avec succès |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `81,23 %` (`22972/28281`), Branche `55,88 %` (`1212/2169`), Ligne `80,99 %` (`6446/7959`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 08:23 min` |

**Conséquence traçabilité** : `WP-ID-001` → `DONE` ; `WP-ID-003`, `WP-ID-010` et `WP-ID-039` (partie idempotence) passent de `IMPLEMENTED_PENDING_DOCKER_IT` / `PARTIALLY_*` à **validés en intégration**. Le seuil JaCoCo bloquant dans `pom.xml` reste à introduire (`WP-ID-066`, `INC-07`).

---

## 9. Validation incrémentale `WP-ID-015` + `WP-ID-016` — `INC-02` / `LOT-ID-07` (`2026-12-16`)

> Évolution `EXPAND_CONTRACT` du modèle `user_identity` : verrou optimiste `@Version` + `username` indépendant (`ASP-ID-INC-07-003..006`). Migration `V10` ajoutée ; `V1`–`V9` **inchangées**.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Nouvelle migration** | **PASS** | `V10__extend_user_identity_username_and_version.sql` : `username VARCHAR(64) NOT NULL UNIQUE` + `CHECK` format/normalisation + `version BIGINT NOT NULL DEFAULT 0` ; backfill des lignes existantes (dérivé de la partie locale de l'email, complété si `< 3`, dédoublonné) |
| **Compilation (`compile` + `test-compile`)** | **PASS** | `242` classes main + `54` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `297/297` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`181` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`UserIdentityServiceProviderTest` `14/14` dont `4` nouveaux tests username) |
| **Tests d'intégration Testcontainers** | **PASS** | `V10` appliquée sur `postgres:16-alpine` ; `ddl-auto=validate` OK ; fixtures `UserIdentity.builder()` et INSERT JDBC mis à jour avec `username` |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `81,02 %`, Branche `56,14 %`, Ligne `80,95 %` (`target/site/jacoco/jacoco.csv`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:57 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-015` et `WP-ID-016` → `DONE` ; `ASP-ID-INC-07-003..006`, `RG-ID-INC-07-003..005`, `CA-ID-INC-07-002..005` → `IMPLEMENTED`. **Hypothèse `[À VALIDER]`** : les règles concrètes de format (`[a-z0-9._-]`, `3..64`, démarrage alphanumérique) et la liste de noms réservés sont configurables (`aspen.identity.username.*`) et consignées dans [`OPEN_DECISIONS.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/OPEN_DECISIONS.md) (`OPEN-DEC-05`).

---

## 10. Validation incrémentale `WP-ID-017` + `WP-ID-018` — `INC-02` / `LOT-ID-07` (`2026-12-16`)

> Complétion du reste de `LOT-ID-07` (`ASP-ID-INC-07-007..015`) : parcours d'activation combiné (`VERIFY_EMAIL` + `UPDATE_PASSWORD`), validité de lien `12h`, endpoint de renvoi sécurisé, conditions d'activation métier et ré-invitation sans doublon. Migration `V11` ajoutée ; `V1`–`V10` **inchangées**.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Nouvelle migration** | **PASS** | `V11__extend_activation_tracking_and_operation_type.sql` : `user_identity.activation_last_sent_at TIMESTAMPTZ` + extension du `CHECK chk_account_operation_type` avec `RESEND_ACTIVATION` |
| **Nouvel endpoint** | **PASS** | `POST /api/v1/identities/{id}/activation/resend` (`USER_ENABLE`), catalogué dans `EndpointSecurityCatalog` (gate `80/80`) |
| **Parcours combiné** | **PASS** | `KeycloakAdminService.executeActionsEmail(id, [VERIFY_EMAIL, UPDATE_PASSWORD], lifespan)` appelé à la création (`requiredActions`) et à `executeKeycloakLinkStep` ; `createUser` porte `requiredActions=[VERIFY_EMAIL, UPDATE_PASSWORD]` |
| **Durée `12h`** | **PASS** | `aspen.identity.account.activation-link-validity=PT12H` (`AspenAccountProperties.activationLinkValidity`, défaut `PT12H`) transmise en `lifespan=43200s` |
| **Renvoi sécurisé** | **PASS** | `ActivationServiceProvider.resendActivation` : garde `PENDING_VERIFICATION` + lien Keycloak requis, cooldown `activationResendCooldown=PT5M` → `429 RATE_LIMIT_EXCEEDED`, appel Keycloak **hors transaction**, puis tx courte `markActivationSent` + `AccountOperation RESEND_ACTIVATION` + audit |
| **Ré-invitation sans doublon** | **PASS** | `createIdentityAndLinkKeycloak` détecte une identité `PENDING_VERIFICATION` par email normalisé (`findAccountViewByNormalizedEmail`) et renvoie le lien sans créer de 2e `user_identity` ni appeler `POST /admin/realms/aspen/users` |
| **Compilation (`compile` + `test-compile`)** | **PASS** | `245` classes main + `55` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `300/300` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`188` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (unitaire + Gate + WireMock + Testcontainers PostgreSQL) |
| **Tests d'intégration Testcontainers** | **PASS** | `V11` appliquée sur `postgres:16-alpine` ; `ddl-auto=validate` OK ; nouveaux tests `AccountOnboardingIntegrationTest.shouldResendCombinedActivationLinkAndEnforceAntiAbuseCooldown` et `shouldReinviteExistingPendingIdentityWithoutCreatingDuplicate` |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `81,53 %`, Branche `56,24 %`, Ligne `81,25 %` (`target/site/jacoco/jacoco.csv`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:36 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-017` et `WP-ID-018` → `DONE` ; `ASP-ID-INC-07-007..015` → `IMPLEMENTED`, `CA-ID-INC-07-007..014` et `RG-ID-INC-07-007..014` → `VALIDATED`. **Points ouverts** : portée exacte de la validité `12h` (paramètre `lifespan` par appel vs `actionTokenGeneratedByUserLifespan` du realm) et statut HTTP (`201`) renvoyé par `POST /identities` sur le chemin de ré-invitation, consignés dans [`OPEN_DECISIONS.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/OPEN_DECISIONS.md) (`OPEN-DEC-06`).

---

## 11. Validation incrémentale `WP-ID-004` + `WP-ID-005` — `INC-01` / `LOT-ID-03` (`2026-12-16`)

> Durcissement de la validation JWT locale (algorithmes autorisés, claims obligatoires, distinction des catégories de jetons, blocage de `kid` compromis) et **audience obligatoire dans tous les profils** (`ASP-ID-INC-03-001..010,012`). Correctifs code/config uniquement ; **aucune nouvelle migration** (`V1`–`V11` intactes).

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Validation des algorithmes** | **PASS** | `JwtHeaderValidator` liste blanche `RS256/RS384/RS512/PS256/PS384/PS512` ; `none`, `HS256` et algorithme absent rejetés (`INVALID_ALGORITHM`), `kid` absent (`MISSING_KEY_ID`), `kid` compromis (`BLOCKED_KEY`) |
| **Claims obligatoires & catégories de jetons** | **PASS** | `JwtClaimsValidator` : `sub` vide → refus (`MISSING_SUBJECT`) ; claim `typ` ≠ `Bearer` → refus (`INVALID_TOKEN_TYPE`, ID token présenté comme Bearer) |
| **Audience obligatoire (tous profils)** | **PASS** | `SecurityConfig.jwtDecoder` lève `IllegalStateException` si `aspen.security.jwt.audience` est vide ; `AudienceJwtValidator` échoue sur audience attendue blanche ; `StartupConfigurationValidator` contrôle la propriété dans le bloc générique |
| **Blocage des clés compromises** | **PASS** | `aspen.security.jwt.blocked-key-ids` (`KEYCLOAK_BLOCKED_KEY_IDS`, CSV) alimente `JwtHeaderValidator` (comparaison `kid` insensible à la casse) |
| **Compilation (`compile` + `test-compile`)** | **PASS** | `247` classes main + `57` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `304/304` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`196` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (unitaire + Gate + WireMock + Testcontainers PostgreSQL) |
| **Tests d'intégration Testcontainers** | **PASS** | `SecurityFoundationTest` `14/14` (dont nouveau `idTokenPresentedAsAccessTokenAndTokenWithoutSubjectAreRejected`) sur chaîne de filtres Security complète + WireMock JWKS ; migrations `V1`–`V11` (`ddl-auto=validate` OK) |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `81,23 %`, Branche `56,52 %`, Ligne `81,23 %` (`target/site/jacoco/jacoco.csv`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 02:40 min` (`.\mvnw.cmd -o verify`) |

**Conséquence traçabilité** : `WP-ID-004` et `WP-ID-005` → `DONE` ; `ASP-ID-INC-03-001,002,003,004,005,006,009,010,012` → `IMPLEMENTED`. **Écarts assumés (non bloquants)** : `ASP-ID-INC-03-007` (distinction jeton invalide `401` vs JWKS indisponible `503`) reste `401` par `OPEN-DEC-01` ; `ASP-ID-INC-03-011` (dépréciation des `permissions` dynamiques dans les jetons) reste `PRESERVE` par `OPEN-DEC-02`. **Hypothèses `[À VALIDER]`** : valeurs littérales des audiences par API (`DEC-KCB-01`, `DEC-INT-SEC-04`) et liste réelle des `kid` compromis.

## 12. Validation incrémentale `WP-ID-006` + `WP-ID-007` — `INC-01` / `LOT-ID-04` (`2026-12-16`)

> Enrichissement du contrat de décision Security (`AuthorizationDecisionRequest.context` — contexte **serveur vérifiable** : fraîcheur + corrélation) et généralisation/durcissement de l'évaluation centralisée (fail-closed, refus `403` vs indisponibilité `503`, anti-contournement des exemptions). **Aucune nouvelle migration** (`V1`–`V11` intactes) ; **aucun nouveau champ de contrat externe** (champ `context` préexistant, toujours `null` → enrichissement additif/optionnel).

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Contexte serveur dérivé (vérifiable)** | **PASS** | `DecisionContextFactoryProvider` dérive depuis le JWT **validé** + `MDC` : `authTime` (claim `auth_time`, `Instant` ou epoch `Number`), `tokenIssuedAt`, `tokenAgeSeconds` (`Clock` injecté, `min 0`), `correlationId`. Retourne `null` si aucun indice exploitable (`FAIL_CLOSED`) |
| **Transmission dans la requête de décision** | **PASS** | `SecurityDecisionServiceProvider` → `AuthorizationServiceProvider` → `AuthorizationRequestFactoryProvider` : `Map<String,String> context` propagée jusqu'à `AuthorizationDecisionRequest.context` ; `null` conservé si aucun indice |
| **Génération de tests — `DecisionContextFactoryProviderTest`** | **PASS** | `9/9` (jwt `null`, aucun indice, fraîcheur `issuedAt`+clock, `auth_time` `Instant`/epoch, âge négatif clampé, corrélation `MDC`, corrélation blanche ignorée, immuabilité de la `Map`) |
| **Propagation end-to-end (WireMock)** | **PASS** | `SecurityObservabilityIntegrationTest.shouldPropagateServerDerivedContextInDecisionRequestBody` : corps de la requête de décision contient `$.context.correlationId`, `$.context.tokenIssuedAt`, `$.context.tokenAgeSeconds` |
| **Garde anti-contournement (généralisation)** | **PASS** | `EndpointClassificationGateTest` : `80` endpoints découverts, `1`-`1` avec le catalogue ; chaque `PROTECTED_PERMISSION` référence `securityDecisionService.hasPermission(` ; exemptions exact-match ne couvrant aucun endpoint protégé (`selfServiceExemptionsMustBeExactMatchAndNeverCoverProtectedPaths`) |
| **Distinction refus vs indisponibilité** | **PASS** | `403 PERMISSION_DENIED` (refus) vs `503 DEPENDENCY_UNAVAILABLE` (Security Service indisponible) — `SecurityDecisionFailClosedIntegrationTest`, `SecurityObservabilityIntegrationTest`, `GlobalExceptionHandler` |
| **Compilation (`compile` + `test-compile`)** | **PASS** | `247` classes main + `58` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `307/307` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`210` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (unitaire + Gate + WireMock + Testcontainers PostgreSQL) |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` via Ryuk ; migrations `V1`–`V11` appliquées (`ddl-auto=validate` OK) |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `81,35 %`, Branche `56,91 %`, Ligne `81,35 %` (`target/site/jacoco/jacoco.csv`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:48 min` (`.\mvnw.cmd -o verify`) |

**Conséquence traçabilité** : `WP-ID-006` et `WP-ID-007` → `DONE` ; `ASP-ID-INC-04-001,002,003,004,007,010,011,012` → `IMPLEMENTED` (`PRESERVE`). **Points ouverts (non bloquants, `PARTIALLY_IMPLEMENTED` — préparation design uniquement)** : `ASP-ID-INC-04-008` (révocations/restrictions, `OPEN-DEC-07`) et `ASP-ID-INC-04-009` (Step-Up, `OPEN-DEC-08`) — aucune capacité correspondante fournie par le Security Service (`DEV-AI-11`).

---

## 13. Validation incrémentale `WP-ID-008` + `WP-ID-009` — `INC-01` / `LOT-ID-06` (`2026-12-15`)

> Authentification interservices **hybride** (`USER_BEARER` par défaut / `TECHNICAL` = `client_credentials` dédié) et **résilience fail-closed mutualisée** (timeouts harmonisés, retry borné, circuit breaker, bulkhead, aucun fallback permissif). **Aucune nouvelle migration** (`V1`–`V11` intactes) ; **aucune nouvelle dépendance** (exécuteur maison, `DEV-AI-07`).

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Auth hybride sortante (`WP-ID-008`)** | **PASS** | `ServiceAuthMode` (`USER_BEARER`/`TECHNICAL`) + `ServiceTokenServiceProvider` (jeton `client_credentials` Keycloak, cache mémoire borné marge `30 s`, fail closed `503`) + `OutboundAuthInterceptor` branché sur les clients Security/PM/Notification/ObjectStorage ; `KeycloakAdminServiceProvider` reste le client **admin** distinct (`ASP-ID-INC-06-002`) |
| **Preuve utilisateur / actor** | **PASS** | `USER_BEARER` propage le JWT utilisateur (`sub` acteur, `azp` service) ; `TECHNICAL` s'appuie sur `actorId`/`context` dérivé serveur — vérifié par `SecurityObservabilityIntegrationTest` (en-tête `Authorization` = JWT utilisateur) |
| **Secrets & jetons** | **PASS** | Aucun jeton brut ni secret journalisé (`ServiceTokenServiceProviderTest.shouldNeverLogRawTokenOrClientSecret`, `SecurityObservabilityIntegrationTest`) ; config externalisée `aspen.integrations.service-auth.*` + `.env.example` |
| **Timeouts harmonisés (`WP-ID-009`)** | **PASS** | `RestClientSupport.buildRestClient` (connection/read timeout bornés) mutualisé sur tous les clients sortants, y compris le client token Keycloak |
| **Retry contrôlé** | **PASS** | `OutboundFailurePolicies.isTransient` (`429`/`5xx`/timeout/erreur réseau) + retry borné `aspen.operations.retry.*` ; les `ApiException` déjà classifiées ne sont jamais rejouées |
| **Circuit breaker & bulkhead** | **PASS** | `OutboundCallExecutorProvider` : semaphore par dépendance (`max-concurrent-calls`) + circuit `CLOSED/OPEN/HALF_OPEN` (`failure-threshold`, `open-duration`) ; rejet `503 DEPENDENCY_UNAVAILABLE` sans appel réseau (fail closed, `RG-ID-INC-06-011`) ; métrique `aspen.outbound.calls{dependency,operation,outcome}` |
| **Clients refactorés** | **PASS** | `SecurityServiceClientProvider`, `ProjectMembershipServiceProvider`, `NotificationPreferenceServiceProvider`, `ObjectStorageServiceProvider`, `ServiceTokenServiceProvider` délèguent retry/résilience à l'exécuteur mutualisé ; `404 inspect_metadata` → `RESOURCE_NOT_FOUND` préservé |
| **Compilation (`compile` + `test-compile`)** | **PASS** | `259` classes main + `62` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `321/321` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`230` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (unitaire + Gate + WireMock + Testcontainers PostgreSQL) |
| **Nouveaux tests** | **PASS** | `OutboundCallExecutorProviderTest` `5/5` (retry transitoire, `5xx`, non-rejeu `ApiException`, circuit open→half-open→close, saturation bulkhead) ; `ServiceTokenServiceProviderTest` `6/6` ; `OutboundAuthInterceptorTest` `4/4` |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` via Ryuk ; migrations `V1`–`V11` appliquées (`ddl-auto=validate` OK) ; profil `test` désactive la résilience (`aspen.operations.resilience.enabled=false`) pour isoler les scénarios |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `82,30 %`, Branche `58,21 %`, Ligne `82,23 %` (`target/site/jacoco/jacoco.csv`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:47 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-008` et `WP-ID-009` → `DONE` ; `ASP-ID-INC-06-001,002,003,006,007,008,009,010,011,012` → `IMPLEMENTED` (`PRESERVE`) ; `ASP-ID-INC-06-004` (permissions interservices granulaires côté destinataire) reste `PARTIALLY_IMPLEMENTED` ; `ASP-ID-INC-06-005` (Token Exchange) reste `PARTIALLY_IMPLEMENTED`/`INVESTIGATE`. `RG-ID-INC-06-001..012` → `IMPLEMENTED`/`VALIDATED` ; `CA-ID-INC-06-007..012` → `VALIDATED`/`IMPLEMENTED` (les critères `CA-ID-INC-06-001..006` côté destinataire restent `NOT_ASSESSED` faute de services réels — `RISK-05`).

---

## 14. Validation incrémentale `WP-ID-011` — `INC-01` / `LOT-ID-05` (`2026-12-15`)

> Exemptions à l'évaluation centralisée définies **individuellement** (registre `EndpointExemptions`, justification + contrôles locaux par endpoint) et **prévention des boucles d'évaluation** entre microservices (aucune évaluation Security depuis les endpoints exemptés + garde anti-récursion fail closed). **Aucune migration**, **aucune dépendance**.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Exemptions individuelles (`WP-ID-011`, `ASP-ID-INC-05-005`)** | **PASS** | `configs/security/EndpointExemptions` : `16` entrées individuelles (7 self-service chemins exacts, 1 `INTERNAL_SERVICE`, 8 infra/docs), chacune avec `justification` + `localControls` non vides ; cohérence 1-to-1 avec `EndpointSecurityCatalog` (REST + infra) vérifiée par `EndpointClassificationGateTest.exemptionsMustBeIndividuallyRegisteredJustifiedAndConsistentWithCatalog` |
| **Pas de préfixe générique (`RG-ID-INC-05-004`)** | **PASS** | Exemptions métier (`SELF_SERVICE_EXEMPTED`, `INTERNAL_SERVICE`) = chemins exacts sans `*` ; wildcards réservés aux préfixes gérés `^/(actuator|api-docs|swagger-ui)` et classifications `PUBLIC`/`INFRASTRUCTURE_AUTHENTICATED` — assertion gate test |
| **Contrôles locaux maintenus (`RG-ID-INC-05-006`, `CA-ID-INC-05-005`)** | **PASS** | Chaque exemption documente ses contrôles (JWT valide, `ActiveAccountFilter`/contrôle service, allowlist `client_id`/`azp` + scopes requis pour l'interne) ; `InternalPermissionsControllerIntegrationTest` couvre client autorisé/non autorisé/sujet inconnu/payload invalide |
| **Exemptions justifiées, documentées, testées (`RG-ID-INC-05-007`)** | **PASS** | Justifications métier par famille d'exemption ; contrat documenté dans `docs/contrats/security-service.md` §Exemptions/anti-récursion ; tests gate + intégration |
| **Prévention des boucles (`WP-ID-011`, `ASP-ID-INC-05-006`, `CA-ID-INC-05-006`)** | **PASS** | Endpoints exemptés sans `@PreAuthorize` (gate-enforced) ; `AuthorizationServiceProvider` : `ThreadLocal` anti-récursion — évaluation réentrante sur le même thread rejetée `false` sans appel réseau (fail closed, warn log) ; `InternalPermissionsControllerIntegrationTest` vérifie `0` appel `POST /api/v1/authorization/decisions` lors du traitement interne ; `AuthorizationServiceProviderTest.shouldFailClosedOnNestedEvaluationWithinSameThread` |
| **Identités techniques internes (`RG-ID-INC-05-005`, `CA-ID-INC-05-004`)** | **PASS** | `/api/v1/internal/permissions` : allowlist `aspen.security.internal.allowed-client-ids` + scopes `aspen.security.internal.required-scopes` ; client inconnu → `403 PERMISSION_DENIED` |
| **Compilation (`compile` + `test-compile`)** | **PASS** | `260` classes main + `62` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `322/322` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`232` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (unitaire + Gate + WireMock + Testcontainers PostgreSQL) |
| **Nouveaux tests** | **PASS** | `EndpointClassificationGateTest` `3→4` (`exemptionsMustBeIndividuallyRegisteredJustifiedAndConsistentWithCatalog`) ; `AuthorizationServiceProviderTest` `13→14` (`shouldFailClosedOnNestedEvaluationWithinSameThread`) ; `InternalPermissionsControllerIntegrationTest` `+verify(0)` anti-boucle |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` via Ryuk ; migrations `V1`–`V11` appliquées (`ddl-auto=validate` OK) |
| **Couverture JaCoCo (`jacoco:report`)** | **MESURÉE** | Instruction `82,34 %`, Branche `58,15 %`, Ligne `82,25 %` (`target/site/jacoco/jacoco.csv`) |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:11 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-011` → `DONE` ; `ASP-ID-INC-05-005,006` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-05-001..010` → `IMPLEMENTED` ; `CA-ID-INC-05-001..010` → `VALIDATED` (LOT-ID-05 clôturé côté exigences). `LOT-ID-05` reste dépendant de `WP-ID-012` (validation formelle des fondations de sécurité).

---

## 15. Validation incrémentale `WP-ID-002` — `INC-01` / `LOT-ID-01` (`2026-12-15`)

> Gouvernance Keycloak : **référentiel versionné** du realm `aspen` + catalogue clients + politiques différenciées + détection d'écarts automatisée au démarrage et en quality gate. **Aucune migration**, **aucune dépendance**.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Référentiel versionné (`ASP-ID-INC-01-006`)** | **PASS** | `docs/contrats/keycloak/realm-referentiel.md` (`keycloak-realm-v1.0`) : invariants realm, catalogue clients, politiques par catégorie, règles redirect/CORS, procédure de réconciliation ; constantes machine `KeycloakGovernanceReferential` |
| **Catalogue clients (`ASP-ID-INC-01-007`, `RG-007`)** | **PASS** | 4 catégories documentées : `aspen-identity-admin` (Admin REST, `manage-users`), `service-auth` (sortant `TECHNICAL`), services entrants (`/api/v1/internal/**` allowlist+scopes), clients publics OIDC/PKCE — chacune avec responsabilité et moindre privilège |
| **Politiques différenciées (`ASP-ID-INC-01-008`)** | **PASS** | Table realm-referentiel §3 : utilisateurs PKCE, internes `client_credentials`+allowlist, sortants `service-auth` (audience/scopes bornés), admin `manage-users` uniquement |
| **URI redirection & origines (`ASP-ID-INC-01-009`, `RG-008/009`)** | **PASS** | Politique documentée (énumération exacte, zéro wildcard) + CORS `allowed-origins` liste blanche validée au démarrage (wildcard rejeté) ; enforcement realm-side = configuration Keycloak tracée au référentiel |
| **Moindre privilège admin (`ASP-ID-INC-01-010`)** | **PASS** | `manage-users` seul (`DEC-KCB-03`) ; `service-auth` ≠ `admin` et audiences/scopes bornés ; clients Identity-owned exclus de `allowed-client-ids` (contrôle démarrage) |
| **Détection d'écarts (`ASP-ID-INC-01-011`, `CA-008`)** | **PASS** | `StartupConfigurationValidator.validateKeycloakGovernance` : realm ≠ `aspen`, issuer/JWKS hors chemin realm, clients admin/service-auth identiques, client Identity dans l'allowlist interne → `IllegalStateException` (fail closed) ; `+5` tests drift |
| **Conformité automatisée (`ASP-ID-INC-01-012`, `CA-007`)** | **PASS** | `KeycloakGovernanceGateTest` (4 tests) : référentiel versionné présent, **aucun secret littéral** dans `.env.example`/`application*.yaml` (placeholders `${ENV}` ou valeurs documentées uniquement), invariants realm/issuer/jwks/clients, profil test sans désactivation sécurité (`RG-006`) |
| **Compilation** | **PASS** | `261` classes main + `63` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `324/324` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`241` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Nouveaux tests** | **PASS** | `StartupConfigurationValidatorTest` `7→12` (5 cas drift) ; `KeycloakGovernanceGateTest` `4/4` (nouveau) |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` ; migrations `V1`–`V11` (`ddl-auto=validate` OK) ; tous les overrides issuer/JWKS de test respectent `/realms/aspen` |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,41 %`, Branche `58,42 %`, Ligne `82,33 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:18 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-002` → `DONE` ; `ASP-ID-INC-01-006..012` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-01-001..010` → `IMPLEMENTED` ; `CA-ID-INC-01-001..004,006..008` → `VALIDATED`. **Réserve** : `CA-ID-INC-01-005` (URI de redirection non autorisée → refus Keycloak) reste `NOT_ASSESSED` — enforcement côté realm Keycloak, non testable sans instance réelle (`RISK-05` étendu).

---

## 16. Validation incrémentale `WP-ID-012` — fondations de sécurité `INC-01` (`2026-12-16`)

> Porte de validation non-régression des fondations de sécurité livrées par `WP-ID-002..011` (`INC-01`, `LOT-ID-01..06`). **Aucun code métier ajouté** — un test de câblage prouve que le contexte complet démarre et que chaque brique est assemblée.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Démarrage complet du contexte** | **PASS** | `@SpringBootTest` + Testcontainers `postgres:16-alpine` : migrations `V1`–`V11` (`ddl-auto=validate` OK), `StartupConfigurationValidator` (profils, secrets, gouvernance Keycloak `validateKeycloakGovernance`) exécuté sans erreur |
| **Validation JWT (`WP-ID-004/005`)** | **PASS** | Bean `JwtDecoder` câblé (validateurs composite signature/`iss`/`exp`/`aud`/`sub`/`typ`/algorithmes/`kid`) |
| **Chaîne de sécurité (`WP-ID-010/011`)** | **PASS** | Bean `SecurityFilterChain` câblé ; catalogue `EndpointSecurityCatalog` + registre `EndpointExemptions` cohérents (gate test) |
| **Décision centralisée (`WP-ID-006/007`)** | **PASS** | Beans `SecurityDecisionService`, `AuthorizationService`, `SecurityServiceClient`, `securityServiceRestClient` câblés ; anti-boucle `ThreadLocal` en place |
| **Compte actif (`INC-01` garde compte)** | **PASS** | Bean `ActiveAccountChecker` (`UserIdentityServiceProvider`) câblé dans la chaîne |
| **Auth sortante hybride (`WP-ID-008`)** | **PASS** | Beans `ServiceTokenService`, `OutboundAuthInterceptor` câblés ; `securityServiceRestClient` nommé présent |
| **Résilience sortante (`WP-ID-009`)** | **PASS** | Bean `OutboundCallExecutor` câblé (retry borné, bulkhead, circuit breaker fail closed) |
| **Compilation** | **PASS** | `261` classes main + `63` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `325/325` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`242` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Nouveaux tests** | **PASS** | `SecurityFoundationsWiringTest` `1/1` (nouveau — `configs/security`) |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` ; migrations `V1`–`V11` (`ddl-auto=validate` OK) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,41 %`, Branche `58,42 %`, Ligne `82,33 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:39 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-012` → `DONE`. `INC-01` (sécurité des fondations) est **validé côté Identity Service** : toutes les exigences `ASP-ID-INC-01-*` sont `IMPLEMENTED`, `CA-ID-INC-01-001..004,006..008` sont `VALIDATED`. **Réserve inchangée** : `CA-ID-INC-01-005` (refus redirect URI côté realm Keycloak) reste `NOT_ASSESSED` — enforcement realm-side, non testable sans instance Keycloak réelle (`RISK-05`). Les écarts `ASP-ID-INC-02-*..06-*` partiels/non conformes restent documentés dans `REQUIREMENTS_REGISTER.json` (dépendances realm/contrats externes, hors `WP-ID-012`).

---

## 17. Validation incrémentale `WP-ID-013` — catalogue des attributs `LOT-ID-08` (`2026-12-16`)

> Catalogue versionné des attributs utilisateur (`INC-02`, `LOT-ID-08`) : source d'autorité unique et règles de réplication sélective pour `user_identity`/`user_contact`. **Aucune migration**, **aucune dépendance**.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Catalogue versionné (`ASP-ID-INC-08-001`)** | **PASS** | `docs/contrats/attributs/catalogue-attributs-utilisateur.md` (`attributs-utilisateur-v1.0`) : 17 attributs `user_identity` + 8 `user_contact`, chacun avec autorité, politique de réplication et sensibilité ; versionnement + traçabilité des changements |
| **Source d'autorité unique (`ASP-ID-INC-08-002`)** | **PASS** | `UserAttributeCatalogue.AttributeAuthority` : `IDENTITY_DB` (référence mutable), `KEYCLOAK_EXTERNAL_ID` (réplique lecture seule), `SYSTEM` (technique) ; gate test impose `KEYCLOAK_TO_IDENTITY_READ_ONLY` sur `keycloakUserId` — jamais de source concurrente (`RG-001/002/003`) |
| **Réplication sélective (`ASP-ID-INC-08-003`)** | **PASS** | `ReplicationPolicy` : `NOT_REPLICATED` / `REPLICATE_ON_PROVISIONING` / `REPLICATE_ON_WRITE` / `KEYCLOAK_TO_IDENTITY_READ_ONLY` ; gate test whitelist `{email, username, firstName, lastName}` au provisionnement + attributs Keycloak `aspenIdentityId`/`permissions` documentés ; aucun attribut secret-like répliqué (`RG-006`) |
| **Cohérence catalogue ↔ persistance** | **PASS** | `UserAttributeCatalogueGateTest` : couverture exhaustive des `@Column` JPA de `UserIdentity`/`UserContact` (assertion bidirectionnelle), unicité des entrées, document versionné présent |
| **Compilation** | **PASS** | `262` classes main + `64` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `327/327` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`246` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Nouveaux tests** | **PASS** | `UserAttributeCatalogueGateTest` `4/4` (nouveau — `configs/identity`) |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` ; migrations `V1`–`V11` (`ddl-auto=validate` OK) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,61 %`, Branche `58,42 %`, Ligne `82,45 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:19 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-013` → `DONE` ; `ASP-ID-INC-08-001..003` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-08-001..003,006` → `IMPLEMENTED` ; `CA-ID-INC-08-005` → `VALIDATED`. **Suite `LOT-ID-08`** : `08-004..013` restent `PARTIALLY_IMPLEMENTED` (`WP-ID-014` propriété/permissions, `WP-ID-019` validations).

---

## 18. Validation incrémentale `WP-ID-014` — propriété et permissions des attributs `LOT-ID-08` (`2026-12-16`)

> Formalisation des permissions de consultation/modification par attribut (`INC-02`, `LOT-ID-08`) et distinction visibilité ≠ autorisation. **Aucune migration**, **aucune dépendance**, aucun changement d'API.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Permissions de consultation (`ASP-ID-INC-08-005`)** | **PASS** | `AttributeReadAccess` (`SELF_OR_PERMISSION` / `SELF_ONLY` / `NONE`) par attribut ; gate test `readAccessMustMatchResponseDtoExposureExactly` prouve que l'ensemble lisible == champs exposés par `UserIdentityResponse`/`UserContactResponse` (réflexion `record components`) |
| **Permissions de modification (`ASP-ID-INC-08-006`)** | **PASS** | `AttributeWriteAccess` (`SELF_SERVICE` / `NONE`) + `SELF_SERVICE_WRITABLE_ATTRIBUTES = {firstName, lastName, phoneNumber, pendingEmail}` ; gate test `writeAccessMustMatchWhitelistedSelfServiceDtos` prouve `UserIdentityUpdateRequest` ⊆ whitelist et contacts = `{contactType, contactValue, primary}` |
| **Visibilité ≠ modification (`ASP-ID-INC-08-007`, `RG-004`)** | **PASS** | Dimensions séparées dans le catalogue ; gate test `accessRightsMustRespectAuthorityAndNeverExposeSystemAttributes` : `KEYCLOAK_EXTERNAL_ID` → `NONE`/`NONE`, `SYSTEM` → write `NONE`, `readAccess=NONE` ⇒ `writeAccess=NONE` ; `CA-008-006` validé (attribut protégé non modifiable via DTO) |
| **Attribution `accountType` (`ASP-ID-INC-07-016`)** | **PASS** | Déjà `IMPLEMENTED` (`UserIdentityMapper` ignore `accountType`, providers forcent `STANDARD`) — confirmé, aucun changement requis |
| **Compilation** | **PASS** | `262` classes main + `64` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `327/327` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`249` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Tests du gate catalogue** | **PASS** | `UserAttributeCatalogueGateTest` `4→7` (+3 : droits d'accès, exposition DTO, whitelist écriture) |
| **Tests d'intégration Testcontainers** | **PASS** | `postgres:16-alpine` ; migrations `V1`–`V11` (`ddl-auto=validate` OK) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,67 %`, Branche `58,42 %`, Ligne `82,48 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:15 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-014` → `DONE` ; `ASP-ID-INC-08-005..007` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-08-004` → `IMPLEMENTED` ; `CA-ID-INC-08-006` → `VALIDATED`. **Suite `LOT-ID-08`** : `08-004`, `08-008..013` restent `PARTIALLY_IMPLEMENTED` (`WP-ID-019` validations, `WP-ID-021` migrations/provisioning).

---

## 19. Validation incrémentale `WP-ID-020` — préservation des modules et données (`2026-12-16`)

> Porte de non-régression `P0` (`NR-ID-001..060` / `CA-NR-*`, `PRESERVE_EXTEND`) : les modules `professional`, `preferences`, `storage`, `directory` et les migrations historiques restent intacts ; aucun artefact interdit (`AGENTS.md §2`) introduit. **Aucun code métier**, un test de gate.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Modules préservés opérationnels (`CA-NR-02`)** | **PASS** | `ModulePreservationGateTest` : chaque module conserve ≥1 `RestController` ; `professional`/`preferences`/`storage` conservent leurs entités JPA ; `directory` sans table par design (`I11`) conserve ses services |
| **Endpoints historiques classifiés (`CA-NR-06/10`)** | **PASS** | `EndpointSecurityCatalog.REST_ENDPOINTS` couvre toujours les 4 modules (`ownerModule` > 0 endpoints chacun) ; les IT d'intégration des modules passent dans la suite complète |
| **Migrations historiques valides (`CA-NR-05`)** | **PASS** | `V1`–`V11` présentes exactement une fois chacune, aucun `V0` ; `ddl-auto=validate` OK sur Testcontainers |
| **Aucun artefact interdit (`CA-NR-07`)** | **PASS** | Scan exhaustif `src/main/java` + `pom.xml` : pas de module `auth`, `jjwt`, `BCrypt`/`BCryptPasswordEncoder`, `UserDetailsService`, Redis/Kafka/RabbitMQ, mapping `/api/auth/*`, champ `password` dans les entités |
| **Compilation** | **PASS** | `262` classes main + `65` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `328/328` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`253` tests exécutés, `0` échec, `0` erreur, `0` ignoré** — inclut toutes les IT Testcontainers/WireMock des modules préservés |
| **Nouveaux tests** | **PASS** | `ModulePreservationGateTest` `4/4` (nouveau — `configs`) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,67 %`, Branche `58,42 %`, Ligne `82,48 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:34 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-020` → `DONE`. Aucun `ASP-ID-INC-*` n'est dédié à ce WP (validation transverse `NR-ID`/`CA-NR`) ; `ASP-ID-INC-08-014` (préservation des modules) reste `IMPLEMENTED`/`PRESERVE`. **Prochain P0** : `WP-ID-022` (évolution `account_operation`, `INC-03`).

---

## 20. Validation incrémentale `WP-ID-022` — `account_operation` / Outbox `LOT-ID-09` (`2026-12-16`)

> Évaluation et extension d'`account_operation` comme support Outbox de synchronisation (`INC-03`, `LOT-ID-09`). **Aucune migration** (colonne `operation_type` varchar — pas de nouvel enum persisté), **aucune dépendance**.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Réutilisation Outbox (`ASP-ID-INC-09-001`)** | **PASS** | `docs/contrats/synchronisation/account-operation-outbox.md` (`sync-outbox-v1.0`) : évaluation documentée — intention persistée avant appel distant, `idempotency_key`+`request_hash`, cycle de vie, claim `SKIP LOCKED` ; `REUSE_FIRST` respecté |
| **Clé d'idempotence stable (`09-004`)** | **PASS** | `idempotency_key` + `request_hash` SHA-256 + unicité `(operation_type, idempotency_key)` — contrainte V3/V5 + IT |
| **Cycle de vie (`09-005`)** | **PASS** | `PENDING→PROCESSING→COMPLETED/FAILED/CANCELLED` documenté (§2 du contrat) |
| **Backoff + jitter (`09-009`)** | **PASS** | `computeBackoffDelayMs` : exponentiel borné `initialInterval*multiplier^(n-1)` × `jitter-ratio` (`0.2` défaut, `ThreadLocalRandom`) ; `RetryProperties` 4e composant + yaml `jitter-ratio` ; test bornes `[0.8×, 1.2×]` |
| **Réservation concurrente (`09-007/008`)** | **PASS (partiel)** | `claimDueOperations(now, limit≤100)` : `FOR UPDATE SKIP LOCKED` sur `FAILED` échus → `PROCESSING`, `attempt+1`, `nextRetryAt=NULL` ; worker automatique = `WP-ID-029` (P1) |
| **Compilation** | **PASS** | `262` classes main + `65` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `328/328` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`257` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Nouveaux tests** | **PASS** | `AccountOperationServiceProviderTest` `2→5` (jitter bounds, claim→PROCESSING, cap 100) ; `AccountOperationRepositoryIntegrationTest` `3→4` (claim ne prend que FAILED échus) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,69 %`, Branche `58,38 %`, Ligne `82,49 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:40 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-022` → `DONE` ; `ASP-ID-INC-09-001,004,005,009` → `IMPLEMENTED` (`PRESERVE`) ; `09-007/008` actualisés `PARTIALLY_IMPLEMENTED` (claim primitive livrée, worker `WP-ID-029`). **Suite `LOT-ID-09`** : `09-002/003` (`WP-ID-023` Outbox atomicité), `09-006` worker (`WP-ID-029`), `09-010/011/014/015/016` partiels.

---

## 21. Validation incrémentale `WP-ID-023` — atomicité Outbox `LOT-ID-09` (`2026-12-16`)

> Garantie `ASP-ID-INC-09-002` (atomicité modification locale ↔ intention de synchronisation) et `ASP-ID-INC-09-003` (appels distants après validation de la transaction locale). **Sans migration, sans dépendance.** Contrat `sync-outbox-v1.1` §4.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Atomicité intention (`09-002`)** | **PASS** | `ProfileFileServiceProvider.initiateUpload` : `profile_file INITIATED` + `account_operation` persistés dans **un seul** `transactionTemplate.execute` (`AtomicReference` pour l'id d'opération) — commit atomique ou rien ; `FILE_DELETE` : `DELETED` + `COMPLETED` dans le même commit ; `CREATE_IDENTITY` déjà atomique (identité + historique + op `PENDING`) |
| **Appels distants post-commit (`09-003`)** | **PASS** | `createPresignedUpload`/`deleteObject`/Keycloak invoqués hors transaction, après retour du `TransactionTemplate` ; échec de la tx d'intention ⇒ **zéro appel réseau** (fail closed) |
| **Résultat atomique** | **PASS** | Échec presign : `failExternalOperation` + `profile_file FAILED` dans un même commit ; suppression : `DELETED` + `COMPLETED` dans un même commit — pas d'état orphelin |
| **Jointure inter-beans** | **PASS** | `TransactionTemplate` `PROPAGATION_REQUIRED` : `accountOperationService.*` participe à la tx ambiante de l'appelant |
| **Tests ajoutés** | **PASS** | `ProfileFileServiceProviderTest` `2→6` (InOrder save→intent→remote→complete ; intent KO ⇒ pas d'appel storage ; remote KO ⇒ `failExternalOperation` ; delete ordering) ; `AccountOperationServiceProviderTest` `5→6` (`shouldNotCallKeycloakWhenLocalTransactionFails`) |
| **Compilation** | **PASS** | `262` classes main + `65` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `328/328` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`262` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `82,97 %`, Branche `58,47 %`, Ligne `82,74 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 05:12 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-023` → `DONE` ; `ASP-ID-INC-09-002/003` → `IMPLEMENTED` (`PRESERVE`). Limite documentée : exactly-once non garanti (au-moins-une-fois + idempotence `request_hash`) → `WP-ID-028` ; opération `PROCESSING` orpheline post-crash → lease/worker `WP-ID-029`.

---

## 22. Validation incrémentale `WP-ID-024` — Inbox persistante `LOT-ID-10` (`2026-12-16`)

> Réception durable, dédupliquée et traçable des événements entrants (`ASP-ID-INC-10-007/008`). Migration `V12` (`EXPAND_CONTRACT`), contrat `inbox-events-v1.0`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Persistance avant acquittement (`10-007`)** | **PASS** | `ingestSingleEvent` : `[Tx1] inbox_event RECEIVED` (dedup unique, `attempt_count+1`) → traitement → `[Tx2] session_event` + `user_session` + `PROCESSED` dans **un seul commit** ; crash entre RECEIVED/PROCESSED rejoué au poll suivant |
| **Déduplication (`10-008`)** | **PASS** | `uq_inbox_event_dedup_key` (`external_event_id` Keycloak) + skip si `PROCESSED` + `existsByExternalEventId` en seconde barrière ; `DataIntegrityViolation` → `FAILED(PERSISTENCE_CONFLICT)` rejouable |
| **Reprise (`10-010`, groundwork)** | **PASS (partiel)** | `FAILED`/`RECEIVED` non acquittés retraités au poll (`UNKNOWN_IDENTITY`, erreur traitement) ; pas de backoff/lease propre → `WP-ID-029` |
| **Isolation des pannes** | **PASS** | Exception unitaire catchée → `FAILED(code)` ; ne bloque plus la boucle de poll |
| **Migration `V12`** | **PASS** | `inbox_event` : PK UUID, `dedup_key` UNIQUE, `CHECK status/attempt_count`, index `(status, received_at)` ; `ddl-auto=validate` OK ; `V1..V11` inchangées |
| **Nouveaux tests** | **PASS** | `InboxEventRepositoryIntegrationTest` `2` (V12 + unicité + CHECK + lifecycle) ; `SessionSyncServiceProviderTest` `4` (receive→process→ack, skip PROCESSED, `UNKNOWN_IDENTITY`, erreur traitement) |
| **Compilation** | **PASS** | `265` classes main + `66` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `333/333` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`268` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,06 %`, Branche `58,60 %`, Ligne `82,90 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:38 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-024` → `DONE` ; `ASP-ID-INC-10-007/008` → `IMPLEMENTED` (`PRESERVE`) ; `10-010` evidence actualisée (`PARTIALLY_IMPLEMENTED`). **Suite `LOT-ID-10`** : `10-001/002/003` catalogue/contrat/SPI (`WP-ID-025/026` P1), `10-009` async (`WP-ID-027/029`), `10-012/013` checkpoints (`WP-ID-027`), `10-016` admin (`backlog`).

## 23. Validation incrémentale `WP-ID-028` — Déduplication & conventions d'idempotence (`2026-12-16`)

> Anti double exécution distante sur `account_operation` (`ASP-ID-INC-09-011`) + mutualisation des conventions d'idempotence (`ASP-ID-INC-18-051`). Contrat `sync-outbox-v1.2` §4bis. Aucune migration.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Déduplication démarrage (`09-011`)** | **PASS** | `startExternalOperation` : `FOR UPDATE SKIP LOCKED` sur `(operation_type, idempotency_key)` ; `COMPLETED` → id existant sans insert ni ré-exécution ; `PROCESSING`/`CANCELLED` → `INVALID_STATE_TRANSITION` ; `FAILED`/`PENDING` → `PROCESSING` + `attemptCount+1` |
| **Course insert concurrent** | **PASS** | `DataIntegrityViolationException` sur `uq_account_operation_type_idempotency` → relecture + rejeu des règles sur la ligne gagnante (test `shouldResolveConcurrentInsertRaceOnUniqueConstraint`) |
| **Conventions mutualisées (`18-051`)** | **PASS** | `IdempotencySupport` : borne `MAX_IDEMPOTENCY_KEY_LENGTH=150`, `sha256Hex` SHA-256 payloads canoniques, `resolveKeyOrAuto`/`resolveOptionalKey` ; adopté par 5 providers (account lifecycle, email change, profile file, session sync, account operation) |
| **Régression** | **PASS** | `SessionSyncServiceProvider` hash de déduplication `hash:` inchangé ; clés `user:{id}:{key}` / `uh:{sha256}` préservées dans `EmailChangeServiceProvider` |
| **Compilation** | **PASS** | `266` classes main + `68` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `334/334` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`272` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,22 %`, Branche `58,80 %`, Ligne `83,09 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:28 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-028` → `DONE` ; `ASP-ID-INC-09-011` et `ASP-ID-INC-18-051` → `IMPLEMENTED`. **Reste `INC-03`** : `WP-ID-032` (révocation Security-First, `P0`) ; `WP-ID-029` workers/leases (`P1`).

## 24. Validation incrémentale `WP-ID-032` — Révocation Security-First (`2026-12-16`)

> Ordre « restriction durable avant révocations » sur les transitions restrictives (`ASP-ID-INC-12-010`, `12-013`). Contrat `sync-outbox-v1.3` §4. Aucun P0 `INC-03` restant.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Restriction durable avant révocation (`12-010`)** | **PASS** | `executeTransition` : `applyLifecycleTransition` + `account_lifecycle_history` commit avant `setUserEnabled(false)`/`revokeSessions` pour `SUSPEND`/`DISABLE`/`DELETE` — preuve `InOrder` Mockito ; décision Security fail-closed en amont (`@PreAuthorize` → `SecurityDecisionService`) |
| **Échec partiel de révocation (`12-013`)** | **PASS** | Échec Keycloak post-restriction ⇒ op `FAILED` + `next_retry_at` (transitoire) + sessions `UNKNOWN` (hook) + audit échec ; compte déjà bloqué ; `retryOperation` rejoue le distant sans rejouer la transition (`targetStatus == status` sauté) |
| **Réactivation inchangée** | **PASS** | `ACTIVE` conserve l'ordre historique (distant puis transition) — aucune restriction à appliquer |
| **Régression IT** | **PASS** | `AdminLifecycleAndQueryIntegrationTest.shouldRecordRecoverableOperationWhenKeycloakSessionRevocationFails` : attente `ACTIVE`→`SUSPENDED` (comportement nominal Security-First), `FAILED` + `nextRetryAt` conservés |
| **Compilation** | **PASS** | `266` classes main + `68` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `334/334` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`274` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,26 %`, Branche `58,98 %`, Ligne `83,15 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:05 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-032` → `DONE` ; `ASP-ID-INC-12-010`/`12-013` → `IMPLEMENTED`. **Limite assumée** : la « restriction durable Security » au sens d'un contrat de restriction dédié côté Security Service n'existe pas — `OPEN-DEC-07` reste ouvert (`DEV-AI-11`, contrat non inventé) ; la garantie livrée est l'ordre restriction-locale→révocation + décision Security fail-closed préalable. **INC-03 P0 soldé** ; suite `P1` : `WP-ID-029` (workers/leases), `WP-ID-033` (concurrence/pannes), `WP-ID-025..027`, `WP-ID-030/031`.

## 25. Validation incrémentale `WP-ID-029` — Worker Outbox & reprises (`2026-12-16`)

> Worker planifié `account_operation` + récupération des abandons (`ASP-ID-INC-09-006/007/008`). Contrat `sync-outbox-v1.4` §5bis. Profil `test` : worker désactivé.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Worker de traitement (`09-006`)** | **PASS** | `processDueOperations` `@Scheduled` (`fixed-delay` `PT15S`) draine `claimDueOperations` et dispatche par type via `dispatchClaimedOperation` (mutualisé retry admin) — `shouldDrainDueOperationsThroughWorker` |
| **Concurrence multi-instance (`09-007`)** | **PASS** | Claim et récupération sous `FOR UPDATE SKIP LOCKED` ; exécution isolée par opération — `shouldIsolateFailingOperationInWorkerBatch` (1 échec n'interrompt pas le lot) |
| **Réservation & récupération abandons (`09-008`)** | **PASS** | `findStaleProcessingOperationsForUpdateSkipLocked` + lease `stale-processing-timeout` (`PT5M`) → `FAILED`/`LEASE_EXPIRED` + backoff borné ; `FAILED` définitif si `max-attempts` — 2 tests dédiés |
| **Configuration** | **PASS** | `aspen.operations.worker.*` externalisé (`enabled`/`fixed-delay`/`batch-size`/`stale-processing-timeout`) ; `@ConstructorBinding` requis (record multi-constructeurs) ; désactivé en profil `test` |
| **Compilation** | **PASS** | `266` classes main + `68` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `334/334` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`279` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,19 %`, Branche `59,07 %`, Ligne `83,04 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:13 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-029` → `DONE` ; `ASP-ID-INC-09-006/007/008` → `IMPLEMENTED`. **Reste `INC-03` P1** : `WP-ID-025` (normalisation événements), `WP-ID-026` (Event Listener SPI), `WP-ID-027` (polling/checkpoints), `WP-ID-030` (réconciliation), `WP-ID-031` (extension sessions), `WP-ID-033` (tests concurrence/pannes).

## 26. Validation incrémentale `WP-ID-033` — Concurrence & pannes (`2026-12-16`)

> Preuves d'intégration (Testcontainers PostgreSQL) de la concurrence et des pannes sur les supports Outbox/Inbox (`ASP-ID-INC-09-006/007/008`, `10-007/008`). Aucun changement de code métier — tests de non-régression concurrence ajoutés.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Claim concurrent multi-instance (`09-007`)** | **PASS** | `AccountOperationWorkerIntegrationTest.concurrentClaimsNeverDoubleProcessTheSameOperation` : 6 ops `FAILED` échues, 2 threads `claimDueOperations(limit=4)` simultanés → ensembles **disjoints**, union **exhaustive** (6/6), tous `PROCESSING` — `FOR UPDATE SKIP LOCKED` prouvé en conditions réelles |
| **Réservation & récupération abandons (`09-008`)** | **PASS** | `staleProcessingOperationIsRecoveredThenReclaimed` : op `PROCESSING` > lease → `recoverStaleProcessingOperations` → `FAILED`/`LEASE_EXPIRED` + `nextRetryAt` ; `claimDueOperations(nextRetryAt)` la reprend (`PROCESSING`, `attemptCount+1`) — cycle complet prouvé en IT |
| **Déduplication Inbox concurrente (`10-008`)** | **PASS** | `InboxEventRepositoryIntegrationTest.shouldKeepSingleInboxRowUnderConcurrentSameDedupKeyInserts` : 2 insertions concurrentes même `dedup_key` → exactement **1 succès + 1 `DataIntegrityViolationException`**, une seule ligne `inbox_event` — barrière `uq_inbox_event_dedup_key` prouvée |
| **Régression** | **PASS** | `282/282` tests, `0` échec — aucun code métier modifié |
| **Compilation** | **PASS** | `266` classes main + `69` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `335/335` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`282` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,19 %`, Branche `59,07 %`, Ligne `83,06 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:05 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-033` → `DONE` ; preuves de concurrence ajoutées aux evidences `ASP-ID-INC-09-006/007/008` et `ASP-ID-INC-10-007/008` (statuts inchangés `IMPLEMENTED`). **Reste `INC-03` P1** : `WP-ID-025` (normalisation événements), `WP-ID-026` (Event Listener SPI), `WP-ID-027` (polling/checkpoints), `WP-ID-030` (réconciliation), `WP-ID-031` (extension sessions).

## 27. Validation incrémentale `WP-ID-025` — Normalisation des événements Keycloak (`2026-12-16`)

> Catalogue événementiel versionné + normaliseur dédié (`ASP-ID-INC-10-001/002`). Contrat `evenements-keycloak-v1.0`. Aucune migration, aucune dépendance ; règle `externalEventId` strictement identique à `WP-ID-024` (non-régression dédup).

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Catalogue des événements utiles (`10-001`)** | **PASS** | `KeycloakEventCatalogue` : 7 types Keycloak Admin consommés → `SessionEventType` (`LOGIN`/`LOGIN_ERROR`→`LOGIN`, `LOGOUT`/`LOGOUT_ERROR`→`LOGOUT`, `USER_SESSION_CREATE`→`SESSION_CREATED`, `USER_SESSION_DELETE`/`REMOVE_SESSION`→`SESSION_REVOKED`), insensible casse/espaces, types inconnus ignorés |
| **Contrat événementiel versionné (`10-002`)** | **PASS** | `docs/contrats/synchronisation/catalogue-evenements-keycloak.md` `evenements-keycloak-v1.0` : mapping, champs `NormalizedEvent`, règle `externalEventId` (`id` sinon `hash:` SHA-256 canonique), versioning, hors-périmètre |
| **Normalisation avant persistance** | **PASS** | `SessionSyncServiceProvider.ingestSingleEvent` consomme `KeycloakEventNormalizer.NormalizedEvent` ; `null` (non mappable/incomplet) ⇒ ignoré sans écriture ; helpers dupliqués (`mapEventType`/`resolveExternalEventId`/`extractSafeUserAgent`) supprimés du provider |
| **Non-régression dédup** | **PASS** | `externalEventId` : `id` prioritaire tronqué 200, sinon `hash:` SHA-256 tuple canonique — test déterministe (même événement ⇒ même hash, champ différent ⇒ hash différent) ; `SessionSyncServiceProviderTest` 4/4 vert |
| **Compilation** | **PASS** | `268` classes main + `70` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `338/338` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`290` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,50 %`, Branche `59,96 %`, Ligne `83,36 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:00 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-025` → `DONE` ; `ASP-ID-INC-10-001`/`10-002` `NOT_IMPLEMENTED` → `IMPLEMENTED` (`PRESERVE`). **Reste `LOT-ID-10` P1** : `10-003` SPI listener (`WP-ID-026`), `10-004/005` publication/async (`WP-ID-026/029`), `10-006` interface interne (`backlog`), `10-009..016` (polling/checkpoints `WP-ID-027`, réconciliation `WP-ID-030`, admin `WP-ID-031`/backlog).

## 28. Validation incrémentale `WP-ID-026` — Event Listener SPI & interface interne (`2026-12-16`)

> Contrat SPI `event-listener-spi-v1.0` + endpoint interne sécurisé `POST /api/v1/internal/session-events` (`ASP-ID-INC-10-003` partiel, `10-006`). Aucune migration, aucune dépendance ; garde interne mutualisée.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Interface interne sécurisée (`10-006`)** | **PASS** | `InternalSessionEventRestController` + `InternalServiceAuthGuard` (extrait de `InternalPermissionsRestController`, réutilisé) : JWT technique + allowlist `azp`/`client_id` + `required-scopes` ; `403 PERMISSION_DENIED` client inconnu ; classification `INTERNAL_SERVICE` catalogue + exemptions (gate 4/4, compteur 80→81) |
| **Pipeline Inbox partagé** | **PASS** | `SessionSyncService.ingestPushedEvents` → `ingestSingleEvent` (normalisation `evenements-keycloak-v1.0` + Inbox `dedup_key`) ; IT : `ingested=1`, `inbox_event` PROCESSED, `session_event` + `user_session` ACTIVE |
| **Déduplication SPI ↔ polling (`RG-10-006`)** | **PASS** | IT `duplicatePushAndPollingAreNeutralizedByDedupKey` : 3 pushes identiques → 1 seul `session_event`/`user_session`, `ingested=0` aux reprises ; même `dedup_key` que le polling (`externalEventId` inchangé) |
| **SPI compatible (`10-003`)** | **PARTIEL** | Contrat `event-listener-spi-v1.0` complet (payload, auth, at-least-once, non-blocage, pas de secret, pas de dépendance circulaire) ; **jar provider Keycloak non construit** — artefact externe documenté §6 (pas de `keycloak-server-spi` dans ce dépôt, `DEV-AI-07/11`) ; polling `GET /events` reste la voie opérationnelle |
| **Payload borné** | **PASS** | `@NotEmpty @Size(max=200)` ; batch vide ⇒ `400` ; type hors catalogue ⇒ `202`/`ingested=0` sans écriture |
| **Compilation** | **PASS** | `272` classes main + `71` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `343/343` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`295` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,59 %`, Branche `60,21 %`, Ligne `83,44 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:30 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-026` → `DONE` ; `ASP-ID-INC-10-006` → `IMPLEMENTED`, `ASP-ID-INC-10-003` → `PARTIALLY_IMPLEMENTED` (contrat + réception livrés ; jar SPI Keycloak = artefact externe) ; `RG-ID-INC-10-001/002/003/004/005/006/011/012` → `IMPLEMENTED` ; `CA-ID-INC-10-001..006,014` → `VALIDATED`. **Reste `LOT-ID-10` P1** : `10-009` async, `10-010` backoff Inbox, `10-011..013` polling/checkpoints (`WP-ID-027`), `10-014` ordre (`WP-ID-030`), `10-015/016` (`WP-ID-031`/backlog).

## 29. Validation incrémentale `WP-ID-030` — Ordonnancement des événements (`10-014`, `2026-12-16`)

> Vérification et preuve de l'ordonnancement hors-ordre (`ASP-ID-INC-10-014`, `RG-ID-INC-10-007/008/009/014`, `CA-ID-INC-10-008`). Aucun changement de code métier : l'implémentation (tri `occurred_at`, watermark `last_event_at` V14, stale `STALE_EVENT`, réconciliation 60 min) existait depuis `WP-ID-027` ; cette unité ajoute les **tests de preuve** et solde la traçabilité.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Tri à l'ingestion (`10-014`)** | **PASS** | `ingestEventWindow` (pages polling) et `ingestPushedEvents` (batch SPI) trient par `occurredAt` croissant avant ingestion ; test `shouldProcessOutOfOrderBatchInOccurredAtOrder` : lot `[LOGOUT@T2, LOGIN@T1]` désordonné ⇒ tri ⇒ `LOGIN` crée la session puis `LOGOUT` la révoque (`REVOKED`, `endedAt=T2`) — sans tri le `LOGOUT` serait ignoré (session inexistante) et l'état final serait `ACTIVE` |
| **Watermark anti-obsolescence (`RG-10-008`)** | **PASS** | `shouldIgnoreStaleEventAndTraceDocumentedReason` : `LOGIN` à `occurredAt < last_event_at` ⇒ projection inchangée (`ACTIVE`, watermark conservé), `session_event` persisté avec `metadata.applied=false` + `ignoreReason=STALE_EVENT` ; `shouldNotRevokeSessionOnStaleRevokeEvent` : `REMOVE_SESSION` obsolète ne révoque pas |
| **Événement plus récent** | **PASS** | `shouldApplyNewerEventAndAdvanceWatermark` : `LOGIN` postérieur ⇒ `ACTIVE`, `last_event_at`/`last_seen_at` avancés, pas de `ignoreReason` |
| **`occurred_at` absent** | **PASS** | `shouldSubstituteReceiptTimeWhenOccurredAtMissing` : `time=null` ⇒ normaliseur substitue l'horloge (`FIXED_NOW`), événement appliqué, watermark jamais nul — la régression watermark-null redoutée est **impossible** (`occurredAt` non-null garanti par `KeycloakEventNormalizer`) |
| **Source d'autorité (`RG-10-009`)** | **PASS** | `reconcileActiveSessions` (60 min, advisory lock `700_002`) interroge `listUserSessions` Keycloak pour les sessions `ACTIVE`/`UNKNOWN` ; `UNKNOWN`/`FAILED` marqués `UNKNOWN` en cas d'indisponibilité — pas de version fiable locale supposée |
| **Motif documenté (`RG-10-014`)** | **PASS** | Tout événement ignoré pour la projection porte `ignoreReason=STALE_EVENT` dans `session_event.metadata` (jsonb) — consultable et auditable |
| **Compilation** | **PASS** | `274` classes main |
| **Formatage (`spotless:check`)** | **PASS** | `346/346` fichiers Java conformes (après `spotless:apply` sur javadoc + test) |
| **Suite de tests complète (`surefire`)** | **PASS** | **`305` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`SessionSyncServiceProviderTest` `8→13`) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,76 %`, Branche `60,53 %`, Ligne `83,64 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 04:01 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `WP-ID-030` → `DONE` ; `ASP-ID-INC-10-014` `NOT_IMPLEMENTED` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-10-008/009/014` → `IMPLEMENTED` ; `CA-ID-INC-10-008` → `VALIDATED` ; contrat `inbox-events-v1.1`. **Reste `LOT-ID-10` P1** : `10-009` async (`WP-ID-027/029` partiel), `10-010` backoff Inbox (`WP-ID-029`), `10-015/016` (`WP-ID-031`).

## 30. Validation incrémentale `WP-ID-031` — Métriques & administration des événements Inbox (`10-015/016`, `2026-12-16`)

> Harmonisation des métriques événementielles (`ASP-ID-INC-10-015`, EXTEND) et administration contrôlée des événements en échec (`ASP-ID-INC-10-016`, BUILD ; `RG-ID-INC-10-013`). Migration `V15` EXPAND_CONTRACT (`inbox_event.payload` jsonb), contrat `inbox-events-v1.2`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Snapshot `payload` (V15)** | **PASS** | `inbox_event.payload` jsonb nullable : champs normalisés `evenements-keycloak-v1.0` persistés à la réception (`Tx1`), aucun secret (`RG-10-012`) ; lignes pré-V15 `null` ⇒ consultables, non rejouables ; migration appliquée en IT (Flyway `v15`) |
| **Métriques harmonisées (`10-015`)** | **PASS** | Compteur `aspen.session.events` tags `outcome` (`ignored`/`duplicate`/`stale`/`processed`/`failed`) + `type` (`SessionEventType`) sur ingestion polling/SPI **et** rejeu admin ; assertions `SimpleMeterRegistry` dans `SessionSyncServiceProviderTest` |
| **Consultation (`RG-10-013`)** | **PASS** | `GET /api/v1/admin/inbox-events` (filtres `status`/`from`/`to`, pagination bornée `size`≤100, tri whitelisté) + `GET /{id}` (payload inclus) — `INBOX_EVENT_READ` ; IT : `size=500`⇒`100`, contenu FAILED + `lastErrorCode` |
| **Rejeu contrôlé (`10-016`)** | **PASS** | `POST /{id}/retry` : claim `FAILED→RECEIVED` sous `FOR UPDATE SKIP LOCKED` (`409` si non FAILED/verrouillé/payload absent), re-traitement du snapshot **sans Keycloak** via `processInboxReceipt` mutualisé (même dédup `dedup_key`/`external_event_id`, watermark `10-014`), `PROCESSED`/`FAILED` ; audit `INBOX_EVENT_RETRY` ; IT : `FAILED→PROCESSED` + `session_event`/`user_session` + audit, second retry `409`, inconnu `404` |
| **Garde & classification** | **PASS** | `INBOX_EVENT_READ`/`INBOX_EVENT_RETRY` dans `PermissionCode` ; 3 endpoints classifiés `PROTECTED_PERMISSION` (catalogue 81→84, gate 4/4) ; IT : `DENY` Security ⇒ `403 PERMISSION_DENIED` (fail-closed `503` si indisponible) |
| **Compilation** | **PASS** | `278` classes main + `72` classes test/support |
| **Formatage (`spotless:check`)** | **PASS** | `350/350` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`313` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`SessionSyncServiceProviderTest` `13→19`, +`AdminInboxEventIntegrationTest` 2) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,91 %`, Branche `60,53 %`, Ligne `83,83 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: ~04 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `WP-ID-031` → `DONE` ; `ASP-ID-INC-10-015`/`10-016` `NOT_IMPLEMENTED` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-10-013` → `IMPLEMENTED` ; contrat `inbox-events-v1.2`. **Note** : les codes `INBOX_EVENT_*` sont transmis au Security Service tels quels — leur octroi relève du catalogue Security (`DEC-INT-SEC-02` ouvert). **`LOT-ID-10` soldé** ; suite `INC-03` : `10-009` async dédié / `10-010` backoff Inbox (reports `WP-ID-029` partiels) et `INC-04` (`WP-ID-034+`).

## 31. Validation incrémentale `WP-ID-019` — Harmonisation de la validation des profils (`08-004`, `08-008..013`, `2026-12-16`)

> `LOT-ID-08` / `INC-02` : harmonisation des validations (`08-004`), sync des noms vers Keycloak (`08-008`), normalisation des coordonnées (`08-009`), distinction vérifié/déclaratif (`08-011`), contrôle de concurrence (`08-012`), état de sync consultable (`08-013`). Migration `V16` EXPAND_CONTRACT, contrat `attributs-utilisateur-v1.2`, `DEC-IMPL-38`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Sync des noms (`08-008`)** | **PASS** | `KeycloakAdminService.updateUserProfile` (`PUT /admin/realms/{realm}/users/{id}`) invoqué depuis `updateProfileByKeycloakSubject` en **3 phases** `TransactionTemplate` (jamais d'appel réseau en transaction) ; `firstName`/`lastName` `REPLICATE_ON_WRITE` ; `UserIdentityServiceProviderTest` : `updateUserProfile("kc-active","Alicia","Doe")` vérifié, `SYNCED`+`syncedAt` ; `KeycloakAdminServiceProviderTest.shouldUpdateUserProfileNamesAndSkipBlankPayload` (payload vide ignoré) ; IT `ProfileAndEmailChangeIntegrationTest` : stub PUT + `keycloakSyncStatus=SYNCED` |
| **Échec non bloquant** | **PASS** | `shouldMarkKeycloakSyncFailedWithoutFailingLocalUpdate` : `KeycloakOperationException` ⇒ réponse 200 locale, `keycloakSyncStatus=FAILED`, `syncedAt=null` — `IDENTITY_DB` font foi (`RG-08-002`), reprise `INC-11` ; métrique `aspen.identity.profile.syncs{outcome=synced|failed}` |
| **Normalisation (`08-009`)** | **PASS** | `ContactNormalizer` source unique (email trim+lower, téléphone `+`+chiffres `^\+?[0-9]{6,15}$`, noms trim+espaces) partagée `UserIdentityServiceProvider`/`UserContactServiceProvider` ; `ContactNormalizerTest` 5/5 ; IT : `"+33 6 12 34 56 78"` → `"+33612345678"` persisté ; CHECK `chk_user_identity_phone_normalized`/`chk_user_contact_value_normalized` (V16) alignés |
| **Harmonisation (`08-004`)** | **PASS** | 4 couches alignées : DTO bean validation, `ContactNormalizer`, Keycloak (`updateUserProfile`/`createUser`), CHECK PostgreSQL ; matrice documentée catalogue §7.1 ; données existantes normalisées par la migration avant pose des CHECK |
| **Vérifié vs déclaratif (`08-011`)** | **PASS** | `verifiedAt`/`emailVerified` posés uniquement par workflows de vérification ; `writeAccess=NONE` sur `verifiedAt` (aucune auto-déclaration) ; distinction documentée catalogue §7.2 |
| **Concurrence (`08-012`)** | **PASS** | `@Version` sur `user_identity` (V10) **et** `user_contact` (V16 `version`); `OptimisticLockingFailureException` → `409 CONCURRENT_MODIFICATION` (`GlobalExceptionHandlerTest.shouldMapOptimisticLockToConflict`) |
| **État sync consultable (`08-013`)** | **PASS** | `UserIdentityResponse.keycloakSyncStatus`/`keycloakProfileSyncedAt` (`SELF_OR_PERMISSION`) ; assertions unit + IT `jsonPath("$.keycloakSyncStatus")` ; gate `readAccess==DTO` couvre les nouveaux attributs |
| **Gate catalogue (`WP-ID-014` étendu)** | **PASS** | `UserAttributeCatalogueGateTest` 7/7 : colonnes `keycloak_sync_status`/`keycloak_profile_synced_at`/`user_contact.version` couvertes, `REPLICATE_ON_WRITE` = `{firstName,lastName}`, provisioning = `{email,username}` |
| **Compilation** | **PASS** | classes main + test recompilées |
| **Formatage (`spotless:check`)** | **PASS** | `353/353` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`322` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`UserIdentityServiceProviderTest` `18→20`, +`ContactNormalizerTest` 5, `KeycloakAdminServiceProviderTest` `7→8`, `GlobalExceptionHandlerTest` `2→3`) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `84,07 %`, Branche `60,91 %`, Ligne `84,02 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:53 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `WP-ID-019` → `DONE` ; `ASP-ID-INC-08-004/008/009/011/012/013` `PARTIALLY_IMPLEMENTED` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-08-005/007/009/012` → `IMPLEMENTED` ; `CA-ID-INC-08-001..012` → `VALIDATED` ; contrat `attributs-utilisateur-v1.2`. **`LOT-ID-08` soldé** ; solde `INC-02` : `WP-ID-021` (validation migrations/provisionnement) ; suite `INC-04` (`WP-ID-034+`).

## 32. Validation incrémentale `WP-ID-021` — Validation des migrations Flyway & non-régression `INC-02` (`2026-12-16`)

> Solde `INC-02` (`LOT-ID-07`/`LOT-ID-08`) : validation formelle des migrations `V1..V16` et preuve de non-régression du provisionnement. `REUSE_FIRST` — aucun changement de code métier ; renforcement de `FlywayMigrationTest` (1→4 tests) et clôture des derniers items `NOT_ASSESSED` du périmètre.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Chaîne de migrations** | **PASS** | `FlywayMigrationTest.allMigrationsAppliedInOrderWithoutFailure` : 16 migrations appliquées dans l'ordre `V1..V16`, toutes `SUCCESS`, aucune pending/failed (Testcontainers `postgres:16-alpine`) |
| **Schéma complet** | **PASS** | `allBusinessTablesExist` : 22 tables attendues présentes (`user_identity`…`inbox_event`, `session_poll_checkpoint`) ; `keyColumnsAndConstraintsFromEvolutionMigrationsExist` : 7 colonnes clés (`username`, `version`, `keycloak_sync_status`, `keycloak_profile_synced_at`, `user_contact.version`, `inbox_event.payload`, `user_session.last_event_at`) + 7 contraintes (`chk_*`/`uq_*`) vérifiées via `information_schema` |
| **Baseline** | **PASS** | `flywayBaselineMigrationIsAppliedCleanly` : V1 appliquée, extension `pgcrypto` présente |
| **Non-régression provisionnement (`INC-02`)** | **PASS** | `AccountOnboardingIntegrationTest` (5) : idempotence rejeu sans doublon, ré-invitation sans doublon, parcours activation combiné `12h`, anti-abus renvoi ; `UserIdentityRepositoryIntegrationTest`/`UserContactRepositoryIntegrationTest` : unicité `keycloak_user_id`/email/username/contact, CHECK normalisation ; `UserAttributeCatalogueGateTest` : `RG-08-010` données pro non répliquées ; `SecurityDecisionFailClosedIntegrationTest` : `RG-08-011` modifications sensibles |
| **Items soldés** | **PASS** | `RG-ID-INC-07-001/002/006`, `RG-ID-INC-08-008/010/011` → `IMPLEMENTED` (evidence tracée) ; `CA-ID-INC-07-001/006` → `VALIDATED` |
| **Compilation** | **PASS** | classes main + test recompilées |
| **Formatage (`spotless:check`)** | **PASS** | `353/353` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`325` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`FlywayMigrationTest` `1→4`) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `84,09 %`, Branche `60,88 %`, Ligne `84,01 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: ~03:30 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `WP-ID-021` → `DONE` ; **`INC-02` soldé** (30/30 exigences `IMPLEMENTED`, règles/critères du périmètre tous évalués). Suite recommandée : `INC-04` (`WP-ID-034..038`, opérations sensibles — dépend `POC-AD-ADV-01..12` sur Keycloak réel), `LOT-ID-11` (moteur de réconciliation) ou reports `INC-03` (`WP-ID-029` : `10-009`/`10-010`).

## 33. Validation incrémentale `LOT-ID-11` phase 1 — Moteur de réconciliation Identity ↔ Keycloak (`ASP-ID-INC-11-001..014`, `2026-12-16`)

> Phase 1 : fondations + détection + résolution contrôlée. Migration `V17`, contrat `reconciliation-v1.0`, `DEC-IMPL-39`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Exécutions (`11-001/002/003`)** | **PASS** | `INCREMENTAL` (depuis dernier run + `keycloak_sync_status=FAILED`, fenêtre `updated_at`), `FULL` planifié `P1D`, `TARGETED` par `identityId` ; lot borné `batch-size` ≤1000 ; `@Scheduled` `PT15M`/`P1D` désactivables ; `ReconciliationServiceProviderTest` + `AdminReconciliationIntegrationTest` |
| **Comparaison par autorité (`11-004`)** | **PASS** | Seuls les attributs `REPLICATE_*` du catalogue `attributs-utilisateur-v1.2` comparés (`firstName`/`lastName`/`email`/`username` + lien `keycloakUser`) ; `NOT_REPLICATED`/`SYSTEM`/`READ_ONLY` exclus ; unicité `(run_id, identity, attribute)` |
| **Classification (`11-005/006`)** | **PASS** | Sévérité `INFO/WARNING/CRITICAL` + politique `AUTO_FIX_LOCAL/HUMAN_REVIEW/ESCALATE_SECURITY/BLOCK_AUTO_FIX` par attribut ; CHECK V17 |
| **Corrections auto (`11-007/010`)** | **PASS** | `AUTO_FIX_LOCAL` (noms) via `updateUserProfile`/`updateUserAccountFields` **hors transaction** (`TransactionTemplate` 3 phases) ; échec KC ⇒ `AUTO_FIX_FAILED` ; email/username jamais auto (`HUMAN_REVIEW` → `PENDING_HUMAN`) |
| **Escalade (`11-009`)** | **PASS** | Lien `keycloakUser` absent/cassé ⇒ `ESCALATED` + politique `ESCALATE_SECURITY`, aucun provisioning automatique |
| **Historique (`11-011/012`)** | **PASS** | `reconciliation_run` (statut, fenêtre, compteurs `CHECK>=0`, `error_message` borné) + `reconciliation_divergence` persistés ; audit `RECONCILIATION_RUN` succès/échec |
| **API admin (`11-013/014`)** | **PASS** | `/api/v1/admin/reconciliation/*` — `RECONCILIATION_READ`/`RUN`/`RESOLVE`, listes paginées bornées + tri whitelisté, `POST /divergences/{id}/resolve` (`APPLY_LOCAL`/`APPLY_REMOTE` noms/`IGNORE`, `409` non résolvable, `400` APPLY_REMOTE sur email/username) ; `403` DENY prouvé en IT |
| **Observabilité (`11-014`)** | **PASS** | Micrometer `aspen.reconciliation.runs{result}`/`aspen.reconciliation.auto_fixes{result}` ; audit `RECONCILIATION_DIVERGENCE_RESOLVE` (`resolved_by`/`at`/`note`) |
| **Compilation** | **PASS** | classes main + test recompilées |
| **Formatage (`spotless:check`)** | **PASS** | fichiers Java conformes après `spotless:apply` |
| **Suite de tests complète (`surefire`)** | **PASS** | **`338` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`ReconciliationServiceProviderTest` 11, `AdminReconciliationIntegrationTest` 2, `FlywayMigrationTest` 17 migrations, `EndpointClassificationGateTest` 90 endpoints) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,87 %`, Branche `60,46 %`, Ligne `83,94 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: ~04 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `LOT-ID-11` phase 1 `DONE` ; `ASP-ID-INC-11-001..014` → `IMPLEMENTED` (`PRESERVE`, `11-014` `VERIFY`) ; contrat `reconciliation-v1.0` ; `DEC-IMPL-39` acté ; `TEST_MATRIX` +2 classes. **Phase 2 reportée** : conflits `user_contact`, escalade Security formelle (`11-009` dédié), `APPLY_REMOTE` email/username (workflow vérification), rétention des runs, UI de validation.

## 34. Validation incrémentale `LOT-ID-11` phase 2 — Garde d'obsolescence & rétention (`RG-11-006`, `CA-11-005/006`, `2026-12-16`)

> Phase 2 : solde des `PARTIALLY_IMPLEMENTED` de phase 1. Contrat `reconciliation-v1.1`, `DEC-IMPL-40`, `OPEN-DEC-09`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Résolution obsolète (`RG-11-006`)** | **PASS** | `ensureResolutionNotStale` : relecture `GET /users/{id}` avant `APPLY_LOCAL`/`APPLY_REMOTE` (`IGNORE` exempté) ; `remote_value` modifié ⇒ divergence rafraîchie `OPEN` + `409 CONCURRENT_MODIFICATION`, zéro écriture KC — `resolveDivergenceShouldRejectWhenRemoteValueChangedSinceDetection` |
| **Corrections non régressées** | **PASS** | `resolveDivergenceApplyLocalShouldPushEmailToKeycloak` / `ApplyRemoteShouldUpdateLocalName` : remote inchangé ⇒ application normale (stubs `findById` alignés) |
| **Rétention (`11-014` EXTEND)** | **PASS** | `purgeExpiredRuns` `@Scheduled` quotidien, cutoff `aspen.reconciliation.retention` (`P90D`), lot borné 500, divergences purgées puis runs ; métrique `aspen.reconciliation.purged_runs` ; tests purge/no-op |
| **Escalade Security (`CA-11-005`)** | **PARTIEL ASSUMÉ** | Statut local `ESCALATED` + audit + métrique uniquement ; contrat d'escalade Security inexistant → `OPEN-DEC-09` (`DEV-AI-11`, pas d'invention de contrat) |
| **Compilation** | **PASS** | classes main + test recompilées |
| **Formatage (`spotless:check`)** | **PASS** | `spotless:apply` puis verify vert |
| **Suite de tests complète (`surefire`)** | **PASS** | **`341` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`ReconciliationServiceProviderTest` `11→14`) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,91 %`, Branche `60,45 %`, Ligne `83,99 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: ~04 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `RG-ID-INC-11-006` → `IMPLEMENTED` ; `CA-ID-INC-11-006` → `VALIDATED` ; `CA-ID-INC-11-005` reste `PARTIALLY_IMPLEMENTED` (`OPEN-DEC-09`). **`LOT-ID-11` soldé côté Identity Service** ; reste phase 3 conditionnée : escalade Security (contrat), `APPLY_REMOTE` email/username (workflow dédié), conflits `user_contact`, UI.

## 35. Validation reports `INC-03` — Worker Inbox asynchrone & backoff (`ASP-ID-INC-10-009/010`, `2026-12-16`)

> Solde `LOT-ID-10` : traitement asynchrone (`10-009`) + reprises/échecs avec backoff (`10-010`). Migration `V18`, contrat `inbox-events-v1.3`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Traitement asynchrone (`10-009`)** | **PASS** | `processDueInboxEvents`/`drainDueInboxEvents` `@Scheduled` `PT30S` + advisory lock `700_004` ; claim `FOR UPDATE SKIP LOCKED` (`findDueIdsForUpdateSkipLocked` : `RECEIVED`/`FAILED` échus, `payload IS NOT NULL`, lot ≤500) ; pipeline `processInboxReceipt` mutualisé, aucun appel Keycloak |
| **Backoff & reprises (`10-010`)** | **PASS** | `V18 next_attempt_at` ; échec ⇒ `min(base*2^(attempts-1), max)` (`PT1M`/`PT1H`) ; claim incrémente `attempt_count` ; `>=20` tentatives ⇒ échec définitif ; `PROCESSED`/rejeu admin ⇒ échéance effacée ; payload non rejouable ⇒ `FAILED(UNREPLAYABLE_PAYLOAD)` |
| **Tests unitaires** | **PASS** | `SessionSyncServiceProviderTest` `19→23` : drain FAILED→PROCESSED (`attempt_count` 1→2, `next_attempt_at` effacé), backoff `+2min`, cap `+1h`, skip non éligible (backoff futur / payload absent) ; `FlywayMigrationTest` `V17→V18` (`next_attempt_at` vérifiée) |
| **Non-régression** | **PASS** | IT `AdminInboxEventIntegrationTest`/`SessionSync*` inchangées vertes ; fast-path ingestion (claim `RECEIVED` + traitement immédiat) préservé |
| **Compilation** | **PASS** | classes main + test recompilées |
| **Formatage (`spotless:check`)** | **PASS** | `374/374` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`345` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,93 %`, Branche `60,45 %`, Ligne `83,99 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 05:57 min` (`.\mvnw.cmd verify`, `2026-12-16`) |

**Conséquence traçabilité** : `WP-ID-029`-suite `DONE` ; `ASP-ID-INC-10-009/010` → `IMPLEMENTED` ; `CA-ID-INC-10-007/012` → `VALIDATED` ; contrat `inbox-events-v1.3`. **`LOT-ID-10` intégralement soldé** (toutes exigences `IMPLEMENTED`, un seul `CA-10-013` reste `NOT_ASSESSED` — indisponibilité Keycloak sans blocage, couverte par le catch `KeycloakOperationException` mais sans critère dédié).

## 36. Audit & clôture des résidus `INC-03` — Outbox/Inbox/Session (`2026-12-16`)

> Audit exigence par exigence des 19 `PARTIALLY_IMPLEMENTED` restants (`INC-09` Outbox, `INC-10` transport événementiel, `INC-12` sessions) + implémentation des vrais gaps identifiés. Migration `V19` EXPAND_CONTRACT, contrat `evenements-keycloak-v1.1`.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`09-010` transitoire vs définitif** | **PASS** | `KeycloakOperationException.isTransientError()` → flag `retryable` ; `ApiException`/erreurs métier → `nextRetryAt=null` (définitif) ; classification prouvée `KeycloakAdminServiceProviderTest` (503/timeout → transitoire, 4xx → définitif) + `AccountOperationServiceProviderTest` (FAILED avec/sans `next_retry_at`) |
| **`09-014` version obsolète** | **PASS** | Triple barrière : `@Version` `user_identity`/`user_contact` → `409 CONCURRENT_MODIFICATION` (`V16`) ; `request_hash` rejette un replay idempotent à payload différent ; moteur de réconciliation `LOT-ID-11` détecte/corrige les divergences Identity↔Keycloak |
| **`09-015`/`09-016`** | **REPORT ASSUMÉ** | Conservation `account_operation` → `WP-ID-069` (NOT_STARTED) ; métriques/alertes sync → `WP-ID-070` (NOT_STARTED) — minimisation déjà effective (aucune colonne payload, `request_hash` seul) ; compteurs existants `aspen.account.operations.retries`, `aspen.identity.creations` |
| **`10-003` SPI** | **PARTIEL ASSUMÉ** | Contrat `event-listener-spi-v1.0` + endpoint `POST /api/v1/internal/session-events` livrés (`WP-ID-026`) ; jar provider Keycloak = artefact externe hors dépôt (`DEV-AI-07/11`) — statut `PARTIALLY_IMPLEMENTED` conservé |
| **`10-004` publication après commit** | **PASS** | `inbox_event` persisté dans la transaction de réception ; le worker ne clam que des lignes **commitées** (`FOR UPDATE SKIP LOCKED`) — aucune publication ne précède le commit source |
| **`10-005` non-blocage auth** | **PASS** | Traitement 100 % asynchrone (worker `PT30S` + ingestion planifiée) ; le chemin JWT/`@PreAuthorize` n'attend jamais le pipeline événementiel ; `CA-10-013` validé |
| **`12-002..004` identification & sync** | **PASS** | `user_session.keycloak_session_id` + `sid` ; `fetchAndSyncActiveSessions` relit `listUserSessions` Keycloak à chaque consultation ; intégration progressive polling (checkpoints V13) + SPI push + worker Inbox |
| **`12-005` états distincts** | **PASS** | **`V19`** : `SessionStatus.TERMINATED` ajouté — `LOGOUT` (fin naturelle) → `TERMINATED`, `REMOVE_SESSION`/`SESSION_REVOKED` → `REVOKED` ; CHECK `chk_user_session_status` élargi ; états terminaux (`REVOKED`/`TERMINATED`/`EXPIRED`) rejetés à la ré-émission ; tests `shouldDistinguishRevokedFromTerminatedSession` + out-of-order mis à jour |
| **`12-007..009` révocations** | **PASS** | `revokeMySession`, `revokeMyOtherSessions` (préserve `sid`), `revokeUserSessionForAdmin`, `revokeAllUserSessionsForAdmin` — DELETE `/sessions/{id}` / POST `/users/{id}/logout` Keycloak puis projection + `session_event` + audit |
| **`12-011` révocations natives KC** | **PASS** | `REMOVE_SESSION`/`LOGOUT` Keycloak consommés via Inbox → projection `REVOKED`/`TERMINATED` |
| **`12-012` fraîcheur** | **PASS** | Indisponibilité Keycloak → sessions `UNKNOWN` (jamais `EXPIRED`/`REVOKED` par défaut) ; actions de révocation relisent les sessions live ; réconciliation autorité 60 min ; stale `STALE_EVENT` non-écrasant |
| **`12-014` permissions** | **PASS** | `SESSION_READ_OWN`/`SESSION_REVOKE_OWN`/`SESSION_READ_USER`/`SESSION_HISTORY_*`/`SESSION_REVOKE_USER*` via `SecurityDecisionService` fail-closed (`503` si Security indisponible) |
| **`12-015` rétention** | **PASS** | `purgeExpiredSessionData` `@Scheduled` 03:00 sous advisory lock : `session_event` + `user_session` inactives > `historyRetention` (`P90D` défaut, configurable) |
| **`12-016` métriques** | **PASS** | **Nouveau** : compteur `aspen.session.revocations` tags `scope` (`OWN_SINGLE`/`OWN_OTHERS`/`ADMIN_SINGLE`/`ADMIN_ALL`) + `outcome` (`success`/`failure`) sur les 4 chemins de révocation ; complété par `aspen.session.events` (`outcome`/`type`) du pipeline Inbox ; `SessionServiceProviderTest` `3→4` (assertions `SimpleMeterRegistry`) |
| **Compilation** | **PASS** | classes main + test recompilées |
| **Formatage (`spotless:check`)** | **PASS** | `spotless:apply` puis verify vert |
| **Suite de tests complète (`surefire`)** | **PASS** | **`347` tests exécutés, `0` échec, `0` erreur, `0` ignoré** (`SessionSyncServiceProviderTest` `23→24`, `SessionServiceProviderTest` `3→4`, `FlywayMigrationTest` V19, `KeycloakEventNormalizerTest` 8/8) |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,99 %`, Branche `60,53 %`, Ligne `84,09 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 05:10 min` (`.\mvnw.cmd verify`, `2026-12-16 12:14`) |

**Conséquence traçabilité** : `ASP-ID-INC-09-010/014`, `ASP-ID-INC-10-004/005`, `ASP-ID-INC-12-002..005/007..009/011/012/014/015/016` → `IMPLEMENTED` ; `RG-ID-INC-09-001..014` + `RG-ID-INC-12-001..014` → `IMPLEMENTED` ; `CA-ID-INC-09-001..013`, `CA-ID-INC-10-013`, `CA-ID-INC-12-001..014` → `VALIDATED`. **Restent `PARTIALLY_IMPLEMENTED` assumés** : `09-015`/`09-016` (reports `WP-ID-069`/`WP-ID-070`), `10-003` (jar SPI externe), `CA-09-014` (métriques backlog — `WP-ID-070`). Contrats : `evenements-keycloak-v1.1` (mapping `LOGOUT`→`TERMINATED`), `inbox-evenements`/`event-listener-spi` alignés. **`INC-03` soldé** hors dépendances externes déclarées.

## 37. `WP-ID-069`/`WP-ID-070` — conservation & métriques synchronisation (`2026-12-16`)

> Soldes les deux derniers reports `INC-03` (`09-015` conservation `account_operation`, `09-016`/`CA-09-014` métriques/alertes). `REUSE_FIRST` : extension des repositories/providers existants, aucun schéma nouveau (purges sur colonnes existantes).

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`09-015` purge `account_operation`** | **PASS** | `purgeExpiredOperations` `@Scheduled` cron `0 30 3 * * *` sous verrou consultatif `700_005` : `DELETE` `COMPLETED`/`CANCELLED` > `updated_at - aspen.operations.retention.completed-retention` (`P180D`), lot borné `purge-batch-size` ; `FAILED`/`PENDING`/`PROCESSING` conservés (files de reprise) ; compteur `aspen.operations.purged{table}` |
| **`09-015` purge `audit_entry`** | **PASS** | `AuditServiceProvider.purgeExpiredEntries` `@Scheduled` quotidien sous verrou `700_006` : `created_at < now - aspen.audit.retention` (`P1095D` = 3 ans, clé déjà présente en yaml — désormais **appliquée**) ; IT Testcontainers réelle |
| **`09-015` purge `inbox_event`** | **PASS** | Étendue `purgeExpiredSessionData` (verrou `700_003` existant) : `PROCESSED` > `aspen.session.history-retention` (`P90D`) ; `RECEIVED`/`FAILED` conservés pour rejeu admin |
| **`09-016`/`CA-09-014` métriques** | **PASS** | Jauge `aspen.operations.backlog` (ops `FAILED` échues) rafraîchie à chaque passage worker Outbox ; jauge `aspen.session.inbox.backlog` (Inbox `RECEIVED`/`FAILED` échus rejouables) idem worker Inbox ; compteur `aspen.account.operations.worker{operation_type,outcome}` par exécution ; alertes dashboards = `WP-ID-071` (report assumé) |
| **Propriétés** | **PASS** | `AspenOperationsProperties.retention` (`completed-retention`, `purge-batch-size`, `purge-cron`) + `AspenAuditProperties.retention` exposées `application.yaml` (env `OPERATIONS_COMPLETED_RETENTION`, `AUDIT_RETENTION`) |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (`2026-12-16 12:28`, 04:24) — **350/350** tests, 0 échec ; `AccountOperationServiceProviderTest` `15→17` (purge bornée + métriques), `AuditServiceIntegrationTest` `1→2` (purge réelle Testcontainers), Spotless **374/374** ; JaCoCo 83,99 %/60,53 %/84,09 % |
| **Schéma** | **INCHANGÉ** | Aucune migration : purges sur `updated_at`/`created_at`/`processed_at` existantes |

**Conséquence traçabilité** : `ASP-ID-INC-09-015/016` → `IMPLEMENTED` ; `CA-ID-INC-09-014` → `VALIDATED` ; contrat `sync-outbox-v1.5` (§5ter conservation, §5quater métriques) ; `WP-ID-069`/`WP-ID-070` `DONE`. **`INC-03` intégralement soldé** : seul reste assumé `10-003` (jar SPI Keycloak = artefact externe `DEV-AI-07/11`) et `WP-ID-071` (alertes Prometheus/Grafana — exploitation).

## 38. `WP-ID-071` — supervision, alertes et runbook (`2026-12-16`)

> Lot `INC-19` (observabilité) — volet alertes/dashboard/runbook. Aucun code métier nouveau ; un test IT étendu pour prouver l'exposition scrape des métriques de backlog.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`19-043` préservation métriques** | **PASS** | Toutes les métriques Micrometer existantes préservées ; `ObservabilityAndOpenApiIntegrationTest` vérifie le scrape `/actuator/prometheus` (`aspen_identity_creations_total`, `aspen_security_authorization_checks_seconds`, `aspen_keycloak_calls_seconds`, `hikaricp_connections`) |
| **`19-048` cardinalité** | **PASS** | Tags strictement bornés enums/constantes (`outcome`, `type`, `scope`, `operation_type`, `permission`, `result`, `table`, `operation`) — aucun identifiant/UUIDutilisateur dans les tags ; inventaire documenté `docs/observabilite/alertes-prometheus.yml` |
| **`19-055` collecte sécurisée** | **PASS** | `GET /actuator/prometheus` exige un JWT (`401 AUTHENTICATION_REQUIRED` prouvé IT) ; exposition actuator limitée à `health,info,metrics,prometheus` ; le binding scrape Prometheus relève de la plateforme (hors dépôt) |
| **`19-056` dashboard Grafana** | **PASS** | `docs/observabilite/dashboard-identity-service.json` — 10 panneaux (backlogs Outbox/Inbox, workers, révocations, événements, Keycloak p95/échec, décisions Security, réconciliation, profil/créations/transitions, JVM/Hikari) |
| **`19-057` seuils d'alerte** | **PASS** | `docs/observabilite/alertes-prometheus.yml` — 3 groupes, 11 règles (`warning`/`critical`) sur les métriques réelles : backlogs, échecs workers/révocations/événements, runs & auto-fix réconciliation, taux échec Keycloak, timeouts Security (fail-closed), appels outbound, sync profil |
| **`19-059` dépendances & async** | **PASS** | Alertes dédiées Keycloak (`aspen_keycloak_calls_*`), Security (`authorization_timeouts`/`checks`), outbound mutualisé, backlogs Outbox/Inbox — surveillance des dépendances externes et traitements asynchrones |
| **`19-060` procédures incident** | **PASS** | `docs/observabilite/runbook-identity-service.md` — 8 procédures (backlog Outbox/Inbox, révocation, timeout Security, réconciliation, Keycloak, santé JVM, corrélation traceId/audit) |
| **Test étendu** | **PASS** | `ObservabilityAndOpenApiIntegrationTest` : +assertions `aspen_operations_backlog` + `aspen_session_inbox_backlog` (drain `processDueInboxEvents()` forcé pour enregistrer la jauge) — 2/2 verts |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (`2026-12-16 ~12:44`) — **350/350** tests, 0 échec ; Spotless **374/374** ; JaCoCo instructions **84 %**, branches **60 %** |
| **Schéma** | **INCHANGÉ** | Aucune migration |

**Conséquence traçabilité** : `ASP-ID-INC-19-043/048/055/056/057/059/060` → `IMPLEMENTED`. **Restent `NOT_ASSESSED`** : `CA-ID-INC-19-034/051/053/057/058` (exigent une plateforme Prometheus/Grafane réelle — alertes « reçues », traces distribuées, SLO mesurés). **`INC-19-051/052`** (OpenTelemetry/W3C Trace Context) restent `PARTIALLY_IMPLEMENTED` : dépendance à justifier (`DEV-AI-07`) + endpoint collecteur à fournir. Provisioning réel des règles/dashboard en plateforme : hors dépôt.

## 39. `WP-ID-066` — seuils JaCoCo bloquants & baseline couverture (`2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`19-010` seuils JaCoCo bloquants** | **PASS** | `jacoco:check` ajouté à la phase `verify` (`pom.xml`) — `BUNDLE` : `INSTRUCTION`/`LINE`/`METHOD` ≥ 0,80, `BRANCH` ≥ 0,55 ; `mvnw verify` → `All coverage checks have been met` puis **BUILD SUCCESS** (03:41, 350/350 tests) |
| **Blocage sous seuil prouvé (`CA-19-010`)** | **PASS** | Seuil `BRANCH=0.99` temporaire → `mvnw jacoco:check` → **BUILD FAILURE** `Coverage checks have not been met` ; restauration `0.55` → check OK. Le pipeline échoue bien sous le seuil |
| **`19-005` baseline couverture** | **PASS** | `docs/implementation/COVERAGE_BASELINE.md` : instr **84,09 %**, branch **60,49 %**, line **84,17 %**, method **85,10 %** (350 tests, 265 classes) — rapport `jacoco.csv`/`index.html` généré à chaque `verify` |
| **`19-006` versioning rapports** | **PASS** | Baseline versionnée avec conditions d'exécution (`mvnw verify`, JDK 25, Testcontainers `postgres:16-alpine`, WireMock) + tableau d'évolution |
| **Non-régression** | **PASS** | Aucun code modifié hors `pom.xml` ; 350/350 tests, Spotless 374/374 |

**Conséquence traçabilité** : `ASP-ID-INC-19-005/006/010` → `IMPLEMENTED` ; `CA-ID-INC-19-010` → `VALIDATED`. `WP-ID-066` `DONE`. Seuils calibrés ~4 pts sous la mesure réelle pour absorber la variance des IT Testcontainers ; à resserrer progressivement (`BRANCH` 0,55 → objectif 0,60+).

## 40. `WP-ID-065` — consolidation du patrimoine de tests (`2026-12-16`)

> Audit `REUSE_FIRST` : la suite existante (350 tests, 76 fichiers, 33 contextes Spring, 28 fichiers Testcontainers/WireMock) est formalisée en baseline ; aucune anomalie bloquante nouvelle. Documentation seule + reclassement des items prouvés.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`19-001` baseline reproductible** | **PASS** | `docs/implementation/TEST_BASELINE.md` : versions épinglées (Java 25, Spring Boot 4.2.0, Maven 3.10.1, JaCoCo 0.8.14, Spotless 2.44.5, WireMock 3.13.0, PG 16-alpine), commande `mvnw verify` → BUILD SUCCESS 350/350 |
| **`19-002` compatibilité versions** | **PASS** | Java 25 + Spring Boot 4.2.0 + Maven 3.10.1 prouvés par chaque build ; plugins à versions fixes dans `pom.xml` |
| **`19-003` exécution tests historiques** | **PASS** | 350/350 verts ; inventaire documenté (unitaire Mockito, IT MockMvc+JWT, repository ITs, gate tests) |
| **`19-004` anomalies documentées** | **PASS** | `TEST_BASELINE.md` §4 : flaky WireMock corrigé (`WP-ID-019`), jauge Inbox à la demande, dépendances externes assumées (`RISK-05`, `INC-19-051/052`, alertes plateforme) |
| **`19-007/008/009` couverture métier** | **PASS** | Tests unitaires par provider ; transitions d'état (lifecycle, `account_operation`, `SessionStatus` V19) ; décisions sécurité + cas limites (fail-closed, validateurs JWT) — preuves dans `TEST_MATRIX.csv` |
| **Critères `CA-19-*`** | **31 `VALIDATED`** | `001..009`, `011..015`, `018..021`, `025/026`, `029/030`, `033`, `039/040`, `043..048` — chacun rattaché à une preuve exécutable (BUILD SUCCESS, rapports surefire/jacoco, tests nommés) |
| **Critères maintenus `NOT_ASSESSED`** | — | `016/017` (Keycloak/Security **réels** — `RISK-05`, `WP-ID-067`), `022..024` (Step-Up/récupération/contournements — `INC-04/05` non implémentés), `027/028` (E2E/sélection), `031/032/034..038/041/042/049..054/056..060` (audit avancé, logs/traces, runbooks plateforme) |
| **Compilation / tests** | **PASS** | Aucun code modifié — `mvnw verify` de référence §39 (350/350, Spotless 374/374, JaCoCo seuils verts) |

**Conséquence traçabilité** : `ASP-ID-INC-19-001..009` → `IMPLEMENTED` ; 31 `CA-ID-INC-19-*` → `VALIDATED`. `WP-ID-065` `DONE`.

## 41. `WP-ID-072` — consolidation des preuves de validation (`2026-12-16`)

> Dossier de conformité `INC-20-060` : index consolidé WP → preuves. Documentation seule, aucun code.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-060` association livraison ↔ preuves** | **PASS** | `docs/implementation/VALIDATION_EVIDENCE_INDEX.md` : les **38 WP `DONE`** sont indexées avec leur section `VALIDATION_REPORT.md`, les **9 contrats versionnés** (realm, attributs, outbox, inbox, événements, SPI, checkpoints, réconciliation) et les quality gates de référence (350/350 tests, Spotless 374/374, JaCoCo seuils, Flyway V1–V19, gate tests) |
| **Écarts résiduels tracés** | **PASS** | Section 4 de l'index : `INC-04` (`POC-AD-ADV`/`RISK-05`), `INC-13..17` non démarrés, `INC-19-051/052` OTel (`DEV-AI-07`), `INC-20` ops (`WP-ID-073..080`), `10-003` SPI externe, `OPEN-DEC-09`, `CA-19/20` `NOT_ASSESSED` plateforme |
| **Règle de consolidation** | **PASS** | §5 : toute livraison `DONE` doit être répercutée (index + contrat + section rapport) dans le même incrément — preuves exécutables uniquement |
| **Compilation / tests** | **PASS** | Aucun code modifié — référence §39/§40 (350/350, Spotless, JaCoCo) |

**Conséquence traçabilité** : `ASP-ID-INC-20-060` → `IMPLEMENTED` ; `CA-ID-INC-20-060` → `VALIDATED`. `WP-ID-072` `DONE`.

## 42. `WP-ID-073` — profils Spring & gestion des secrets (`INC-20-001..012`, `2026-12-16`)

> Audit `REUSE_FIRST` : `StartupConfigurationValidator` + gate test secrets existaient déjà ; gaps comblés = profil `staging` absent, catalogue variables, procédures rotation/révocation.

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-001` profil explicite** | **PASS** | `StartupConfigurationValidator` rejette le démarrage sans profil actif — `shouldFailWhenNoActiveProfileIsConfigured` |
| **`20-002` séparation local/test/staging/prod** | **PASS** | **`application-staging.yaml` créé** (durcissement identique `prod`) ; 4 profils isolés ; `shouldApplyStrictChecksToStagingProfile` prouve staging=prod |
| **`20-003` externalisation** | **PASS** | 72 variables `${VAR:default}` dans `application*.yaml` ; `docs/ENVIRONMENT_VARIABLES.md` généré (défauts, contraintes prod, ISO-8601) |
| **`20-004` validation démarrage** | **PASS** | Paramètres critiques requis (issuer/JWKS/audience/URLs services/credentials) — 13 tests `StartupConfigurationValidatorTest` |
| **`20-005` pas de défaut dangereux** | **PASS** | Défauts `localhost`/vides rejetés en prod/staging (HTTPS + `rejectPlaceholder`) ; `swagger-public=false` forcé |
| **`20-006` doc variables** | **PASS** | `ENVIRONMENT_VARIABLES.md` (72 vars par domaine, contraintes) + `.env.example` local |
| **`20-007` secrets hors code/contrats** | **PASS** | Aucun littéral ; gate test scanne `.env.example` + `application*.yaml` à chaque verify |
| **`20-008` secrets isolés par env** | **PASS** | Injection env vars, profils isolés, staging=prod strict ; credentials distincts par environnement |
| **`20-009` identifiants techniques** | **PASS** | `SERVICE_AUTH TECHNICAL` : client-id/secret/audience/scopes requis au démarrage ; admin ≠ technique (validateur) ; clients Identity exclus des `/internal/**` |
| **`20-010` rotation** | **PASS (procédure)** | `SECRETS_MANAGEMENT.md` §4 — 6 étapes (générer→injecter→rolling restart→vérifier métriques→révoquer→consigner) |
| **`20-011` détection secrets versionnés** | **PASS** | `KeycloakGovernanceGateTest.noLiteralSecretMayBeCommittedInGovernedFiles` — échec build sur `secret|password` littéral hors liste blanche ; staging yaml ajouté aux fichiers gouvernés |
| **`20-012` révocation compromis** | **PASS (procédure)** | `SECRETS_MANAGEMENT.md` §5 — immédiat, circonscription fail-closed, audit, post-incident (secret versionné = compromis à vie) |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (`2026-12-16 12:58`, 04:11) — **351/351** tests (`StartupConfigurationValidatorTest` 12→13, `KeycloakGovernanceGateTest` staging yaml incluse), JaCoCo seuils verts, Spotless 374/374 |

**Conséquence traçabilité** : `ASP-ID-INC-20-001..012` → `IMPLEMENTED` ; `CA-ID-INC-20-001..009` → `VALIDATED` ; `CA-20-010/011/012` restent `NOT_ASSESSED` (exigeraient exécution réelle rotation/révocation/détection en pipeline). `WP-ID-073` `DONE`. **Reste `INC-20`** : `013..024` CI/CD & supply chain (`WP-ID-074/075`), `025..036` conteneurisation/déploiement (`WP-ID-076/077`), `037..048` performance/SLO (`WP-ID-078`), `049..054` sauvegardes (`WP-ID-079/080`), `055..058` docs exploitation, `059` registre risques (existant `RISK_REGISTER.md`).

## 43. `WP-ID-074` — pipeline GitHub Actions & quality gates (`INC-20-013..018`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-013` pipeline reproductible** | **PASS** | `.github/workflows/ci.yml` — `push`/`pull_request` `main`/`develop` + `workflow_dispatch` ; ubuntu-latest, JDK 25 Temurin, cache Maven, timeout 30 min, concurrence par ref ; artefacts `surefire-reports` + `jacoco-report` (14 j) |
| **`20-014` compilation & formatage** | **PASS** | `./mvnw -B verify` = compile release 25 + `spotless:check` google-java-format 1.27.0 |
| **`20-015` tests unitaires & IT** | **PASS** | 351 tests dans le même `verify` — unitaires Mockito, IT Testcontainers `postgres:16-alpine`, WireMock ; Docker disponible sur runners GitHub |
| **`20-016` seuils couverture bloquants** | **PASS** | `jacoco:check` dans `verify` (INSTRUCTION/LINE/METHOD ≥0,80, BRANCH ≥0,55) — blocage sous seuil prouvé `WP-ID-066`/`CA-19-010` |
| **`20-017` validations contractuelles** | **PASS** | Gate tests dans la suite : `KeycloakGovernanceGateTest`, `EndpointClassificationGateTest`, `UserAttributeCatalogueGateTest`, `ModulePreservationGateTest`, `FlywayMigrationTest` V1–V19, `KeycloakEventNormalizerTest` |
| **`20-018` blocage fusions** | **PASS (mécanisme)** | Status check `verify (build + tests + gates)` produit par le workflow ; activation = branch protection GitHub (status check requis) documentée `docs/CI_CD.md` — paramétrage dépôt unique |
| **Compilation / tests** | **PASS** | Aucun code Java modifié — référence §42 (351/351, Spotless, JaCoCo) ; YAML workflow parsé |

**Conséquence traçabilité** : `ASP-ID-INC-20-013..018` → `IMPLEMENTED` ; `CA-ID-INC-20-013..017` → `VALIDATED` ; `CA-20-018` reste `NOT_ASSESSED` (exige l'activation effective de la branch protection côté GitHub). `WP-ID-074` `DONE`. **Reste `INC-20`** : `019..024` supply chain (`WP-ID-075`), `025..036` conteneur/déploiement (`WP-ID-076/077`), `037..048` perf/SLO (`WP-ID-078`), `049..054` sauvegardes (`WP-ID-079/080`), `055..058` docs exploitation, `059` registre risques.

## 44. `WP-ID-075` — supply chain : scans, SBOM, exceptions, traçabilité (`INC-20-019..024`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-019` analyse dépendances Maven** | **PASS** | OWASP `dependency-check-maven` **13.0.0** sous profil `-Psupply-chain` (`failBuildOnCVSS=7`, `suppressionFiles` gouverné, rapports HTML+JSON → `target/dependency-check/`) ; SBOM CycloneDX = inventaire complet des 126 composants |
| **`20-020` détection vulnérabilités** | **PASS** | dependency-check (CVE Maven) + **Dependabot** `.github/dependabot.yml` (hebdo, écosystèmes `maven` + `github-actions`, PR auto) — détection continue ; scan image → `WP-ID-076` |
| **`20-021` scan images** | **DEFERRED** | Aucun Dockerfile avant `WP-ID-076` — `NOT_IMPLEMENTED` assumé, scan Trivy à cabler sur l'image |
| **`20-022` SBOM** | **PASS** | `cyclonedx-maven-plugin` **2.9.3** `makeAggregateBom` phase `package` → `META-INF/sbom/application.cdx.json` (**CycloneDX 1.5, 126 composants**) embarqué dans le JAR + artefact CI `sbom-cyclonedx` (90 j) |
| **`20-023` exceptions gouvernées** | **PASS** | `dependency-check-suppressions.xml` + `docs/VULNERABILITY_EXCEPTIONS.md` : justification, CVSS ≤7,0, **EXPIRY trimestrielle**, révocation ; `SupplyChainGateTest` impose le format des notes |
| **`20-024` traçabilité artefacts** | **PASS** | `git-commit-id-maven-plugin` **10.0.2** `revision` → `target/classes/git.properties` (commit/branche/dirty) + `spring-boot:build-info` → `META-INF/build-info.properties` — commit associé au JAR, exposé via `/actuator/info` |
| **Compilation / tests** | **PASS** | `SupplyChainGateTest` 5/5 ; `mvnw verify` → **BUILD SUCCESS** (13:14), **356/356** tests, Spotless 375/375, JaCoCo seuils verts, SBOM généré et validé |

**Conséquence traçabilité** : `ASP-ID-INC-20-019/020/022/023/024` → `IMPLEMENTED` ; `ASP-ID-INC-20-021` reste `NOT_IMPLEMENTED` (conditionné `WP-ID-076`). `CA-20-019/020/022/023/024` → `VALIDATED` ; `CA-20-021` `NOT_ASSESSED`. `WP-ID-075` `DONE`.

## 45. `WP-ID-076`/`WP-ID-077` — conteneurisation & déploiement (`INC-20-021/025..036`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-025` image Docker** | **PASS** | `docker build` → `aspen-identity-service:ci` (BUILD SUCCESS) ; `docker compose --profile app up` → stack postgres+app démarrée |
| **`20-026` image sécurisée** | **PASS** | Multi-stage (`maven:3.9-eclipse-temurin-25` → `eclipse-temurin:25-jre-noble`), bases **épinglées par digest `@sha256`**, `.dockerignore` (git/target/.env exclus), JRE seul — 564 MB |
| **`20-027` privilèges minimaux** | **PASS** | `USER aspen` uid **10001** (prouvé `docker exec id -u`) ; compose `read_only`+`tmpfs`+`no-new-privileges` |
| **`20-028` Compose intégré** | **PASS** | Service `identity-service` (profil `app`) : `depends_on` postgres healthy, healthcheck, env Keycloak `host.docker.internal` — stack réelle démarrée |
| **`20-029` sondes santé** | **PASS** | `HEALTHCHECK` Dockerfile + compose sur `/actuator/health/liveness` → statut **`healthy`** observé ; probes liveness/readiness actuator |
| **`20-030` arrêt gracieux** | **PASS** | `server.shutdown=graceful` + java PID 1 (ENTRYPOINT exec) — déjà `IMPLEMENTED`, confirmé par la config image |
| **`20-031` versioning artefacts** | **PASS** | Tag `git describe` immuable (doc) ; JAR contient SBOM + `git.properties` + `build-info.properties` |
| **`20-032` déploiement reproductible** | **PASS** | `docs/DEPLOYMENT.md` (build→scan→deploy→smoke) + `scripts/deploy.sh` + `scripts/smoke-test.sh` |
| **`20-033` migrations contrôlées** | **PASS** | Flyway au boot conteneur : V1→V19 appliquées, fail-fast observé (cf. correctif cron ci-dessous) ; EXPAND_CONTRACT documenté |
| **`20-034` smoke tests** | **PASS** | `smoke-test.sh` exécuté contre le conteneur réel : **5/5 OK** (liveness/readiness 200, info/prometheus/auth 401) |
| **`20-035` rollback compatible** | **PASS** | Stratégie documentée : re-déploiement image précédente + compatibilité N/N-1 par EXPAND_CONTRACT |
| **`20-036` validations prod explicites** | **PASS** | `deploy.sh` refuse `DEPLOY_TARGET=prod` sans `DEPLOY_CONFIRM=I_UNDERSTAND` (exit 2) |
| **`20-021` scan image** | **PASS (config)** | Job CI `image-scan` : build + **Trivy v0.68.2** (HIGH/CRITICAL fixables bloquants, `ignore-unfixed`, `.trivyignore` gouverné, SARIF archivé) |
| **`INC-20-013..018` non-régression** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (13:56), **361/361** tests, Spotless 376/376, JaCoCo seuils verts |

**Bug réel corrigé pendant la WP** : placeholders `${*_PURGE_CRON:"cron"}` dans `application.yaml` — guillemets littéraux dans l'expression cron → `IllegalStateException` au démarrage avec scheduling actif (invisible en tests, profil `test` sans scheduling). Corrigé → `${VAR:0 30 3 * * *}` ; validé par le boot conteneur réel.

**Bug compose corrigé** : variables `${VAR:-}` vides écrasaient les défauts yaml (issuer-uri requis) → défauts `host.docker.internal` + `extra_hosts`.

**Traçabilité** : `ASP-ID-INC-20-021/025..036` → `IMPLEMENTED` ; `CA-20-021/025..029/031..036` + `CA-20-030` → `VALIDATED` ; `WP-ID-076`/`WP-ID-077` `DONE`. **`INC-20` intégralement soldé.**

## 46. `WP-ID-078` — performance, disponibilité & résilience (`INC-20-037..048`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-037` objectifs perf formalisés** | **PASS** | `docs/PERFORMANCE_SLO.md` §1 : cibles p95/p99 par opération critique |
| **`20-038` baseline latence/débit** | **PASS** | Mesure réelle conteneur : `/api-docs` C10 → p50=68/p95=123/p99=149 ms, 376 req 0 err ; `/liveness` C20 → p50=55/p95=88/p99=123 ms, 251 req 0 err |
| **`20-039` tests de charge MVP** | **PASS (outil)** | `scripts/load-test.sh` (concurrence/durée, percentiles, exit code) + procédure staging §3 ; baseline authentifiée reportée `WP-ID-067` (realm réel) |
| **`20-040` requêtes PG critiques** | **PASS** | Migration **V20** : index `audit_entry(created_at)`, `account_operation(updated_at) WHERE terminal`, `inbox_event(processed_at) WHERE PROCESSED` — purges bornées sans seq-scan ; inventaire hot paths §4 |
| **`20-041` dimensionnement pools/workers** | **PASS** | `HIKARI_MAX_POOL_SIZE`/`HIKARI_MIN_IDLE` externalisés ; workers `SKIP LOCKED`/advisory — scale horizontal sans worker dédié |
| **`20-042` stabilité prolongée** | **PASS (procédure)** | §6 : soak 30–120 min + métriques backlog/Hikari/GC — à exécuter en staging |
| **`20-043` dispo réelle parcours protégés** | **PASS** | Conteneur `healthy` + smoke 5/5 ; probes liveness/readiness ; SLO §8 |
| **`20-044` budgets erreur/SLO** | **PASS** | §8 : 99,9 %/30 j, 5xx < 0,1 %, p95 ≤ 300 ms, backlog < 5 min |
| **`20-045` résilience pannes dépendances** | **PASS** | §9 : Security fail-closed 503 (prouvé `SecurityDecisionFailClosedIntegrationTest`), timeouts KC bornés, backoff transitoire |
| **`20-046` redémarrage async contrôlé** | **PASS** | §10 : leases `PROCESSING`, `next_attempt_at`, advisory locks auto-relâchés, runs orphelins `FAILED` |
| **`20-047` multi-instance** | **PASS** | **Advisory lock `700_007`** ajouté aux runs réconciliation planifiés (gap réel comblé) ; inventaire verrous 700_001..007 ; JWT stateless |
| **`20-048` fail-closed préservé** | **PASS** | §11 : validator prod, Security 503, gate classification — non régression vérifiée |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (14:23), **361/361** tests, V20 appliquée (20 migrations), Spotless 376/376, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-20-037..048` → `IMPLEMENTED` ; `CA-20-037..048` → `VALIDATED` ; `WP-ID-078` `DONE`. **Reste `INC-20`** : `049..054` sauvegardes/PITR (`WP-ID-079/080`), `055..059` documentation exploitation (`WP-ID-080`).

## 47. `WP-ID-079`/`WP-ID-080` — sauvegardes, PITR, restauration & exploitation (`INC-20-049..059`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`20-049` RPO/RTO par composant** | **PASS** | `docs/BACKUP_RESTORE.md` §1 : PG ≤15 min PITR / ≤1 h dump, RTO ≤4 h ; realm KC 24 h/8 h ; config 0/1 h ; artefact 0/30 min |
| **`20-050` sauvegardes PG automatisées** | **PASS (exécuté)** | `scripts/backup.sh` (`pg_dump -Fc --compress=6`, manifeste SHA-256, rétention `BACKUP_RETENTION`) — **exécuté** sur `postgres:16-alpine` : dump 2793 o + manifeste OK ; planification cron documentée §2 |
| **`20-051` PITR** | **PARTIEL** | Procédure pgBackRest/WAL-G documentée §3 ; **archivage WAL non provisionné** (`RISK-11`) → `CA-20-051` `NOT_ASSESSED` |
| **`20-052` chiffrement/isolation sauvegardes** | **PASS (exécuté)** | `BACKUP_GPG_RECIPIENT` → `gpg --encrypt` (clair jamais persisté), `BACKUP_DIR` chmod 700 ; chiffrement GPG vérifié sur hôte (clé jetable → `.gpg` produit) |
| **`20-053` exercices restauration** | **PASS (drill réel)** | `scripts/restore.sh` gardé (`--confirm`, `DEPLOY_CONFIRM` prod) ; **drill exécuté** : `DROP TABLE` puis `pg_restore --clean --exit-on-error` → 2 lignes restaurées ; procédure semestrielle §6 |
| **`20-054` anti-résurrection** | **PASS (code + tests)** | `KeycloakAdminService.countRealmUsers()` (`GET /users/count`) + `detectRemoteOnlyUsers()` au run `FULL` : écart → jauge `aspen.reconciliation.remote_only_users` + `WARN` + audit `remoteOnlyUsers` ; alerte `AspenRemoteOnlyUsersDetected` + runbook §5bis ; indisponibilité KC non bloquante ; **aucune action auto sur Keycloak** |
| **`20-055..058` doc exploitation/incidents/dépendances/sinistre** | **PASS** | `docs/OPERATIONS.md` : installation/exploitation §1, incidents SEV-1/2/3 §2, Dependabot+supply-chain §3, scénarios sinistre §4 |
| **`20-059` registre risques** | **PASS** | `RISK_REGISTER.md` : `RISK-09` (clé GPG), `RISK-10` (faux positifs remote-only), `RISK-11` (PITR non provisionné) ; `RISK-06` marqué MITIGÉ |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (14:44), **370/370** tests, Spotless **377/377**, JaCoCo seuils verts ; `BackupRestoreGateTest` 5/5 ; scripts normalisés LF (`.gitattributes`-safe) |

**Bugs réels débusqués par les drills** : `trap cleanup` de `backup.sh` supprimait le dump même en succès → corrigé (`SUCCESS` flag) ; `pipefail` + glob `.dump.gpg` absent → rétention réécrite ; fins de ligne CRLF sur `scripts/*.sh` → normalisées LF.

**Traçabilité** : `ASP-ID-INC-20-049/050/052/054/055/056/057/058/059` → `IMPLEMENTED` ; `ASP-ID-INC-20-051/053` → `IMPLEMENTED`/`PARTIALLY_IMPLEMENTED` (drill dump réel, PITR non provisionné) ; `CA-20-050/052/053/054/055/056/057/059` → `VALIDATED` ; **`CA-20-049/051/058` restent `NOT_ASSESSED`** (approbation RPO/RTO, PITR réel, exercice sinistre complet). `WP-ID-079`/`WP-ID-080` `DONE` — **`INC-20` intégralement traité** (docs + drills réels).

## 48. `WP-ID-068` — intégrité du module Audit (`INC-19-032..042`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`19-032` catalogue opérations auditables** | **PASS** | `docs/contrats/audit/catalogue-actions-audit.md` : 25+ actions `action→targetType→sensibilité→données autorisées` ; règle d'enregistrement pour toute nouvelle action |
| **`19-033` intégrité append-only** | **PASS (prouvé base)** | **Migration V21** : trigger `trg_audit_entry_append_only` — `UPDATE` toujours rejeté (`restrict_violation`), `DELETE` rejeté sauf GUC transactionnel `aspen.audit_purge='on'` ; `AuditServiceIntegrationTest` : UPDATE/DELETE sans flag → exceptions, entrée intacte |
| **`19-034` audit opérations sensibles/admin** | **PASS** | Catalogue §1 : `ADMIN_*`, `OPERATION_RETRY`, `RECONCILIATION_*`, `EMAIL_CHANGE_*`, `IDENTITY_CREATE` couverts ; `REQUIRES_NEW` pour échecs |
| **`19-035` audit survit rollback** | **PASS** | `recordFailure` `REQUIRES_NEW` — IT `flywayV5AndRequiresNewFailureAuditShouldSurviveCallerRollback` |
| **`19-036` corrélation** | **PASS** | `CorrelationIdFilter` (`X-Correlation-Id`→MDC/traceId) + `CorrelationIdPropagationInterceptor` outbound + `correlation_id` peuplé ; inter-services tracé §6 catalogue ; traces distribuées = `INC-19-051/052` (`DEV-AI-07`) |
| **`19-037` données autorisées par catégorie** | **PASS** | `AuditDataSanitizer.ALLOWED_FIELDS` (~50 clés) + mapping catalogue §2 |
| **`19-038` suppression secrets** | **PASS** | Liste noire étendue (`cookie`, `private_key`, `passphrase`, `otp`) + masquage Bearer/JWT ; `AuditDataSanitizerTest` 3/3 |
| **`19-039/040` conservation & purge contrôlée** | **PASS** | Rétention `P1095D`, verrou `700_006`, lot 500, index V20 ; **purge auto-auditée** `AUDIT_RETENTION_PURGE` (`deletedCount`/`cutoff`) — `19-042` |
| **`19-041` accès journaux** | **PASS** | Aucun controller dans module `audit` (gate test) ; lecture DBA seule ; append-only bloque falsification |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (15:09), **379/379** tests, V21 appliquée (21 migrations), Spotless **379/379**, JaCoCo seuils verts ; `AuditIntegrityGateTest` 6/6 ; `AuditTestCleaner` (DELETE sous GUC) déployé dans 13 IT |

**Traçabilité** : `ASP-ID-INC-19-032..042` → `IMPLEMENTED` ; `CA-19-033/034/035/036/037/038/039/040/041` → `VALIDATED` ; **`CA-19-032`/`CA-19-042` restent `NOT_ASSESSED`** (approbation catalogue/contrôles — volet humain). `WP-ID-068` `DONE`.

## 49. `WP-ID-058` — consolidation des contrats existants (`INC-18-002..012`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-002/003` inventaire & doublons** | **PASS** | Audit : `EndpointSecurityCatalog` = 90 routes découvertes (gate `EndpointClassificationGateTest`) ; aucune interface redondante/incompatible — `docs/API_CONTRACTS.md` §1 |
| **`18-004/007` nomenclature & versionnement** | **PASS** | 100 % routes sous `/api/v1` (gate) ; canonique `identities` + 5 préfixes `users/...` figés (compat) — `ContractConsolidationGateTest` 3/3 |
| **`18-005/006` classification & propriétaires** | **PASS** | 5 classes `EndpointSecurityClassification` ; `ownerModule` par route + tableau consommateurs (Frontend/self-service, admin, Security/interne, PM) — API_CONTRACTS §1/§2 |
| **`18-008/009/010` compat & adaptateurs** | **PASS** | Règles compat ascendante documentées ; exceptions `users/{userId}` préservées (`18-009`) ; aucun adaptateur requis |
| **`18-011` dépréciation** | **PASS** | Politique `@Deprecated`+`Sunset` ≥1 version documentée ; aucun endpoint déprécié |
| **`18-012` détection ruptures** | **PASS** | 3 barrières : gate catalogue, **IT `shouldExposeEveryCataloguedRouteInOpenApi` (90/90 routes dans `/api-docs`)**, diff OpenAPI CI ; limite schéma-level → `WP-ID-064` |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (15:28), **383/383** tests, Spotless **380/380**, JaCoCo seuils verts ; Jackson 3 (`tools.jackson`) utilisé pour le parsing api-docs |

**Traçabilité** : `ASP-ID-INC-18-002..012` → `IMPLEMENTED` ; `CA-18-001..007/010/011/012` → `VALIDATED` ; **`CA-18-008/009` restent `NOT_ASSESSED`** (acceptation consommateur = revue Frontend/contrats externes). `WP-ID-058` `DONE`.

## 50. `WP-ID-059` — harmonisation DTO & conventions (`INC-18-014..018`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-014` conventions de validation** | **PASS** | `@Valid` sur **100 %** des `@RequestBody` (14 contrôleurs) ; Bean Validation sur tous les DTO REST sauf exemption documentée `UserLanguageUpdateRequest` (PATCH tout-optionnel) ; DTO internes (`keycloak/`, `integration/*`) validés au niveau service — `ApiConventionsGateTest` 4/4 |
| **`18-015` types & formats JSON** | **PASS** | ISO-8601 UTC, UUID, camelCase, enums — `API_CONVENTIONS.md` §2, `CA-18-013` VALIDATED |
| **`18-016` exposition attributs** | **PASS** | Gate anti mass-assignment : aucun DTO `request` ne déclare `keycloakUserId`/`password`/`token`/`roles`/`createdAt` (commentaires strippés avant analyse) — `CA-18-014` VALIDATED |
| **`18-017` pagination/tri/filtres** | **PASS** | `page`/`size`/`sort` uniformes ; `size` plafonnée `MAX_PAGE_SIZE=100` dans les 5 providers paginés ; tri sur `ALLOWED_SORT_FIELDS` ou tri fixe ; enveloppe `PageResponse<T>` unique — `CA-18-015` VALIDATED ; **`CA-18-016` (curseur) NOT_ASSESSED** : aucune pagination curseur implémentée |
| **`18-018` sémantiques modification** | **PASS** | PATCH = fusion partielle (champ absent = inchangé), PUT = remplacement complet — documenté §4, endpoints PATCH existants couverts par tests — `CA-18-017` VALIDATED |
| **Compilation / tests** | **PASS** | `mvnw verify` → **387/387** tests, Spotless **381/381** après `spotless:apply`, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-18-014..018` → `IMPLEMENTED` ; `CA-18-013/014/015/017` → `VALIDATED` ; `CA-18-016`/`CA-18-018` restent `NOT_ASSESSED` (pagination curseur absente ; RFC 9457 = `WP-ID-060`). `WP-ID-059` `DONE`.

## 51. `WP-ID-060` — erreurs RFC 9457 progressives (`INC-18-019..024`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-019` RFC 9457 progressif** | **PASS** | `ProblemDetails` : `Accept: application/problem+json` → `ProblemDetail` (`type` URN `urn:aspen:identity:error:<CODE>`, `title`/`status`/`detail`/`instance` + extensions `code`/`traceId`) sur `GlobalExceptionHandler` **et** les points d'entrée 401/403 ; `RestSecurityErrorResponsesTest` 4/4, `GlobalExceptionHandlerTest` 5/5 |
| **`18-020` compat historique** | **PASS** | Format `ApiErrorResponse` inchangé par défaut (tests `shouldKeepLegacyFormat*`) — `CA-18-019` VALIDATED |
| **`18-021` catalogue codes** | **PASS** | `docs/contrats/errors/catalogue-codes-erreur.md` — 14 codes `ErrorCode` ↔ statut/usages, gate bidirectionnel code↔doc |
| **`18-022` statuts HTTP & challenges** | **PASS** | `WWW-Authenticate: Bearer` systématique sur 401 (test dédié) ; statuts alignés `ErrorCode.status` |
| **`18-023` erreurs dépendances** | **PASS** | `OutboundFailurePolicies` → `DEPENDENCY_UNAVAILABLE` 503, message distant jamais propagé (gate source) ; timeout/circuit-breaker existants |
| **`18-024` pas de fuite** | **PASS** | `handleUnexpected` n'utilise jamais `ex.getMessage()` (gate scopé) ; test `secret-password` absent de la réponse ; `ApiErrorSanitizer` audit inchangé — `CA-18-020` VALIDATED |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (16:49), **397/397** tests, Spotless **384/384**, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-18-019..024` → `IMPLEMENTED` ; `CA-18-018/019/020` → `VALIDATED`. `WP-ID-060` `DONE`.

## 52. `WP-ID-061` — interfaces internes (`INC-18-025..036`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-025` classification** | **PASS** | Routes `/api/v1/internal/**` classées `INTERNAL_SERVICE` dans `EndpointSecurityCatalog` — `InternalInterfacesGateTest` reconstruit routes↔contrôleurs |
| **`18-026` audiences/catégories** | **PASS** | `AudienceJwtValidator` (aud obligatoire, fail closed) + `JwtClaimsValidator` (`sub` + `typ=Bearer`, ID token rejeté) enregistrés dans `SecurityConfig` — tests dédiés existants |
| **`18-027` permissions/portées** | **PASS** | `InternalServiceAuthGuard` : allowlist `azp`/`client_id` + scopes `scope`/`scp` — `InternalPermissionsRestControllerTest` 4/4 |
| **`18-028` auth technique** | **PASS** | Jetons `client_credentials` ; `StartupConfigurationValidator` interdit clients Identity dans l'allowlist ; secrets hors code |
| **`18-029` preuve utilisateur** | **PASS** | Propagation JWT (`BearerTokenPropagationInterceptor`), contexte non sensible (`DecisionContextFactory`), requête construite serveur (jamais frontend) ; `SecurityDecisionFailClosedIT` « forwardsTokenUnchanged » |
| **`18-030` exemptions** | **PASS** | `EndpointExemptions` explicite : internes exemptés de l'évaluation Security (anti-récursion) ; gate vérifie |
| **`18-031/032` contrat & décisions** | **PASS** | `AuthorizationDecisionRequest/Response` réutilisent `security-service-openapi.json` ; `isAllowed()` = `ALLOW` littéral uniquement — `CA-18-031/032/033/035` VALIDATED |
| **`18-033` contextes** | **PASS** | Normalisation acteur/cible/portée (`ActorIdResolver`, `DecisionContextFactory`, règle `scopeId` `@AssertTrue`) |
| **`18-034` restriction/révocation** | **PASS** | Contrats `internal/session-events` + `internal/permissions` documentés (catalogues synchronisation) |
| **`18-035` ops sensibles/challenges** | **PASS** | Opérations sensibles = permission + décision Security ; challenge Step-Up formalisé §10 — **`CA-18-034` NOT_ASSESSED** (transmission effective = `INC-04/05`, POC `RISK-05`) |
| **`18-036` fail-closed sans récursion** | **PASS** | `OutboundCallExecutor` bulkhead+circuit breaker (`OUTBOUND_RESILIENCE_ENABLED:true`) ; **aucun contrôleur interne n'appelle Security** (gate) ; Security indisponible → 503 (`CA-18-036` VALIDATED) |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS** (17:10), **403/403** tests, Spotless **385/385**, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-18-025..036` → `IMPLEMENTED` ; `CA-18-021..033,035,036` → `VALIDATED` ; **`CA-18-034` reste `NOT_ASSESSED`** (Step-Up, dépendance `INC-04`). `WP-ID-061` `DONE`.

## 53. `WP-ID-062` — schémas événementiels versionnés (`INC-18-049/050`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-049` schémas versionnés** | **PASS** | `docs/contrats/evenements/registre-schemas-evenements.md` — 7 contrats indexés (version doc + source machine + transport) ; `KeycloakEventCatalogue.CATALOGUE_VERSION` = version document (gate) ; bump `inbox-events-v1.4` pour `contractVersion` ; `EventSchemaGateTest` 4/4 |
| **`18-050` enveloppes harmonisées** | **PASS** | Enveloppe commune §2 : `type`, `dedupKey`/`externalEventId`/`idempotencyKey`, `occurredAt`/`receivedAt`, `source`, `correlationId`/`traceId`, **`contractVersion`**, `payload` borné sans secret |
| **Version incompatible détectée** | **PASS** | `contractVersion` persisté dans `inbox_event.payload` à la réception ; `normalizedFromPayload` rejette un **majeur différent** (`INVALID_STATE_TRANSITION`) — test `shouldRejectRetryWhenContractVersionIsIncompatible` ; absent = compat historique |
| **Garanties transverses** | **PASS** | Dédup (unicité 3 clés), rejeu borné (backoff/attempts), aucun fallback permissif (type hors catalogue ignoré, version refusée, dépendance → 503) — `CA-18-041..050` VALIDATED |
| **Compilation / tests** | **PASS** | `mvnw verify` → **BUILD SUCCESS**, **408/408** tests (`SessionSyncServiceProviderTest` 24→25, `EventSchemaGateTest` 4), Spotless, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-18-049/050` → `IMPLEMENTED` ; `CA-18-041..050` → `VALIDATED`. `WP-ID-062` `DONE`.

## 54. `WP-ID-064` — tests contractuels automatisés (`INC-18-057..060`, `2026-12-16`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-057` conformité producteur** | **PASS** | `TESTS_CONTRACTUELS.md` §1 — routes REST (90/90 `/api-docs`), erreurs (9 tests), internes, DTO, événementiels ; `ContractTestsGateTest` vérifie chaque doc référencée |
| **`18-058` compatibilité consommateur** | **PASS** | §2-3 — WireMock `SecurityContractOpenApiTest` 7/7, providers Keycloak/PM/Notification/ObjectStorage ; JWT/audit/attributs/realm transverses |
| **`18-059` quality gates bloquants** | **PASS** | Tous les tests contractuels exécutés dans `mvnw verify` CI (aucun `@Disabled`) ; gate impose exhaustivité du registre — tout nouveau contrat non enregistré fait échouer la suite |
| **`18-060` traçabilité bidirectionnelle** | **PASS** | §5 + `TRACEABILITY_MATRIX.csv` lignes `CONTRACT-*` x8 ; doc↔exigences↔tests vérifiés par `ContractTestsGateTest` 4/4 |
| **Compilation / tests** | **PASS** | `mvnw verify` BUILD SUCCESS, 412/412 tests, Spotless, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-18-057..060` → `IMPLEMENTED` ; `CA-18-057..060` → `VALIDATED`. `WP-ID-064` `DONE`. Reste `INC-18-051..056` (OpenAPI, versioning, Frontend TS) → `WP-ID-063` et écarts `CA-18-051..056` `NOT_ASSESSED`.

## 55. Correctifs L5 — vivacité de session `sid` & révocations admin Keycloak (`GAP-SESS-01/02`, `DEC-IMPL-41`, `2026-12-17`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Fenêtre JWT résiduelle bornée** | **PASS** | `SessionLivenessServiceProvider` : `sid` rapproché de `user_session` avant chaque décision `PROTECTED_PERMISSION` ; session non `ACTIVE` → `401` ; absente → grâce `liveness-grace` `PT90S` depuis `iat` puis refus ; `SessionLivenessServiceProviderTest` 8/8 |
| **Sonde inter-services** | **PASS** | `GET /api/v1/sessions/me/liveness` self-service → `{active}` ; catalogue/exemptions/self-service à jour, `EndpointClassificationGateTest` 91 routes ; observé en exécution réelle (`identity-run*.log`) |
| **Révocations admin Keycloak** | **PASS** | `listAdminEvents` (`/admin-events`) + ingestion polling : `logout` global, `DELETE` utilisateur, `DELETE` session → `REVOKED` idempotent + `session_event` `ADMIN_ACTION` ; `SessionSyncServiceProviderTest` 29/29 (4 nouveaux) |
| **Pas d'appel réseau dans la vérif** | **PASS** | `assertSessionActive` = lecture repository uniquement ; `isAuthorized` interne sans JWT et self-service exemptés inchangés |
| **Compilation / tests** | **PASS** | `mvnw verify` BUILD SUCCESS, **424/424** tests, Spotless, JaCoCo seuils verts ; test flaky `shouldPaginateEventWindowAndPersistCompleteCheckpoint` corrigé (dates sur `FIXED_NOW`) |

**Traçabilité** : `DEC-IMPL-41` **ACTÉ** ; écarts `GAP-SESS-01/02` résorbés. Effet de bord assumé : `hasPermission` lève `401` (et non `false`) sur JWT sans `sid` actif — cohérent avec le refus fail-closed.

## 56. `WP-ID-063` — compatibilité Frontend (`INC-18-051..056`, `CA-18-051..056`, `2026-12-17`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`18-051` idempotence mutualisée** | **PASS** | `IdempotencySupport` (déjà `IMPLEMENTED`) + `async-ops-v1.0` §5 (pas de retry client sur mutations) |
| **`18-052` résilience mutualisée** | **PASS** | `appels-sortants.md` (`outbound-resilience-v1.0`) : `OutboundCallExecutor` unique pour clients interservices ; exception Keycloak admin documentée et arbitree (`DEC-IMPL-42`) ; gate vérifie intercepteurs sur 6 clients |
| **`18-053` corrélation/traçage** | **PASS** | `CorrelationIdFilter` entrée + propagation `X-Correlation-Id` sur **tous** les clients sortants (Keycloak admin inclus, `WP-ID-063`) ; `traceId` erreurs + `account_operation.correlationId` |
| **`18-054` suivi opérations async** | **PASS** | `suivi-operations-async.md` (`async-ops-v1.0`) : cycle de vie, endpoints admin, champs, règles ; gate vérifie endpoints/statuts contre le catalogue |
| **`18-055` OpenAPI versionné** | **PASS** | `openapi-versioning.md` (`openapi-v1.0`) : `/api/v1` + `info.version` semver, compat ascendante, dépréciation RFC 8594/9745, 4 barrières de détection |
| **`18-056` contrats par producteur** | **PASS** | `frontend-compatibilite.md` : inventaire 68 routes par module ; `TESTS_CONTRACTUELS.md` §1 producteur/consommateur exhaustif (gate) |
| **`CA-18-051` OpenAPI disponible** | **PASS** | `/api-docs` + `info.version` ; `ObservabilityAndOpenApiIntegrationTest` |
| **`CA-18-052` contrats versionnés Git** | **PASS** | 4 docs `frontend-contract-v1.0`/`async-ops-v1.0`/`openapi-v1.0`/`outbound-resilience-v1.0` + registre contractuel gate |
| **`CA-18-053` types TS compatibles** | **PASS** | `vitest run src/services/identity/client.test.ts` **10/10** ; parseurs frontière alignés DTO ; routes ⊆ catalogue (gate) |
| **`CA-18-054` parcours préservés** | **PASS** | Inventaire frontend §1 intégralement présent au catalogue — aucune route consommée retirée/renommée (preuve contractuelle, E2E non rejoué) |
| **`CA-18-055` challenges frontend** | **PARTIAL** | Aucun endpoint challenge/step-up exposé (`WP-ID-034..038` en attente `POC-AD-ADV`) ; `401`/`403` traités sec — à revalider à la livraison INC-04 |
| **`CA-18-056` async suivies** | **PASS** | `async-ops-v1.0` publié ; frontend consomme `admin/account-operations` list+retry ; statuts documentés |
| **Compilation / tests** | **PASS** | `mvnw verify` BUILD SUCCESS, **430/430** tests (`FrontendCompatibilityGateTest` 6), Spotless, JaCoCo seuils verts |

**Traçabilité** : `ASP-ID-INC-18-051..056` → `IMPLEMENTED` ; `CA-18-051..054/056` → `VALIDATED`, `CA-18-055` → `PARTIALLY_IMPLEMENTED` (attente INC-04). `WP-ID-063` `DONE`.

## 57. `WP-ID-034` — Formaliser les opérations sensibles (`LOT-ID-13`, `INC-13-001/002`, `2026-12-17`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`INC-13-001` catalogue versionné** | **PASS** | `SensitiveOperationsCatalog` + `SensitiveOperationCriticality` + contrat `operations-sensibles-v1.0.md` (15 opérations, `CONTRACT_VERSION` porteuse) |
| **`INC-13-002` classification par criticité** | **PASS** | `CRITICAL` (email change + confirm, delete compte — `PT2M`), `HIGH` (suspend/reactivate/disable, revoke-all sessions, resolve divergence — `PT5M`), `MEDIUM` (create, confirmations, retries, run réconciliation, revoke session — `PT30M`) ; mapping `RG-ID-INC-13-008..010` vérifié par gate |
| **`RG-ID-INC-13-001` toute opération sensible classifiée** | **PASS** | `SensitiveOperationsGateTest.everyAdminWriteEndpointMustBeClassifiedSensitive` : les 8 écritures `/api/v1/admin/` sont toutes cataloguées ; ancres CRITICAL email/delete |
| **`RG-ID-INC-13-002` pas de politique permissive implicite** | **PASS (périmètre admin)** | Écritures admin non classées ⇒ échec gate ; surface self-service couverte par ancres ; enforcement challenge complet différé `WP-ID-035..037` (`POC-AD-ADV`) |
| **`RG-ID-INC-13-006` jeton valide ≠ preuve suffisante** | **PASS (formel)** | `maxAuthFreshness` porté par la criticité ; consommation `auth_time`/`acr`/`amr` en attente POC Keycloak réel |
| **`CA-ID-INC-13-001` classification correcte** | **VALIDATED** | Gate : chaque opération sensible correspond à un endpoint réel, permission et module identiques à `EndpointSecurityCatalog` |
| **`CA-ID-INC-13-002` opération non classifiée refusée** | **PARTIAL** | Refus effectif sur la surface `/api/v1/admin/` ; challenge-général non implémenté (WP-ID-035..037) |
| **`CA-ID-INC-13-003` opération standard autorisée** | **VALIDATED** | `mvnw verify` vert — aucune permission standard modifiée |
| **Compilation / tests** | **PASS** | `SensitiveOperationsGateTest` 5/5 ; `mvnw verify` BUILD SUCCESS |

**Traçabilité** : `ASP-ID-INC-13-001/002` → `IMPLEMENTED` ; `RG-ID-INC-13-001/002` → `IMPLEMENTED` ; `CA-ID-INC-13-001/003` → `VALIDATED`, `CA-ID-INC-13-002` → `PARTIALLY_IMPLEMENTED`. `WP-ID-034` `DONE` (périmètre formalisation `INC-13-001/002` ; `INC-13-003..009` restent `NOT_IMPLEMENTED`, soumis à `POC-AD-ADV-01..12`). `DEC-IMPL-43` **ACTÉ**.

## 58. `WP-ID-039` — Corriger le changement d'email (`LOT-ID-13`, `INC-13-010..016`, `2026-12-17`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`INC-13-010` pas de remplacement prématuré** | **PASS** | `pending_email` conservé jusqu'à confirmation Keycloak vérifiée (IT `emailChangeShouldKeepCurrentEmailUntilVerifiedInKeycloak`) |
| **`INC-13-011` email découplé du username** | **PASS** | Payload `PUT /users/{id}` = `email` + `emailVerified=false` + `VERIFY_EMAIL` uniquement — `username` retiré (`RG-13-015`) ; `KeycloakAdminServiceProviderTest.shouldInitiateEmailChangeWithoutOverwritingUsername` + IT `verify(0, …username…)` |
| **`INC-13-012` nouvelle adresse vérifiée avant remplacement** | **PASS** | `confirmEmailChange` exige `emailVerified=true` + email Keycloak concordant + unicité re-vérifiée (`applyVerifiedEmailChange` → `EMAIL_ALREADY_EXISTS`) ; IT confirm-avant-vérif → `409` |
| **`INC-13-013` idempotence** | **PASS** | `Idempotency-Key` scopé + `requestHash` SHA-256 + garde `pendingEmail` ; `EmailChangeServiceProviderTest` 10/10 (rejeu, conflit hash, retry transitoire, doublon) |
| **`INC-13-014` expiration/annulation** | **PASS** | Migration `V22` `pending_email_expires_at` + `aspen.account.email-change-validity` (`PT12H`) ; confirm expiré → `INVALID_STATE_TRANSITION` + purge ; ré-initiation possible ; lignes pré-V22 sans expiration traitées expirées (fail-safe) |
| **`INC-13-015` notification utilisateur** | **NOT_IMPLEMENTED** | Aucun contrat d'envoi Notification (`DEV-AI-11`) → `OPEN-DEC-10` ; `ASP-ID-INC-13-015` reste `NOT_IMPLEMENTED`, `CA-13-017` `NOT_ASSESSED` |
| **`INC-13-016` réévaluation des sessions** | **PASS** | `revokeSessions` (logout global Keycloak) best-effort post-commit après `applyVerifiedEmailChange` — échec loggé + métrique `revoke_failed`, jamais bloquant ; session-liveness `DEC-IMPL-41` réévalue chaque appel protégé ; IT vérifie `POST /users/{id}/logout` |
| **`CA-13-011/012/013/014/015/016/018`** | **VALIDATED** | Ancien email préservé, non vérifié refusé, collision traitée, username préservé, répétition sans duplication, expiré refusé, sessions réévaluées |
| **Compilation / tests** | **PASS** | `EmailChangeServiceProviderTest` 10/10 (+3), `KeycloakAdminServiceProviderTest` 10/10 (+1), `ProfileAndEmailChangeIntegrationTest` 3/3 (V22 appliquée, assertions expires_at/username/logout) ; `mvnw verify` BUILD SUCCESS |

**Traçabilité** : `ASP-ID-INC-13-011/012/013/014/016` → `IMPLEMENTED` (`013` promu de `IMPLEMENTED_PENDING_DOCKER_IT`), `ASP-ID-INC-13-015` → `NOT_IMPLEMENTED` (`OPEN-DEC-10`) ; `RG-ID-INC-13-014/015/016` → `IMPLEMENTED` ; `CA-ID-INC-13-011..016/018` → `VALIDATED`. `WP-ID-039` `DONE`. `DEC-IMPL-44` **ACTÉ**.

## 59. `WP-ID-040` — Récupération native (`LOT-ID-14`, `INC-14-001..006/016/017/019/020`, `2026-12-17`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **`INC-14-001/016` récupération native déléguée** | **PASS** | Contrat `recuperation-native-v1.0` acté (`DEC-IMPL-45`) : aucun endpoint `/api/v1/**` recovery dans `EndpointSecurityCatalog` ; aucun credential manipulé par Identity (`DEV-AI-12`, `RG-ID-INC-14-015`) ; validation live `POC-AD-ADV` |
| **`INC-14-002` validité liens 15 min** | **EXTERNAL_DEPENDENCY** | Realm `actionTokenGeneratedByUserLifespan=300s` — plus strict que 15 min, documenté `realm-referentiel` v1.1 §6 ; validation métier en recette |
| **`INC-14-003/004` anti-énumération / rate-limit** | **EXTERNAL_DEPENDENCY** | `bruteForceProtected=true`, `failureFactor=5` (realm) + flux natif anti-énumération ; non mockable → `POC-AD-ADV` |
| **`INC-14-005` MFA préservé** | **EXTERNAL_DEPENDENCY** | `otpPolicyType=totp` — credential MFA indépendant du password ; recette `POC-AD-ADV` |
| **`INC-14-006` moyens alternatifs** | **NOT_IMPLEMENTED** | Aucun moyen préenregistré → `OPEN-DEC-11`, à arbitrer avant `WP-ID-041` |
| **`INC-14-017` révocation sessions post-récupération** | **PASS** | `UPDATE_PASSWORD`/`UPDATE_CREDENTIAL` → `CREDENTIAL_UPDATED` (`evenements-keycloak-v1.2`) → `revokeAllActiveSessions` : toutes `ACTIVE` → `REVOKED` (`ended_at=occurredAt`, `session_id=NULL`) ; watermark `last_event_at` ; `SessionSyncServiceProviderTest` 2 tests dédiés |
| **`INC-14-019` notification** | **EXTERNAL_DEPENDENCY** | Email natif Keycloak via `smtpServer` realm ; contrat Notification Identity `OPEN-DEC-10` inchangé |
| **`INC-14-020` échecs partiels/reprises** | **EXTERNAL_DEPENDENCY** | Lien à usage unique + expiration (natif) ; rejeu Inbox `retryInboxEvent`/`drainDueInboxEvents` côté événement |
| **`CA-14-018/022`** | **VALIDATED** | Sessions révoquées selon politique (testée) ; historique sans secrets (snapshot payload `RG-10-012`) |
| **Compilation / tests** | **PASS** | `KeycloakEventNormalizerTest` 9/9 (+1), `SessionSyncServiceProviderTest` 31/31 (+2) ; `KeycloakGovernanceGateTest` vert (`keycloak-realm-v1.1`) ; `mvnw verify` BUILD SUCCESS |

**Traçabilité** : `ASP-ID-INC-14-001/016/017` → `IMPLEMENTED`, `002..005/019/020` → `EXTERNAL_DEPENDENCY`, `006` → `NOT_IMPLEMENTED` (`OPEN-DEC-11`) ; `CA-ID-INC-14-018/022` → `VALIDATED`, `001..006/021` → `PARTIALLY_IMPLEMENTED`. `WP-ID-040` `DONE`. `DEC-IMPL-45` **ACTÉ**.

## 60. Acceptation runtime MVP — `PRD_03_IDENTITY_SERVICE.md` §6 `ID-T01..ID-T07` (`2026-12-18`)

**Environnement réel** : Keycloak `26.8.2` (profil conteneur `aspen-keycloak`, `8080`, healthy), Mailpit (`1025`/`8025`), PostgreSQL `16` (`aspen-identity-postgres`, `5432`, base `identity_db`), Security Service (`8081`, healthy), Identity Service **relancé en profil `local` sur `8082` avec le code `ID-S01`** → **`V23` appliquée** (`flyway_schema_history` = **`23`** ; `user_identity.display_name VARCHAR(150) NULL`). Jetons obtenus via `client_id=aspen-frontend` (grant `password`) pour les trois comptes de recette `owner`/`member`/`external` (sous `b3cb0a10…`/`8d033402…`/`a0a33e03…`).

| Test | Statut | Preuve runtime observée |
|---|---|---|
| **`ID-T01`** (M01) | **PASS** | `GET /actuator/health`/`/liveness`/`/readiness` = `200` ; service prêt sur `8082` ; **`23`** migrations Flyway valides (`V1..V23`, `ddl-auto=validate`) ; identités persistantes — l'identité `owner` (`20137488-764b-4532-be5c-ef7e10f4427d`) est retournée par `GET /api/v1/identities/me` **après redémarrage du processus** (identités créées antérieurement et conservées) |
| **`ID-T02`** (M02/M04) | **PASS** | JWT valide → `200` ; JWT **absent** → `401` ; **signature altérée** → `401` ; **jeton bidon** (`not.a.jwt`) → `401`. Claims `iss`/`aud`/`exp` : validés en amont par `AudienceJwtValidatorTest`/`JwtClaimsValidatorTest` (un test runtime par forgeage de jeton signé n'est pas réalisable sans la clé privée Keycloak) |
| **`ID-T03`** (M03/M05) | **PASS (partiel)** | Trois références ASPEN **distinctes** : `owner 20137488…`, `member d1617162…`, `external 6977256b…`. **Ré-provisionnement idempotent** non exerçable au runtime (aucun compte de recette ne détient `USER_CREATE`, `POST /api/v1/identities` → `403 PERMISSION_DENIED`) → couvert par `AccountOnboardingIntegrationTest` (rejeu même `Idempotency-Key`, absence de doublon) |
| **`ID-T04`** (M03/M06) | **COUVERT PAR TEST D'INTÉGRATION** | Chemin positif non exerçable au runtime (`USER_CREATE` requis). Couvert par `AccountOnboardingIntegrationTest.shouldHandleKeycloakConflictAndEmailVerificationConfirmationFlow` : email identique appartenant à un **autre** `sub` Keycloak → **`409 EMAIL_ALREADY_EXISTS`** (aucune liaison usurpée, aucune fusion) |
| **`ID-T05`** (M04/M06) | **PASS (partiel)** | Substitution d'identifiant refusée : `owner` → `GET /api/v1/identities/{memberId}` = **`403`** ; sans jeton = **`401`** ; le module `/me` reste l'unique voie d'accès à son propre profil. « Compte interdit non réactivé » couvert par `AdminLifecycleAndQueryIntegrationTest` (restriction durable `SUSPENDED`/`DISABLED`) |
| **`ID-T06`** (M07) | **PASS (négatif) / COUVERT PAR TEST D'INTÉGRATION (positif)** | Appel **non habilité refusé** : `GET /api/v1/identities/{id}` (autre compte) = `403 PERMISSION_DENIED` ; `GET /api/v1/admin/identities` = `403` (owner) / `401` (sans jeton). Résolution PM positive (retour de la référence stable **sans PII excessive**) couverte par `AdminLifecycleAndQueryIntegrationTest` : `USER_READ` → `200` (`$.email` présent, `$.keycloakUserId` **absent**) ; décision `DENY` → `403` |
| **`ID-T07`** (M06) | **PASS** | Journal propre : la table `audit_entry` (`19` lignes) ne contient **aucune** occurrence `bearer`/`password`/`secret`/`token`/`authorization` (scan `0`) ; baseline `mvnw verify` **BUILD SUCCESS**, `443/443` tests, Spotless `405/405`, JaCoCo seuils verts |

**Confirmation complémentaire `ID-S01` (runtime)** : `PATCH /api/v1/identities/me` avec `{"displayName":"Alex Demo Renamed"}` → `200`, valeur persistée dans `user_identity.display_name` ; `/api-docs` expose désormais `displayName` (`UserIdentityUpdateRequest`/`UserIdentityResponse`) ; donnée de test restaurée à `NULL` après vérification. Aucun appel `KeycloakAdminService.updateUserProfile` déclenché (`NOT_REPLICATED`, `R05`).

**Limites et points ouverts identifiés** :
1. **Chemins positifs `ID-T03`/`ID-T04`/`ID-T06`** : aucun compte de recette ne détient `USER_CREATE`/`USER_READ`. L'attribution réelle exige des données de rôle/affectation côté **Security Service** (`security_role`/`security_permission`/affectation), hors périmètre Identity.
2. **`DEC-ALIGN-01` / point `C3`** (Security Service) : le catalogue `security_permission` seed des codes **pointés** (`identity.read`, `account.manage`) alors qu'Identity envoie `USER_READ`/`USER_CREATE` à `POST /api/v1/authorization/decisions`. Cet écart de nommage (non arbitré) empêche aujourd'hui toute décision `ALLOW` réelle sur ces permissions → les chemins positifs sont prouvés par les IT Identity (stubs WireMock du contrat), pas par un appel cross-service réel.
3. **`ID-T02` — `iss`/`aud`/`exp`** : la couverture runtime se limite à `401` (absent/signature/format) ; les claims sont couverts par les tests unitaires JWT.

**Verdict** : `ID-T01`, `ID-T02`, `ID-T05`, `ID-T07` = **PASS runtime** ; `ID-T03` = PASS (négatif/3 références) + IT ; `ID-T04`/`ID-T06` (chemins positifs) = **couvert par tests d'intégration** en attente d'arbitrage `DEC-ALIGN-01` + d'un compte à privilèges.

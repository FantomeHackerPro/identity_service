# JOURNAL DES DÉCISIONS ET HYPOTHÈSES — ASPEN Identity Service

> Légende des statuts :
> - **ACTÉ** : décision validée par le cadrage initial (`workflow_1.markdown` ou documents de référence).
> - **PROPOSITION** : option par défaut proposée par l'ingénierie, à valider explicitement par le porteur de projet avant l'incrément concerné.
> - **BLOQUANT I0** : ambiguïté ou anomalie détectée dans le dépôt existant nécessitant une confirmation avant d'écrire du code.

---

## 1. Arbitrages actés (Cadrage initial)

| ID | Sujet | Décision | Statut | Source |
|---|---|---|---|---|
| `DEC-001` | Organisation des packages | Structure par module fonctionnel (`configs`, `enums`, `identity`, `account`, `keycloak`, `audit`, `integration/{security,project}`) sous le package racine conservé `identity_service` (validation utilisateur). Le §16 du PRD (« indicatif ») est écarté au profit du document Architecture. | **ACTÉ** | `workflow_1`, Architecture §1–3, Validation utilisateur |
| `DEC-002` | Authentification | Keycloak + Spring Security OAuth2 Resource Server. Interdiction de créer un module `auth`, `jjwt`, génération JWT, refresh tokens, `BCrypt`, `UserDetailsService`, `/api/auth/*` ou champ mot de passe. Validation stricte de signature, `iss`, `aud`, `exp`. | **ACTÉ** | `workflow_1`, PRD §3/§17/§19 |
| `DEC-003` | Autorisations & Rôles | Aucun enum `Role` faisant autorité dans Identity. `SecurityService` décide (`USER_CREATE`, `USER_SUSPEND`, `USER_ENABLE`, `USER_DISABLE`, etc.) via l'interface `SecurityDecisionService` et son client REST avec timeouts. `@PreAuthorize` s'appuie dessus. | **ACTÉ** | `workflow_1`, PRD §3/§19 |
| `DEC-004` | Pratiques génériques de sécurité | Conserver du doc Sécurité : API stateless, CSRF désactivé, `AuthenticationEntryPoint` (401) et `AccessDeniedHandler` (403) en JSON, `@EnableMethodSecurity`, CORS par liste d'origines, routes publiques explicites + `anyRequest().authenticated()`, secrets hors Git, zéro secret/token dans les logs, message générique sur échec auth, tests 401/403. | **ACTÉ** | `workflow_1`, Doc Sécurité |
| `DEC-005` | Contrôleurs & API | Uniquement `controllers/api` (pas de `web`), base path `/api/v1`, nommage `<Entité>RestController`. Les modules sans exposition HTTP (`keycloak`, `audit`, `integration`) n'ont pas de package `controllers`. | **ACTÉ** | `workflow_1`, PRD §26 |
| `DEC-006` | Transactions & Appels externes | `@Transactional` sur les providers, mais **aucun appel réseau** dans une transaction SQL : (1) transaction courte `account_operation` `PENDING`, (2) appel externe hors transaction avec timeout, (3) transaction courte résultat + `idempotency_key`. Attention à la self-invocation Spring (`TransactionTemplate` ou séparation de beans). | **ACTÉ** | `workflow_1`, PRD §4/§17/§33 |
| `DEC-007` | Périmètre schéma SQL MVP | Tables MVP uniquement : `user_identity`, `user_contact`, `account_lifecycle_history`, `account_operation`, `audit_entry`. Aucune table V1.x/V2+. `user_preferences` uniquement si confirmé. *(Amendé pour I7–I11 par `DEC-MOD-01`.)* | **AMENDÉ (`DEC-MOD-01`)** | `workflow_1`, PRD §22/§24 |
| `DEC-008` | Ordre annotation processors | Dans `pom.xml` : `lombok` → `lombok-mapstruct-binding` → `mapstruct-processor`. | **ACTÉ** | `workflow_1`, `pom.xml` |

---

## 2. Anomalies / Conflits détectés dans le dépôt existant (à trancher avant I0 / I1)

| ID | Constat | Conflit / Risque | Statut |
|---|---|---|---|
| `DEC-CONF-01` | `identity_service` et `ApplicationTests.java` existent sous `identity_service`, alors que `application.yaml` (`springdoc.packages-to-scan`, `logging.level`) mentionnait `com.aspen.identity`. | **Tranché par l'utilisateur** : conserver le package racine `identity_service` et aligner `application.yaml` (`springdoc.packages-to-scan`, `logging.level`) sur `identity_service`. | **ACTÉ** |
| `DEC-CONF-02` | `pom.xml` déclare `spring-boot-starter-parent` `4.2.0`, Java `25`, `springdoc` `3.2.1`, `lombok` `1.18.48`, `mapstruct` `1.6.3`, `spotless` `2.44.5`. `wiremock` et `micrometer-registry-prometheus` sont absents. | **Tranché par l'utilisateur** : conserver les versions du `pom.xml` (vérifiées via `mvn verify` en I0) et ajouter `micrometer-registry-prometheus` + `wiremock` (portée `test`). | **ACTÉ** |
| `DEC-CONF-03` | `.gitignore` ignore `docs/` (ligne 36) et ne liste pas `.env`. | **Tranché par l'utilisateur** : ne pas modifier `.gitignore`. Veiller à ne jamais créer/committer de fichier `.env` contenant des secrets dans Git. | **ACTÉ** |
| `DEC-CONF-04` | Configuration sécurité & fichiers dans `application.yaml` : audience JWT (`aud`), CORS, routes publiques Swagger/Actuator, multipart. | **Tranché par l'utilisateur** : (1) audience JWT configurable via `KEYCLOAK_AUDIENCE` ; (2) CORS configurable via `CORS_ALLOWED_ORIGINS` ; (3) `/actuator/health/**` public (`show-details: never`) et `/api-docs/**` + `/swagger-ui/**` publics uniquement sous profil `local` (protégés en `prod`) ; (4) gestion des fichiers déléguée à un microservice dédié (désactiver `spring.servlet.multipart.enabled`). | **ACTÉ** |
| `DEC-CONF-05` | Nommage du service principal du module `identity` et `account` : Architecture §7 impose `<Entité>Service` (`UserIdentityService`, `UserIdentityRestController`, etc.), tandis que `workflow_1` mentionnait `IdentityService`. | **Tranché par l'utilisateur** : retenir le nommage strict de l'Architecture (`UserIdentityService`, `UserIdentityServiceProvider`, `UserIdentityRestController`). | **ACTÉ** |
| `DEC-CONF-06` | PRD §23 indique `keycloak_user_id NOT NULL après liaison`, tandis que le workflow sans appel réseau en SQL (`workflow_keycloak.markdown`) crée d'abord `user_identity` localement avant l'appel Keycloak. | En SQL, `keycloak_user_id` est créé **nullable** avant liaison (avec contrainte `UNIQUE` qui en PostgreSQL autorise plusieurs `NULL`), puis renseigné après succès Keycloak en I2. | **ACTÉ** |
| `DEC-CONF-07` | PRD §10 & `IDM-FR-023` définissent les états `DELETED` et `ANONYMIZED`, mais le tableau §27 des endpoints MVP ne liste aucun endpoint de suppression logique (`DELETE /api/v1/admin/identities/{id}` ou équivalent). | **Validé par l'utilisateur** : inclure la suppression logique (`DELETE /api/v1/admin/identities/{id}` → `DELETED` + `deleted_at`) dès I4 en mode **SAFE DELETE** (aucun effacement physique en base de données, désactivation + révocation de sessions Keycloak). | **ACTÉ** |
| `DEC-CONF-08` | Accès d'un compte non-`ACTIVE` (en particulier `PENDING_VERIFICATION`) à `GET /api/v1/identities/me`. | **Tranché par l'utilisateur** : bloqué (`403 PERMISSION_DENIED`) pour tout statut différent de `ACTIVE` (y compris `PENDING_VERIFICATION`, `SUSPENDED`, `DISABLED`, `DELETED`, `ANONYMIZED`). | **ACTÉ** |
| `DEC-CONF-09` | PRD §27 laisse « Permission dédiée » / « Permission admin » génériques pour `GET /identities/{id}`, `GET /admin/identities`, `GET /admin/account-operations`, `POST /admin/account-operations/{id}/retry`. | **Validé par l'utilisateur** : retenir les permissions `USER_CREATE`, `USER_READ`, `USER_LIST`, `USER_SUSPEND`, `USER_ENABLE`, `USER_DISABLE`, `USER_DELETE`, `ACCOUNT_OPERATION_READ`, `ACCOUNT_OPERATION_RETRY` avec `SecurityDecisionService`. | **ACTÉ** |

---

## 3. Propositions sur les points ouverts (PRD §36)

> Toutes les entrées ci-dessous sont marquées **PROPOSITION** et doivent être confirmées avant **I2** (ou **I1** pour `DEC-OPEN-07` et `DEC-OPEN-09`).

### `DEC-OPEN-01` — Confirmation de vérification email (`ACTÉ`)
- **Question** : Comment Identity Service reçoit-il confirmation que l'email a été vérifié dans Keycloak pour passer le compte de `PENDING_VERIFICATION` à `ACTIVE` ?
- **Décision validée** : **Vérification contrôlée à la demande** derrière une interface `EmailVerificationConfirmationService` : Identity interroge Keycloak Admin API (`emailVerified == true`) lors d'un endpoint dédié de synchronisation/activation ou à l'issue d'un contrôle déclenché côté client/admin, sans déployer de SPI/plugin webhook Keycloak dans un premier temps.
- **Compromis** :
  - *(+) Avantages* : zéro couplage avec un plugin SPI Keycloak custom, aucune file de messages (pas de Kafka/RabbitMQ au MVP), simple à tester et à auditer.
  - *(-) Inconvénients* : activation non instantanée en push pur (dépend d'un appel de vérification/synchronisation), léger appel supplémentaire vers Keycloak lors du contrôle.
- **Statut** : **ACTÉ** (validation utilisateur avant I2).

### `DEC-OPEN-02` — Réconciliation si Keycloak réussit mais PostgreSQL échoue (`ACTÉ`)
- **Question** : Que faire si le compte Keycloak est créé mais que la mise à jour locale PostgreSQL (`keycloak_user_id`, statut `COMPLETED`) échoue ?
- **Décision validée** : Modèle en 3 étapes sans transaction distribuée :
  1. Avant l'appel Keycloak, créer `user_identity` (`PENDING_VERIFICATION`, `keycloak_user_id = NULL`) et `account_operation` (`CREATE_IDENTITY`, `PENDING`, `idempotency_key`) avec `aspenIdentityId = user_identity.id` en transaction SQL courte.
  2. Appeler Keycloak hors transaction en passant l'attribut utilisateur `aspenIdentityId`.
  3. Persister `keycloak_user_id` et passer l'opération à `COMPLETED` en transaction courte. Si cette étape échoue (ou si l'étape 2 expire après création côté Keycloak), l'opération passe/reste récupérable (`FAILED` ou `PROCESSING` expiré) ; au rejeu (`retry` ou même `idempotency_key`), `KeycloakAdminService` recherche **d'abord** par `aspenIdentityId` (puis par email) avant de créer, et relie l'existant sans doublon.
- **Compromis** :
  - *(+) Avantages* : pas de 2PC, idempotent, pas de création orpheline incontrôlée si l'étape 1 a réussi.
  - *(-) Inconvénients* : en cas de panne entre la création Keycloak et l'écriture du `keycloak_user_id`, le compte reste en attente de relance/réconciliation jusqu'au rejeu.
- **Statut** : **ACTÉ** (validation utilisateur avant I2).

### `DEC-OPEN-03` — Contrat des permissions Security Service (`ACTÉ`)
- **Question** : Quel contrat REST et quelles permissions exactes expose Security Service ?
- **Décision validée** : Définir l'interface `SecurityDecisionService` dans `integration/security/` avec méthode `boolean isAuthorized(String subject, String permission, String resourceId)` (ou objet `AuthorizationDecisionRequest/Response`), implémentée par un client `RestClient` avec timeouts explicites, retries bornés sur erreurs transitoires et stratégie **fail closed** (indisponibilité → `503 DEPENDENCY_UNAVAILABLE`, refus → `403 PERMISSION_DENIED`). Documenter le contrat HTTP supposé dans `docs/contrats/security-service.md` avec codes de permissions validés : `USER_CREATE`, `USER_READ`, `USER_LIST`, `USER_SUSPEND`, `USER_ENABLE`, `USER_DISABLE`, `USER_DELETE`, `ACCOUNT_OPERATION_READ`, `ACCOUNT_OPERATION_RETRY`.
- **Compromis** :
  - *(+) Avantages* : découplage total du fournisseur réel via interface + WireMock ; facile d'adapter uniquement le client REST/DTO quand Security Service fige son API.
  - *(-) Inconvénients* : suppose une latence réseau par vérification sensible tant qu'un cache court ou token enrichi n'est pas validé.
- **Statut** : **ACTÉ** (validation utilisateur avant I2).

### `DEC-OPEN-04` — Association organisationnelle Project Management Service (`ACTÉ`)
- **Question** : Le MVP d'Identity Service doit-il déclencher une association organisationnelle auprès de Project Management Service lors de la création, ou est-elle gérée séparément par PM Service ?
- **Décision validée** : **Gérée séparément par PM Service pour le MVP** (Identity crée uniquement l'interface `ProjectMembershipService` dans `integration/project/` sans appel obligatoire à la création). Aucune écriture ni copie faisant autorité dans `identity_db`.
- **Compromis** :
  - *(+) Avantages* : réduit le couplage et les risques de panne en cascade à la création ; évite une 3e dépendance bloquante au MVP.
  - *(-) Inconvénients* : si l'interface admin exige d'assigner une organisation dès `POST /identities` ultérieurement, il faudra activer l'appel et ajouter `organizationId` optionnel dans `UserIdentityCreateRequest`.
- **Statut** : **ACTÉ** (validation utilisateur avant I2).

### `DEC-OPEN-05` — Normalisation email & changement d'email (`ACTÉ`)
- **Question** : Quelle règle exacte de canonicalisation d'email appliquer et comment synchroniser le changement d'email ?
- **Décision validée** : Normalisation `email.strip().toLowerCase(Locale.ROOT)` avant validation d'unicité et stockage en base (pas de suppression de points type Gmail qui altérerait d'autres domaines). Pour `PATCH /api/v1/identities/me/email`, déclencher le workflow côté Keycloak et conserver l'ancien `user_identity.email` jusqu'à confirmation de vérification de la nouvelle adresse dans Keycloak.
- **Compromis** :
  - *(+) Avantages* : règle standard RFC/OIDC sûre pour tout domaine ; évite les blocages de connexion dus à un email non vérifié écrasant prématurément l'ancien.
  - *(-) Inconvénients* : nécessite un mécanisme de synchronisation pour refléter le nouvel email vérifié dans `user_identity`.
- **Statut** : **ACTÉ** (validation utilisateur avant I2).

### `DEC-OPEN-06` — Délais de suppression logique et rétention (`ACTÉ`)
- **Question** : Quelle période de grâce entre `DELETED` et `ANONYMIZED`, et quelle durée de rétention pour `audit_entry` ?
- **Décision validée** : Propriétés externalisées configurables (`aspen.account.deletion-grace-period: P30D`, `aspen.audit.retention: P1095D` soit 3 ans conformément au PRD §12). Au MVP : transition vers `DELETED` + horodatage `deleted_at` en mode **SAFE DELETE** sans suppression physique ni anonymisation automatique programmée.
- **Compromis** :
  - *(+) Avantages* : aucune perte irréversible de données avant validation légale/RGPD ; configuration modifiable par environnement sans changement de code.
  - *(-) Inconvénients* : l'anonymisation effective (`ANONYMIZED`) reste déclenchée manuellement ou reportée à un lot dédié après validation.
- **Statut** : **ACTÉ** (validation utilisateur avant I4).

### `DEC-OPEN-07` — Téléphone : `user_identity.phone_number` vs `user_contact` (`ACTÉ`)
- **Question** : Choisir une seule source de vérité pour le numéro de téléphone entre la colonne `user_identity.phone_number` et la table `user_contact`.
- **Décision validée** : Utiliser **`user_identity.phone_number`** comme source unique de vérité pour le numéro de téléphone au MVP (aucune duplication dans `user_contact`).
- **Compromis** :
  - *(+) Avantages* : modèle direct sans jointure supplémentaire pour `UserIdentity` et `/me`.
  - *(-) Inconvénients* : un seul numéro principal dans `user_identity` au MVP (les coordonnées multiples restent dans `user_contact` si besoin en V1.x).
- **Statut** : **ACTÉ** (validation utilisateur avant I1).

### `DEC-OPEN-08` — Compatibilité des versions techniques (`PROPOSITION`)
- **Question** : Figer les versions exactes dans `pom.xml` (Java 25, Spring Boot, Spring Security, MapStruct, Lombok, Springdoc, Testcontainers, Spotless, JaCoCo).
- **Option proposée par défaut** : Conserver les versions déjà amorcées dans `pom.xml` (`spring-boot-starter-parent` `4.2.0`, Java `25`, `mapstruct` `1.6.3`, `lombok` `1.18.48`, `springdoc` `3.2.1`, `jacoco` `0.8.14`, `spotless` `2.44.5`), en ajoutant `spring-boot-starter-flyway` (requis par Boot 4 pour l'auto-configuration Flyway), `micrometer-registry-prometheus`, les starters de test modulaires Boot 4 (`spring-boot-starter-webmvc-test`, `spring-boot-starter-security-test`, `spring-boot-starter-security-oauth2-resource-server-test`, `spring-boot-testcontainers`), `wiremock-standalone` `3.13.0`, et en forçant `google-java-format` `1.27.0` dans Spotless pour compatibilité JDK 25 (`Log$DeferredDiagnosticHandler.getDiagnostics()`). Note Boot 4.2.0 : Jackson 3 (`tools.jackson.databind.ObjectMapper`) et Testcontainers 2 (`org.testcontainers.postgresql.PostgreSQLContainer`).
- **Compromis** :
  - *(+) Avantages* : cohérent avec le `pom.xml` initialisé du dépôt et support natif Java 25.
  - *(-) Inconvénients* : `mvn verify` complet avec Testcontainers reste conditionné à un démon Docker actif sur le poste.
- **Statut** : **ACTÉ** (compilation Java 25, Spotless, Testcontainers PostgreSQL et `mvn verify` validés — 37/37 tests verts en I1).

### `DEC-OPEN-09` — Inclusion de `user_preferences` au MVP (`AMENDÉ PAR DEC-MOD-01`)
- **Question** : Faut-il créer la table `user_preferences` (`preferred_language`, `timezone`) au MVP (PRD §22 : « Option MVP ») ?
- **Décision validée** : **Ne pas créer** `user_preferences` au MVP I0–I6 ; intégrée en **I8** (`DEC-MOD-01`).
- **Statut** : **AMENDÉ (`DEC-MOD-01`)** (validation utilisateur avant I1 ; réintégrée pour I8).

---

## 4. Décisions d'implémentation par incrément

| ID | Incrément | Décision | Statut |
|---|---|---|---|
| `DEC-IMPL-01` | I1 | `UserIdentityCreateRequest` nettoie les espaces de tête/fin de l'email dans son constructeur compact avant validation `@Email`, puis `UserIdentityServiceProvider` canonicalise en `strip().toLowerCase(Locale.ROOT)` (cohérence `IDM-FR-003` et `DEC-OPEN-05`). | **ACTÉ** |
| `DEC-IMPL-02` | I1 | `POST /api/v1/identities` crée en I1 l'identité locale en `PENDING_VERIFICATION` avec `keycloakUserId = null` derrière authentification JWT (avant branchement `SecurityDecisionService` `USER_CREATE`, `KeycloakAdminService` et `AccountOperation` en I2). | **ACTÉ** |
| `DEC-IMPL-03` | I2 | Pour préserver un graphe de dépendances acyclique (`account` → `identity`, `keycloak`, `integration/security`), l'orchestration HTTP de création (`POST /api/v1/identities`) et de confirmation d'activation (`POST /api/v1/identities/{id}/email-verification/confirmation`) est portée par `AccountOperationRestController` dans `account/`, tandis que `identity/` reste autonome et expose `UserIdentityAccountView` via `UserIdentityService` sans jamais exposer `keycloakUserId` dans `UserIdentityResponse`. | **ACTÉ** |
| `DEC-IMPL-04` | I2 | Le blocage des comptes locaux non `ACTIVE` sur les endpoints protégés repose sur le SPI `ActiveAccountChecker` (`configs/security/`) implémenté par `UserIdentityServiceProvider` et appliqué via `ActiveAccountFilter` après `BearerTokenAuthenticationFilter` (`403 PERMISSION_DENIED`). Les clients REST (`RestClientSupport`) forcent `HttpClient.Version.HTTP_1_1` et les DTOs Jackson 3 utilisent `Boolean` pour les champs booléens optionnels des réponses externes. | **ACTÉ** |
| `DEC-IMPL-05` | I3 | Les coordonnées complémentaires (`user_contact`) sont exposées via `UserContactRestController` (`/api/v1/identities/me/contacts`) en restant isolées au propriétaire (`sub`), tandis que `user_identity.phone_number` reste la source unique de vérité du téléphone principal (`DEC-OPEN-07`). | **ACTÉ** |
| `DEC-IMPL-06` | I3 | Le changement d'email (`PATCH /api/v1/identities/me/email` puis `POST /api/v1/identities/me/email/confirmation`) est orchestré dans `account/` (`EmailChangeServiceProvider`) via `pending_email` sur `user_identity` : l'adresse active reste inchangée jusqu'à vérification confirmée dans Keycloak (`DEC-OPEN-05`) tout en conservant le graphe de dépendances acyclique. | **ACTÉ** |
| `DEC-IMPL-07` | I4 | Les transitions de cycle de vie (`suspension`, `reactivation`, `disable`, `DELETE` SAFE DELETE) exécutent l'appel Keycloak (`setUserEnabled` + `revokeSessions`) hors transaction SQL avant de valider le changement d'état et `AccountLifecycleHistory` ; en cas d'échec Keycloak, l'état local reste inchangé et l'`AccountOperation` est conservée en `FAILED` (rejouable). | **ACTÉ** |
| `DEC-IMPL-08` | I5 | L'audit (`audit_entry` en `JSONB`) expurge les données sensibles via `AuditDataSanitizer` (liste blanche par défaut, blocage clé/mot-clé sensible et masquage de tokens `Bearer`/JWT) et enregistre les échecs via `AuditService.recordFailure` en propagation `REQUIRES_NEW` pour survivre aux rollbacks ; la reprise manuelle (`POST /api/v1/admin/account-operations/{id}/retry`) verrouille l'opération en base avec `SELECT ... FOR UPDATE SKIP LOCKED` (`409` en cas de concurrence) pour `CREATE_IDENTITY`, `DISABLE_KEYCLOAK`, `ENABLE_KEYCLOAK` et `REVOKE_SESSIONS` (via `target_status` sur `account_operation`), tandis que `ProjectMembershipService` reste limité à son interface Java sans appel bloquant au MVP (`DEC-OPEN-04`). | **ACTÉ** |
| `DEC-IMPL-09` | I6 | L'instrumentation Micrometer expose des métriques métier/intégrations à faible cardinalité (`aspen.identity.creations`, `aspen.identity.lifecycle.transitions`, `aspen.identity.email.changes`, `aspen.account.operations.retries`, `aspen.keycloak.calls`, `aspen.security.authorization.checks`) en évitant les suffixes réservés Prometheus (`_created`/`.total`) ; la santé `/actuator/health` reste découplée des appels HTTP externes pour préserver les sondes liveness/readiness, la doc OpenAPI porte les schémas `ApiErrorResponse` et `bearerAuth`, et l'environnement local est reproductible via `docker-compose.yml` + `.env.example` + `docs/RUNBOOK_LOCAL.md` (`DEC-CONF-03` respecté). | **ACTÉ** |
| `DEC-IMPL-10` | I7 | Le module `session` mappe `ip_address INET` via `InetAddress` + `@JdbcTypeCode(SqlTypes.INET)`, déduplique les événements Keycloak via `external_event_id` (`UNIQUE`, avec hash SHA-256 déterministe si `event.id` absent), verrouille les tâches de polling/réconciliation par `pg_try_advisory_lock` hors transaction SQL et la purge `P90D` par `pg_try_advisory_xact_lock`, désactive `@Scheduled` en profil `test` (`SchedulingConfig`), et réagit aux révocations globales du cycle de vie via le SPI `SessionLifecycleHook` (`configs/security/`) sans dépendance cyclique `account ↔ session`. | **ACTÉ** |
| `DEC-IMPL-11` | I8 | Le module `preferences` (`V7__create_preferences_tables.sql`) stocke `field_key` en `VARCHAR(64)` sans `CHECK` SQL figé et le valide via l'enum extensible `VisibilityFieldKey` (`enums/`) pour permettre les ajouts I9/I11 sans altérer `V7`, résout dynamiquement à la lecture les valeurs par défaut restrictives (`PRIVATE`, locale `fr`, catégories sécurité obligatoires `SECURITY_ALERTS` activées et non désactivables), coordonne `NotificationPreferenceService` (`integration/notification/`) hors transaction SQL (`DEC-006`) avec flag `aspen.integrations.notification-service.sync-enabled` (`false` par défaut), et expose `getEffectiveVisibilityMaps(Collection<UUID>)` en requête batch `IN (ids)` pour éviter le N+1 en I11. | **ACTÉ** |
| `DEC-IMPL-12` | I9 | Le module `professional` (`V8__create_professional_tables.sql`, 10 tables avec colonne `is_current_role` hors mots réservés SQL) seed les référentiels `skill`/`language`, autorise des compétences personnalisées normalisées (`custom = true`), sépare strictement les données déclarées des certifications vérifiées (`DECLARED` forcé en création, réinitialisation automatique si le déclarant modifie une certification `VERIFIED`, transition admin via `CERTIFICATION_VERIFY`), conserve un historique append-oriented des disponibilités, distingue archivage (`archived=true`) et suppression logique (`deleted_at`), et expose `getProfilesBatch(Collection<UUID>)` sans N+1 (requêtes `IN (ids)` + `JOIN FETCH`) plus `attachProofFile` pour I10. | **ACTÉ** |
| `DEC-IMPL-13` | I10 | Le module `storage` (`V9__create_storage_tables.sql`, table `profile_file` avec `@Version` optimiste) conserve `multipart=false` et aucun binaire en base, étend `OperationType`/`TargetSystem` sur `account_operation` via `AccountOperationService` sans dépendance cyclique, valide strictement MIME/extensions/tailles et assainit les noms de fichier en entrée, exécute tous les appels `ObjectStorageService` (`createPresignedUpload`, `inspectUploadedObject`, `createPresignedDownload`, `deleteObject`) hors transaction SQL (`DEC-006`), n'expose jamais `objectKey` ni les URLs signées dans les logs/DTO métadonnées, et relie unidirectionnellement les justificatifs `AVAILABLE` à `ProfessionalService.attachProofFile`. | **ACTÉ** |
| `DEC-IMPL-14` | I11 | Le module `directory` n'ajoute aucune table SQL (`DEC-DIR-01`) et compose l'annuaire et la recherche contextuelle via les interfaces `Service` (`UserIdentityService.searchDirectoryIdentities`, `ProfessionalService.findMatchingUserIds`/`getProfilesBatch`, `PreferencesService.getEffectiveVisibilityMaps`, `ProfileFileService.getAvailableFilesBatch`) : requêtes bornées côté serveur (`size <= 100`, tri déterministe `lastName,asc` + `id,asc`, `q >= 3` caractères sans jokers `*`/`%`), vérification fail-closed du contexte `organizationId`/`projectId` via `ProjectMembershipServiceProvider` (`POST /api/v1/memberships/verify`, retries bornés, `503` si indisponible), filtrage strict `PRIVATE` et non-inférence sur les filtres combinés, dégradation sûre sans élargir la visibilité (`DIR-015`) et audit `DIRECTORY_SEARCH_EXECUTED` / `DIRECTORY_PROFILE_VIEWED`. | **ACTÉ** |

---

## 5. Décisions pour les nouveaux modules (I7–I11)

| ID | Conflit / Sujet | Décision | Statut | Échéance |
|---|---|---|---|---|
| `DEC-MOD-01` | Ordre et périmètre SQL (`C1`, amende `DEC-007`, `DEC-OPEN-09`, `AGENTS §2`) | Périmètre étendu aux 5 modules dans l'ordre validé `I7 session` → `I8 preferences` → `I9 professional` → `I10 storage` → `I11 directory`. Tables créées progressivement à partir de `V6` uniquement dans leur incrément dédié. `user_preferences` réintégrée en I8. | **ACTÉ** | Phase 0 |
| `DEC-SES-01` | Collecte événements Keycloak (`C4`) | Polling périodique de Keycloak Admin API Events via `KeycloakAdminService` (aucun SPI/webhook ni broker), avec déduplication idempotente et rétention `aspen.session.history-retention: P90D` (exception à `DEC-IMPL-08` limitée à `user_session`/`session_event`, `audit_entry` restant non purgée automatiquement). | **ACTÉ** | I7 |
| `DEC-SES-02` | Version Keycloak, `sid` & révocation individuelle (`C4`) | Correspondance `sid` JWT ↔ session Keycloak Admin API et révocation unitaire via `DELETE /admin/realms/{realm}/sessions/{session}` (avec fallback explicite vers `POST .../logout` ou erreur maîtrisée si la version cible ne le supporte pas). Réconciliation 60 min verrouillée via PostgreSQL (`pg_try_advisory_lock` / `FOR UPDATE SKIP LOCKED`, sans Redis/Quartz). | **ACTÉ** | I7 |
| `DEC-SES-03` | Chevauchement cycle de vie `account` ↔ `session` (`C5`) | `AccountLifecycleServiceProvider` conserve `revokeSessions` lors de `SUSPENDED`/`DISABLED`/`DELETED`. Un SPI léger ou événement applicatif interne (`SessionLifecycleHook` dans `configs/`) permet au module `session` de tracer l'événement sans coupler `account` au repository `session` (graphe acyclique). | **ACTÉ** | I7 |
| `DEC-CROSS-01` | Catalogue des permissions Security Service (`C6`) | Centralisation des permissions dans `docs/contrats/security-service.md` en amont de chaque incrément ; fail-closed (`503`) appliqué aussi sur `*_OWN` (`SESSION_*` en I7, `PREFERENCES_*` en I8, `PROFESSIONAL_*` / `CERTIFICATION_VERIFY` en I9, `STORAGE_*` en I10, `DIRECTORY_*` en I11). | **ACTÉ** (lots Session, Preferences, Professional, Storage & Directory) | I7–I11 |
| `DEC-PRE-01` | Préférences, visibilité & `Notification Service` (`I8`, `C6`) | Référentiel extensible `VisibilityFieldKey` dans `enums/`, défaut restrictif `PRIVATE` (`PRE-010`), interface `NotificationPreferenceService` dans `integration/notification/` avec blocage serveur des catégories sécurité obligatoires (`PRE-011`). | **ACTÉ** | I8 |
| `DEC-PRO-01` | Échelles professionnelles & référentiels (`I9`) | Énums dédiés dans `enums/` pour niveaux `Skill` / `Language`, statuts éducation & certification (`DECLARED`..`EXPIRED`), référentiel seedé Flyway + création custom contrôlée. | **ACTÉ** | I9 |
| `DEC-STO-01` | Object Storage & `multipart=false` (`C2`, `I10`) | Conservation de `spring.servlet.multipart.enabled=false` (`DEC-CONF-04(4)`). Transferts directs via URL pré-signées générées par interface `ObjectStorageService` dans `integration/objectstorage/` ; réutilisation de `AccountOperation` pour le suivi compensable. | **ACTÉ** | I10 |
| `DEC-STO-02` | Politique fichiers & lien `Professional` (`I10`) | Liste blanche `category`, MIME et tailles max externalisés, nom original assaini, `objectKey` non exposé, association justificatif en sens unique `Storage → ProfessionalService`. | **ACTÉ** | I10 |
| `DEC-DIR-01` | Stratégie de recherche multi-modules (`C3`, `I11`) | Composition via interfaces `Service` (requêtes ensemblistes par IDs + chargement batch `IN (ids)` sans N+1, pagination déterministe, aucune table dupliquée par défaut). | **ACTÉ** (I11 livré sans migration SQL supplémentaire) | I11 |

---

## 6. Conflits détectés dans le PRD v1.2 (en attente d'arbitrage)

| ID | Conflit / Sujet | Options & recommandation | Statut | Échéance |
|---|---|---|---|---|
| `DEC-AUTH-01` | Périmètre `AUTH` du PRD v1.2 (`C-AUTH`, §16 `POST /api/v1/auth/login` et §18 Google `/api/v1/auth/oauth2/google/authorize`, `/api/v1/auth/me`) vs `AGENTS.md §2` & `DEC-002` | **Option (a) — Recommandée (Rejet / Hors périmètre)** : maintenir `AGENTS.md §2` et `DEC-002` (interdiction du module `auth`, `/api/auth/*`, champ mot de passe et proxification de tokens Direct Access Grants) ; les clients web/mobile et Swagger s'authentifient directement auprès de Keycloak via Authorization Code + PKCE (et courtage OIDC Google côté Keycloak).<br>**Option (b) — Amendement explicite** : amender `DEC-002` et `AGENTS.md §2` pour autoriser une façade REST sans stockage local, avec périmètre strict (Direct Access Grants limité, anti-brute-force, journalisation sans secrets ni mots de passe, politique de liaison Google et tests dédiés). | **PROPOSITION** | Avant tout développement AUTH |
| `DEC-NOM-01` | Référence documentaire `v1_0.md` vs `v1_2.md` (`C-NOM`) | `AGENTS.md §1` et `docs/INDEX.md` citent `PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md`, alors que `PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_2.md` est présent dans `docs/` avec un contenu identique sur §1–§14 et l'ajout des §16–§19. **Proposition** : aligner les références `AGENTS.md` et `docs/INDEX.md` sur le document validé (conserver `v1_0.md` si `DEC-AUTH-01` retient l'Option a, ou référencer `v1_2.md` avec exclusion explicite §16/§18 si hors périmètre). | **PROPOSITION** | Immédiat |

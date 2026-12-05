# JOURNAL DES DÉCISIONS ET HYPOTHÈSES — ASPEN Identity Service (MVP)

> Légende des statuts :
> - **ACTÉ** : décision validée par le cadrage initial (`workflow_1.markdown` ou documents de référence).
> - **PROPOSITION** : option par défaut proposée par l'ingénierie, à valider explicitement par le porteur de projet avant l'incrément concerné.
> - **BLOQUANT I0** : ambiguïté ou anomalie détectée dans le dépôt existant nécessitant une confirmation avant d'écrire du code.

---

## 1. Arbitrages actés (Cadrage initial)

| ID | Sujet | Décision | Statut | Source |
|---|---|---|---|---|
| `DEC-001` | Organisation des packages | Structure par module fonctionnel (`configs`, `enums`, `identity`, `account`, `keycloak`, `audit`, `integration/{security,project}`) sous le package racine conservé `fr.ece.security_service` (validation utilisateur). Le §16 du PRD (« indicatif ») est écarté au profit du document Architecture. | **ACTÉ** | `workflow_1`, Architecture §1–3, Validation utilisateur |
| `DEC-002` | Authentification | Keycloak + Spring Security OAuth2 Resource Server. Interdiction de créer un module `auth`, `jjwt`, génération JWT, refresh tokens, `BCrypt`, `UserDetailsService`, `/api/auth/*` ou champ mot de passe. Validation stricte de signature, `iss`, `aud`, `exp`. | **ACTÉ** | `workflow_1`, PRD §3/§17/§19 |
| `DEC-003` | Autorisations & Rôles | Aucun enum `Role` faisant autorité dans Identity. `SecurityService` décide (`USER_CREATE`, `USER_SUSPEND`, `USER_ENABLE`, `USER_DISABLE`, etc.) via l'interface `SecurityDecisionService` et son client REST avec timeouts. `@PreAuthorize` s'appuie dessus. | **ACTÉ** | `workflow_1`, PRD §3/§19 |
| `DEC-004` | Pratiques génériques de sécurité | Conserver du doc Sécurité : API stateless, CSRF désactivé, `AuthenticationEntryPoint` (401) et `AccessDeniedHandler` (403) en JSON, `@EnableMethodSecurity`, CORS par liste d'origines, routes publiques explicites + `anyRequest().authenticated()`, secrets hors Git, zéro secret/token dans les logs, message générique sur échec auth, tests 401/403. | **ACTÉ** | `workflow_1`, Doc Sécurité |
| `DEC-005` | Contrôleurs & API | Uniquement `controllers/api` (pas de `web`), base path `/api/v1`, nommage `<Entité>RestController`. Les modules sans exposition HTTP (`keycloak`, `audit`, `integration`) n'ont pas de package `controllers`. | **ACTÉ** | `workflow_1`, PRD §26 |
| `DEC-006` | Transactions & Appels externes | `@Transactional` sur les providers, mais **aucun appel réseau** dans une transaction SQL : (1) transaction courte `account_operation` `PENDING`, (2) appel externe hors transaction avec timeout, (3) transaction courte résultat + `idempotency_key`. Attention à la self-invocation Spring (`TransactionTemplate` ou séparation de beans). | **ACTÉ** | `workflow_1`, PRD §4/§17/§33 |
| `DEC-007` | Périmètre schéma SQL MVP | Tables MVP uniquement : `user_identity`, `user_contact`, `account_lifecycle_history`, `account_operation`, `audit_entry`. Aucune table V1.x/V2+. `user_preferences` uniquement si confirmé. | **ACTÉ** | `workflow_1`, PRD §22/§24 |
| `DEC-008` | Ordre annotation processors | Dans `pom.xml` : `lombok` → `lombok-mapstruct-binding` → `mapstruct-processor`. | **ACTÉ** | `workflow_1`, `pom.xml` |

---

## 2. Anomalies / Conflits détectés dans le dépôt existant (à trancher avant I0 / I1)

| ID | Constat | Conflit / Risque | Statut |
|---|---|---|---|
| `DEC-CONF-01` | `src/main/java/fr/ece/security_service/Application.java` et `ApplicationTests.java` existent sous `fr.ece.security_service`, alors que `application.yaml` (`springdoc.packages-to-scan`, `logging.level`) mentionnait `com.aspen.identity`. | **Tranché par l'utilisateur** : conserver le package racine `fr.ece.security_service` et aligner `application.yaml` (`springdoc.packages-to-scan`, `logging.level`) sur `fr.ece.security_service`. | **ACTÉ** |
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

### `DEC-OPEN-09` — Inclusion de `user_preferences` au MVP (`ACTÉ`)
- **Question** : Faut-il créer la table `user_preferences` (`preferred_language`, `timezone`) au MVP (PRD §22 : « Option MVP ») ?
- **Décision validée** : **Ne pas créer** `user_preferences` au MVP ; reportée à une version future (V1.x).
- **Statut** : **ACTÉ** (validation utilisateur avant I1).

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

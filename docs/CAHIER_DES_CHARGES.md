# Cahier des Charges — ASPEN Identity Service

> **Service** : `aspen-identity-service` (`identity_service`)  
> **Version** : `0.1.0-SNAPSHOT` / API `1.0.0` (`/api/v1`) · Incréments `I0–I11` livrés (socle + 5 modules)  
> **Référentiels** : `PRD_ASPEN_Identity_Service_MVP_v1.md`, `PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md`, `DOCUMENTATION_architecture_spring_boot.md`, `DECISIONS.md`

---

## 1. Contexte, mission et frontières système

**ASPEN Identity Service** est le microservice référentiel des identités applicatives de la plateforme ASPEN. Il porte l'identifiant métier immuable (`UUID` ASPEN), l'état du cycle de vie applicatif, les informations personnelles de base, les coordonnées complémentaires, le suivi des opérations interservices et le journal d'audit métier.

### Séparation stricte des responsabilités (Écosystème ASPEN)

| Système | Propriétaire exclusif | Ce qu'Identity Service **ne fait jamais** |
|---|---|---|
| **Identity Service** (`identity_db`) | UUID ASPEN, profil personnel, `user_contact`, cycle de vie (`AccountStatus`), historique d'état, `account_operation`, `audit_entry`, projection sessions (`user_session`/`session_event`), préférences/visibilité (`user_preferences`/`user_field_visibility`), profil professionnel (10 tables `V8`), métadonnées fichiers (`profile_file` `V9`). | Stocker des mots de passe, émettre des JWT, gérer des rôles/permissions, persister des appartenances organisationnelles ou stocker des binaires en PostgreSQL. |
| **Keycloak** (OIDC / Admin API) | Authentification, mots de passe, sessions actives, vérification email, émission/signature des jetons JWT. | Représenter l'état métier ASPEN complet ni l'historique d'audit applicatif. |
| **Security Service** | Rôles, permissions (`USER_*`, `ACCOUNT_OPERATION_*`, `SESSION_*`, `PREFERENCES_*`, `PROFESSIONAL_*`, `CERTIFICATION_VERIFY`, `STORAGE_*`, `DIRECTORY_*`) et politiques d'autorisation. | Aucune table de rôles ni `enum Role` faisant autorité dans Identity Service. |
| **Project Management Service** | Organisations, invitations, appartenances et projets. | Aucune clé étrangère SQL ni jointure inter-bases ; découplé via `ProjectMembershipService`. |
| **Notification Service** | Livraison effective des notifications et canaux. | Contrôlé en coordination via `NotificationPreferenceService` ; les catégories sécurité obligatoires ne peuvent pas être désactivées côté Identity. |

---

## 2. Fonctionnalités et exigences (Périmètre MVP)

### 2.1 Catalogue fonctionnel (`MVP-01` → `MVP-10`)

| Lot | Fonctionnalités couvertes | Exigences associées |
|---|---|---|
| **MVP-01 — Création administrative** | Création d'une identité ASPEN par un acteur autorisé (`USER_CREATE`) en statut initial `PENDING_VERIFICATION` avec email normalisé (`strip` + minuscules). | `IDM-FR-001`, `IDM-FR-003`, `IDM-FR-004`, `IDM-FR-006` |
| **MVP-02 — Liaison Keycloak sans mot de passe** | Création du compte Keycloak avec attribut `aspenIdentityId`, envoi de l'action `VERIFY_EMAIL`, persistance unique de `keycloakUserId` sans mot de passe. | `IDM-FR-002`, `IDM-FR-005`, `IDM-FR-007` |
| **MVP-03 — Activation après vérification email** | Confirmation à la demande auprès de Keycloak (`emailVerified == true`) faisant passer l'identité de `PENDING_VERIFICATION` à `ACTIVE`. | `IDM-FR-006`, `DEC-OPEN-01` |
| **MVP-04 — Consultation profil (`/me`)** | Consultation de sa propre identité résolue par le claim `sub` du JWT Keycloak, réservée aux comptes `ACTIVE`. | `IDM-FR-010`, `IDM-FR-014`, `DEC-CONF-08` |
| **MVP-05 — Modification profil & email** | Modification partielle (`firstName`, `lastName`, `phoneNumber`), gestion des coordonnées complémentaires (`user_contact`) et changement d'email via Keycloak avec conservation de l'email actif (`pending_email`) jusqu'à vérification. | `IDM-FR-011`, `IDM-FR-012`, `IDM-FR-014`, `DEC-OPEN-05`, `DEC-OPEN-07` |
| **MVP-06 — Administration & consultation** | Lecture d'une identité tierce (`USER_READ`) et recherche paginée bornée (`size <= 100`, filtres `status`, `accountType`, `email`, tri sécurisé) (`USER_LIST`). | `IDM-FR-013` |
| **MVP-07 — Cycle de vie du compte** | Suspension avec motif (`USER_SUSPEND`), réactivation (`USER_ENABLE`), désactivation (`USER_DISABLE`), suppression logique en mode **SAFE DELETE** sans effacement physique (`USER_DELETE` → `DELETED` + `deleted_at`) et révocation des sessions Keycloak. | `IDM-FR-020` → `IDM-FR-024`, `DEC-CONF-07` |
| **MVP-08 — Journal d'audit sans secrets** | Traçabilité des actions sensibles (succès en `REQUIRED`, échecs en `REQUIRES_NEW`) dans `audit_entry` (`JSONB`) avec expurgation des clés sensibles et jetons `Bearer`/JWT. | §12, `AuditDataSanitizer` |
| **MVP-09 — Opérations & reprise contrôlée** | Suivi `account_operation` avec clé d'idempotence (`Idempotency-Key` + `request_hash`), backoff exponentiel, consultation admin (`ACCOUNT_OPERATION_READ`) et relance verrouillée (`FOR UPDATE SKIP LOCKED`, `ACCOUNT_OPERATION_RETRY`). | §12, §17, `DEC-OPEN-02` |
| **MVP-10 — API, Observabilité & Sécurité** | Contrat REST `/api/v1` documenté OpenAPI 3 (`bearerAuth`), erreurs normalisées `{timestamp, status, code, message, path, traceId}`, corrélation `X-Correlation-Id`, métriques Micrometer/Prometheus. | §26–§32 |

### 2.2 Machine à états du cycle de vie (`AccountStatus`)

```mermaid
stateDiagram-v2
    [*] --> PENDING_VERIFICATION : Création identité (USER_CREATE)
    PENDING_VERIFICATION --> ACTIVE : Vérification email Keycloak confirmée
    PENDING_VERIFICATION --> DISABLED : Désactivation admin (USER_DISABLE)
    PENDING_VERIFICATION --> DELETED : SAFE DELETE (USER_DELETE)

    ACTIVE --> SUSPENDED : Suspension + motif (USER_SUSPEND)
    ACTIVE --> DISABLED : Désactivation admin (USER_DISABLE)
    ACTIVE --> DELETED : SAFE DELETE (USER_DELETE)

    SUSPENDED --> ACTIVE : Réactivation admin (USER_ENABLE)
    SUSPENDED --> DISABLED : Désactivation admin (USER_DISABLE)
    SUSPENDED --> DELETED : SAFE DELETE (USER_DELETE)

    DISABLED --> ACTIVE : Réactivation admin (USER_ENABLE)
    DISABLED --> DELETED : SAFE DELETE (USER_DELETE)

    DELETED --> ACTIVE : Réactivation dans période de grâce P30D (USER_ENABLE)
    DELETED --> ANONYMIZED : Post-MVP après expiration grâce (cible)
```

> Les états `EXPIRED` et `REVOKED` (comptes invités), les comptes techniques de service, les fusions de comptes et la gestion des mots de passe/JWT sont hors périmètre. Conformément à `DEC-MOD-01`, les nouveaux modules fonctionnels sont intégrés incrémentalement de `I7` à `I11`.

### 2.3 Nouveaux modules (`I7` → `I11`, PRD Nouvelles Fonctionnalités v1.0)

| Incrément | Module | Périmètre & état | Exigences |
|---|---|---|---|
| **I7** *(Livré)* | **`session`** | Projection `user_session`/`session_event`, consultation `/me` & `/me/current` via `sid`, révocation unitaire/autres/admin après confirmation Keycloak, polling événements & réconciliation 60 min avec verrou PostgreSQL (`pg_try_advisory_lock`), purge automatique `P90D`. | `SES-001`..`020` |
| **I8** *(Livré)* | **`preferences`** | Langue préférée, préférences de notification (`SECURITY_ALERTS` obligatoire non désactivable), coordination `NotificationPreferenceService`, visibilité par champ (`VisibilityFieldKey`, défaut `PRIVATE`, contextes `PRIVATE`/`ORGANIZATION`/`PROJECT`). | `PRE-001`..`014` |
| **I9** *(Livré)* | **`professional`** | 10 tables (profil général, catalogues seedés `skill`/`language` + compétences custom, expériences, certifications déclaré vs vérifié + `CERTIFICATION_VERIFY`, formations, disponibilités append-oriented, liens HTTP/HTTPS, archivage vs suppression logique). | `PRO-001`..`017` |
| **I10** *(Livré)* | **`storage`** | Photo de profil et justificatifs (métadonnées `profile_file`, `@Version` optimiste, validation MIME/taille/nom, URLs pré-signées via `ObjectStorageService`, aucun binaire en base, suivi `account_operation`, lien unidirectionnel vers `ProfessionalService`). | `STO-001`..`015` |
| **I11** *(Livré)* | **`directory`** | Recherche multi-critères bornée, composition batch Identity + Professional + Preferences + Storage sans N+1, filtrage `PRIVATE` et non-inférence, vérification contextuelle PM Service fail-closed (`POST /api/v1/memberships/verify`), dégradation sûre (`DIR-015`) et audit `DIRECTORY_*` (`DEC-DIR-01`). | `DIR-001`..`015` |

---

## 3. Modèle de données — Entités et relations (`identity_db`)

Le schéma PostgreSQL géré par Flyway (`V1` → `V9`, `ddl-auto=validate`) comprend actuellement **20 tables** (5 tables socle MVP `V1–V5` + 15 tables issues de `I7–I10` `V6–V9`), sans aucune clé étrangère vers d'autres bases ASPEN :

```mermaid
erDiagram
    USER_IDENTITY ||--o{ USER_CONTACT : "possède (0..N)"
    USER_IDENTITY ||--o{ ACCOUNT_LIFECYCLE_HISTORY : "historise (1..N)"
    USER_IDENTITY ||--o{ ACCOUNT_OPERATION : "trace (0..N)"

    USER_IDENTITY {
        uuid id PK
        varchar keycloak_user_id UK "nullable avant liaison"
        varchar email UK "normalisé lower+trim"
        varchar pending_email "email en attente vérif"
        boolean email_verified
        varchar first_name
        varchar last_name
        varchar phone_number "source unique tel principal"
        varchar status "CHECK AccountStatus"
        varchar account_type "STANDARD | ADMIN"
        timestamptz created_at
        timestamptz updated_at
        timestamptz deleted_at "SAFE DELETE"
        timestamptz anonymized_at
    }

    USER_CONTACT {
        uuid id PK
        uuid user_id FK
        varchar contact_type "PHONE | ALTERNATE_EMAIL"
        varchar contact_value
        boolean is_primary
        timestamptz verified_at
        timestamptz created_at
        timestamptz updated_at
    }

    ACCOUNT_LIFECYCLE_HISTORY {
        uuid id PK
        uuid user_id FK
        varchar previous_status "nullable à la création"
        varchar new_status
        varchar reason
        varchar changed_by
        timestamptz changed_at
        varchar correlation_id
    }

    ACCOUNT_OPERATION {
        uuid id PK
        uuid user_id FK "nullable"
        varchar operation_type "CREATE_IDENTITY | CHANGE_EMAIL | ..."
        varchar target_system "KEYCLOAK | SECURITY_SERVICE | PROJECT_SERVICE"
        varchar target_status "nullable"
        varchar status "PENDING | PROCESSING | COMPLETED | FAILED | CANCELLED"
        integer attempt_count "CHECK >= 0"
        varchar idempotency_key "UNIQUE avec operation_type"
        varchar request_hash "SHA-256"
        varchar correlation_id
        varchar last_error_code
        varchar last_error_message
        timestamptz created_at
        timestamptz updated_at
        timestamptz next_retry_at
        timestamptz completed_at
    }

    AUDIT_ENTRY {
        uuid id PK
        varchar actor_id
        varchar actor_type "USER | SERVICE | SYSTEM"
        varchar action
        varchar target_type
        varchar target_id
        varchar result "SUCCESS | FAILURE"
        varchar reason
        jsonb before_data "expurgé sans secrets"
        jsonb after_data "expurgé sans secrets"
        varchar correlation_id
        timestamptz created_at
    }
```

### Contraintes & Indexation clés
- **`user_identity`** : `UNIQUE (email)`, `UNIQUE (keycloak_user_id)`, `CHECK (email = LOWER(BTRIM(email)))`, `CHECK (pending_email IS NULL OR pending_email = LOWER(BTRIM(pending_email)))`, index sur `status` et `created_at`.
- **`user_contact`** : `UNIQUE (user_id, contact_type, contact_value)`, FK `user_id → user_identity(id)`, index sur `user_id`.
- **`account_lifecycle_history`** : FK `user_id → user_identity(id)`, index `(user_id, changed_at)`.
- **`account_operation`** : FK `user_id → user_identity(id)`, `UNIQUE (operation_type, idempotency_key)`, `CHECK (attempt_count >= 0)`, index `(status, next_retry_at)`.
- **`audit_entry`** : index `(target_type, target_id, created_at)`, snapshots `JSONB` strictement filtrés par liste blanche.
- **`V6` — `session`** : `user_session` (`keycloak_session_id` unique, `ip_address INET`, `status CHECK`) et `session_event` (`external_event_id` unique, `metadata JSONB`, `ip_address INET`).
- **`V7` — `preferences`** : `user_preferences` (`user_identity_id` unique, `notification_settings JSONB`) et `user_field_visibility` (`UNIQUE (user_identity_id, field_key)`, `visibility CHECK`).
- **`V8` — `professional`** : `user_professional_profile`, `skill` (seed + custom), `user_skill`, `user_professional_experience` (`is_current_role`, `end_date >= start_date`), `certification` (`expires_at >= obtained_at`), `user_education`, `language` (seed ISO), `user_language`, `user_availability_history` (`current_entry`, `allocation_percent 0..100`), `user_professional_link`.
- **`V9` — `storage`** : `profile_file` (`object_key` unique non exposé, `size_bytes > 0`, `version` optimiste, `idempotency_key` unique, index `(user_identity_id, deleted_at, category)` et `(status, expires_at)`) et extension des contraintes `account_operation` (`FILE_UPLOAD_INIT`, `FILE_DELETE`, `OBJECT_STORAGE`).

---

## 4. Architecture globale du système

### 4.1 Architecture macro-système et flux réseau

```mermaid
flowchart LR
    Client["Client Web / Mobile / Admin"]
    KC["Keycloak\n(OIDC / JWKS / Admin API)"]
    SEC["Security Service\n(POST /api/v1/authorize)"]
    PM["Project Management Service\n(Contrat ProjectMembershipService)"]
    NOTIF["Notification Service\n(Contrat NotificationPreferenceService)"]
    ID["ASPEN Identity Service\n(Spring Boot 4.2 · /api/v1)"]
    DB[("PostgreSQL 16\nidentity_db (Flyway V1–V11)")]
    OBS["Prometheus / Actuator\n(/actuator/{health,prometheus})"]

    Client -- "Bearer JWT + REST/JSON" --> ID
    Client -. "Login / Mots de passe / Vérif email" .-> KC
    ID -- "Validation signature/iss/aud/exp (JWKS)" --> KC
    ID -- "Admin REST client_credentials\n(hors tx SQL)" --> KC
    ID -- "Décision RBAC fail-closed (RestClient)" --> SEC
    ID -- "Vérif contexte fail-closed (`I11`)" --> PM
    ID -. "Sync préférences notification (hors tx)" .-> NOTIF
    ID -- "JPA / HikariCP (UTF-8 / UTC)" --> DB
    OBS -- "Scrape JWT / Sondes" --> ID
```

### 4.2 Coordination sans transaction distribuée (Modèle 3 étapes)

Pour garantir la cohérence entre PostgreSQL et Keycloak sans 2PC :
1. **Transaction SQL courte 1** : persistance de l'état initial (`user_identity` en `PENDING_VERIFICATION` ou opération en `PROCESSING`) + `account_operation` portant la clé d'idempotence et le `request_hash`.
2. **Appel externe hors transaction SQL** : exécution REST vers Keycloak avec timeouts explicites (`3s` connexion / `5s` lecture) et attribut `aspenIdentityId`.
3. **Transaction SQL courte 2** : liaison/transition locale, clôture `COMPLETED` et audit `SUCCESS` — ou en cas d'échec, marquage `FAILED` + backoff `next_retry_at` + audit `REQUIRES_NEW`, avec reprise idempotente verrouillée par `SELECT ... FOR UPDATE SKIP LOCKED`.

### 4.3 Exigences non fonctionnelles de sécurité & résilience
- **Stateless & Zéro secret** : aucune session HTTP, CSRF désactivé, `multipart` désactivé, aucun secret dans Git ni dans les logs ou `audit_entry`.
- **Fail-closed** : indisponibilité de `Security Service` → `503 DEPENDENCY_UNAVAILABLE` (jamais d'autorisation par défaut) ; compte local ≠ `ACTIVE` → `403 PERMISSION_DENIED` sur endpoints protégés.
- **Anti mass-assignment & pagination bornée** : DTOs distincts création/modification/réponse ; taille de page bornée à `100` côté serveur ; champs de tri validés sur liste blanche.

---

## 5. Technologies et dépendances utilisées

| Catégorie | Technologie / Artefact | Version | Rôle dans le projet |
|---|---|---|---|
| **Langage & Runtime** | Java (`maven.compiler.release`) | `25` | Langage principal et records Java. |
| **Framework** | `spring-boot-starter-parent` | `4.2.0` | Socle applicatif, DI, profils (`local`, `test`, `prod`). |
| **Web REST & Validation** | `spring-boot-starter-webmvc`, `spring-boot-starter-validation` | `4.2.0` | API REST `/api/v1`, validation Jakarta (`@Valid`). |
| **Sécurité** | `spring-boot-starter-security`, `spring-boot-starter-oauth2-resource-server` | `4.2.0` | Resource Server JWT Keycloak, `@PreAuthorize`, filtres JSON 401/403. |
| **Persistance & Migrations** | `spring-boot-starter-data-jpa`, `postgresql`, `spring-boot-starter-flyway`, `flyway-database-postgresql` | `4.2.0` / PG `16` | ORM Hibernate (`ddl-auto=validate`, `open-in-view=false`) et migrations versionnées `V1`–`V11`. |
| **Mapping & Productivité** | `mapstruct` / `mapstruct-processor`, `lombok`, `lombok-mapstruct-binding` | `1.6.3` / `1.18.48` / `0.2.0` | Mapping DTO ↔ Entité généré à la compilation. |
| **Documentation API** | `springdoc-openapi-starter-webmvc-ui` | `3.2.1` | Spécification OpenAPI `/api-docs` et Swagger UI. |
| **Observabilité** | `spring-boot-starter-actuator`, `micrometer-registry-prometheus` | `4.2.0` | Health probes, métriques JVM/HikariCP/métier `aspen.*`, `/actuator/prometheus`. |
| **Tests & Contrats** | `spring-boot-starter-test`, `*-webmvc-test`, `*-security-test`, `*-oauth2-resource-server-test`, `spring-boot-testcontainers`, `testcontainers-postgresql`, `wiremock-standalone` | `4.2.0` / `3.13.0` | Tests unitaires (Mockito), persistance PostgreSQL réelle, JWT RS256 signés et stubs HTTP WireMock (`106` tests). |
| **Qualité & Build** | `spotless-maven-plugin` (`google-java-format` `1.27.0`), `jacoco-maven-plugin`, `maven-compiler-plugin` | `2.44.5` / `0.8.14` / `3.14.1` | Formatage automatique Java, mesure de couverture (`79,9 %` lignes / `54,0 %` branches) et packaging JAR exécutable. |
| **Conteneurisation locale** | Docker Compose (`postgres:16-alpine`) | — | Base PostgreSQL locale reproductible configurée en UTC. |

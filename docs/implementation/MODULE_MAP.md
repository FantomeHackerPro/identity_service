# Cartographie des Modules — ASPEN Identity Service

> Source vérifiée : [`CODEBASE_INDEX.json`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/CODEBASE_INDEX.json)  
> Package racine : `fr.ece.identity_service` · **239** classes Java de production · **50** fichiers de test/support (**152** `@Test`/`@ParameterizedTest`, **0** `@Disabled`) · **11** contrôleurs REST (**79** opérations) · **20** tables PostgreSQL (**9** migrations Flyway `V1`–`V9`).

---

## 1. Modules fonctionnels & techniques existants

| Module (`fr.ece.identity_service.*`) | Fichiers Java | Contrôleur(s) & Endpoints | Entités / Tables PostgreSQL | Rôle & Capacités à préserver | Orientation PRD incrémental |
|---|---:|---|---|---|---:|
| **`identity`** | 19 | `UserIdentityRestController` (4), `UserContactRestController` (3) | `UserIdentity` (`user_identity`), `UserContact` (`user_contact`) | Identité UUID ASPEN, profil `/me`, recherche admin paginée, coordonnées | **EXTEND / FIX** (`username`, `accountType`, `@Version`, catalog) |
| **`account`** | 22 | `AccountOperationRestController` (4), `AccountLifecycleRestController` (4), `AdminAccountOperationRestController` (2), `InternalPermissionsRestController` (1) | `AccountOperation` (`account_operation`), `AccountLifecycleHistory` (`account_lifecycle_history`) | Création 3 étapes + idempotence, cycle de vie SAFE DELETE `P30D`, reprise `FOR UPDATE SKIP LOCKED`, changement email `pending_email`, sync `permissions` | **EXTEND / FIX** (Outbox worker, email idempotence/TTL, 3 dimensions d'état, Saga suppression, Step-Up, Recovery) |
| **`keycloak`** | 7 | *(aucun contrôleur HTTP)* | *(aucune table)* | Client Admin REST Keycloak (`client_credentials`), CRUD users, `updateUserAttributes`, sessions, events | **EXTEND** (client separation, polling checkpoint, MFA/federation metadata, native bypass guards) |
| **`audit`** | 6 | *(aucun contrôleur HTTP)* | `AuditEntry` (`audit_entry`) | Traçabilité JSONB `REQUIRED`/`REQUIRES_NEW`, expurgation secrets via `AuditDataSanitizer` | **EXTEND** (catalogue, rétention/purge contrôlée, corrélation interservices) |
| **`session`** | 18 | `SessionRestController` (9) | `UserSession` (`user_session`), `SessionEvent` (`session_event`) | Projection sessions (`sid`, IP `INET`), révocation unitaire/autres/admin, polling/réconciliation `pg_try_advisory_lock`, purge `P90D` | **EXTEND / FIX** (Security-First avant révocation, Inbox events, fraîcheur/révocation JWT) |
| **`preferences`** | 17 | `PreferencesRestController` (6) | `UserPreferences` (`user_preferences`), `UserFieldVisibility` (`user_field_visibility`) | Langue préférée, notifications (`SECURITY_ALERTS` obligatoire), visibilité par `VisibilityFieldKey`, batch `IN (ids)` | **KEEP / VERIFY** |
| **`professional`** | 50 | `ProfessionalRestController` (33) | 10 tables (`V8`: `user_professional_profile`, `skill`, `user_skill`, `user_professional_experience`, `certification`, `user_education`, `language`, `user_language`, `user_availability_history`, `user_professional_link`) | Profil pro, catalogues seedés + custom, certifications (`DECLARED`/`VERIFIED`), disponibilités, batch sans N+1 | **KEEP / VERIFY** |
| **`storage`** | 11 | `ProfileFileRestController` (10) | `ProfileFile` (`profile_file`, `@Version`) | Métadonnées fichiers, MIME/taille/nom, URLs pré-signées via `ObjectStorageService`, lien unidirectionnel vers `ProfessionalService` | **KEEP / VERIFY** |
| **`directory`** | 7 | `DirectoryRestController` (3) | *(aucune table — composition batch)* | Recherche multi-critères bornée, filtrage `PRIVATE`, non-inférence, vérification PM fail-closed | **KEEP / VERIFY** |
| **`integration/*`** | 27 | *(aucun contrôleur HTTP)* | *(aucune table)* | Clients REST : `security/` (`AuthorizationServiceProvider`, `SecurityServiceClientProvider`, `PermissionCode`), `project/` (`ProjectMembershipServiceProvider`), `notification/`, `objectstorage/` | **EXTEND** (Circuit Breaker / Bulkhead, contrats Security/PM) |
| **`configs`** | 31 | *(transverse)* | *(transverse)* | `SecurityConfig`, `AudienceJwtValidator`, `ActiveAccountFilter`, `SelfServiceEndpoints`, `GlobalExceptionHandler`, `CorrelationIdFilter`, `BearerTokenPropagationInterceptor`, `OpenApiConfig`, `SecurityClientConfiguration`, `SchedulingConfig`, `@ConfigurationProperties` | **EXTEND / FIX** (profil explicite, audience, JWKS 503 vs 401, classification endpoints, Actuator, RFC 9457) |
| **`enums`** | 23 | *(transverse)* | *(transverse)* | `AccountStatus`, `AccountType`, `OperationType`, `TargetSystem`, `OperationStatus`, `VisibilityFieldKey`, `Decision`, `ScopeType`, `ReasonCode`, etc. | **EXTEND** (nouveaux statuts/types si requis par INC-01..05) |

---

## 2. Migrations Flyway existantes (`V1` → `V9`, 20 tables)

| Version | Fichier SQL | Tables créées / modifiées |
|---|---|---|
| `V1` | [`V1__init_baseline.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V1__init_baseline.sql) | Initialisation baseline |
| `V2` | [`V2__create_user_identity.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V2__create_user_identity.sql) | `user_identity` |
| `V3` | [`V3__create_account_lifecycle_and_operation.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V3__create_account_lifecycle_and_operation.sql) | `account_lifecycle_history`, `account_operation` |
| `V4` | [`V4__create_user_contact_and_email_change_op.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V4__create_user_contact_and_email_change_op.sql) | `user_contact` (+ extension `user_identity.pending_email` / `account_operation`) |
| `V5` | [`V5__create_audit_entry_and_operation_retry_support.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V5__create_audit_entry_and_operation_retry_support.sql) | `audit_entry` (+ `target_status` sur `account_operation`) |
| `V6` | [`V6__create_session_tables.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V6__create_session_tables.sql) | `user_session`, `session_event` |
| `V7` | [`V7__create_preferences_tables.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V7__create_preferences_tables.sql) | `user_preferences`, `user_field_visibility` |
| `V8` | [`V8__create_professional_tables.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V8__create_professional_tables.sql) | 10 tables `professional` + seed `skill` & `language` |
| `V9` | [`V9__create_storage_tables.sql`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/resources/db/migration/V9__create_storage_tables.sql) | `profile_file` |

> **Règle absolue (`NR-ID-037`, `DEV-AI-05`, `AGENTS.md §5`)** : ne jamais modifier `V1`–`V9`. Toute nouvelle migration commence à **`V10__...`**.

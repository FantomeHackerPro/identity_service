# INDEX DE RÉFÉRENCE — ASPEN Identity Service

> Document d'indexation maintenu à jour à chaque incrément (I0–I11 livrés).

---

## 1. Hiérarchie documentaire et autorité

| Document | Rôle | Autorité |
|---|---|---|
| `docs/PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md` | **QUOI construire (I7–I11)** : spécification des 5 nouveaux modules (`Session`, `Preferences`, `Professional`, `Storage`, `Directory`). | **Autorité primaire** pour les incréments `I7`–`I11` dans l'ordre validé par `docs/New module.md`. |
| `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` | **QUOI construire (socle I0–I6)** : exigences `IDM-FR-*`, codes d'erreur §28, conventions données §25. | **Autorité primaire (socle livré)** + conventions transverses §25/§28 *(§16 remplacé par Architecture)*. |
| `docs/DOCUMENTATION_architecture_spring_boot.md` | **COMMENT organiser le code** : modules fonctionnels, couches, dépendances, nommage, squelettes. | **Autorité primaire** sur l'architecture logicielle interne, le découpage en packages, les règles de dépendance et le nommage. |
| `docs/DOCUMENTATION_securite_spring_boot.md` | **Bonnes pratiques de sécurité** pour API REST Spring Boot. | **Autorité secondaire / partielle** : seule la **partie générique** s'applique (stateless, CSRF off, 401/403 JSON, `@EnableMethodSecurity`, CORS restrictif, secrets hors Git, pas de secrets dans les logs, tests 401/403). Tout ce qui concerne `auth`, `jjwt`, génération/refresh de JWT, `BCrypt`, `UserDetailsService`, `Role` enum et `/api/auth/*` est **exclu** par le PRD et les arbitrages. |
| `docs/workflow_1.markdown` & `docs/New module.md` | Cadrage d'exécution, arbitrages initiaux et ordre validé `I7`–`I11`. | **Guides d'exécution et d'arbitrage** (avec `docs/DECISIONS.md`). |

---

## 2. Règles clés extraites par document

### 2.1 PRD (`docs/PRD_ASPEN_Identity_Service_MVP_v1.md`)

- **Mission & Frontières (§1, §3, §4)** :
  - Identity Service détient l'identifiant ASPEN (`UUID`), le profil, les coordonnées, l'état applicatif et la traçabilité.
  - **Keycloak** est propriétaire de l'authentification, des mots de passe, des sessions et de l'émission des tokens (aucun mot de passe/secret utilisateur dans `identity_db`).
  - **Security Service** est propriétaire des rôles, permissions et politiques d'autorisation.
  - **Project Management Service** est propriétaire des organisations, invitations, appartenances et projets (aucune FK ni jointure SQL inter-services).
  - Pas de transaction distribuée entre PostgreSQL et services externes ; opérations rejouables idempotentes ; échanges REST/JSON versionnés.
- **Périmètre MVP vs Différé (§5, §6, §22, §24)** :
  - MVP (`MVP-01` à `MVP-10`) : création admin, liaison Keycloak, activation après vérification email, `/me` (consultation + modification autorisée), changement email séparé, administration minimale (recherche/liste/détail), cycle de vie (`PENDING_VERIFICATION`, `ACTIVE`, `SUSPENDED`, `DISABLED`, `DELETED`, `ANONYMIZED`), audit, suivi des opérations (`account_operation`), API OpenAPI documentée/versionnée.
  - Tables MVP uniquement (§22) : `user_identity`, `user_contact`, `account_lifecycle_history`, `account_operation`, `audit_entry` (`user_preferences` = Option MVP, différée sans confirmation explicite).
  - Aucune table V1.x/V2+ (`UserProfessionalProfile`, `Skill`, `ProfileFile`, `GuestAccountProfile`, etc.) ne doit être créée prématurément (§6, §21, §24).
- **Exigences fonctionnelles (§8–§12)** :
  - `IDM-FR-001..007` (§8) : UUID ASPEN immuable ; `keycloakUserId` distinct ; email normalisé avant unicité ; permission `USER_CREATE` ; coordination Keycloak/PostgreSQL récupérable ; statut initial `PENDING_VERIFICATION` ; zéro mot de passe stocké.
  - `IDM-FR-010..014` (§9) : `/me` résolu depuis le claim `sub` du JWT validé ; modification limitée aux champs autorisés (prénom, nom, téléphone) ; changement d'email via workflow Keycloak distinct ; consultation tierce soumise à permission ; aucune fuite de champs internes.
  - `IDM-FR-020..024` (§10) : suspension avec motif ; réactivation (sans restaurer les anciennes sessions) ; désactivation/réactivation auditée ; suppression logique sans effacement physique implicite ; révocation des sessions Keycloak traçable/récupérable. `EXPIRED` et `REVOKED` hors MVP.
  - Administration (§11) & Audit/Opérations (§12) : liste paginée filtrable, détail admin, reprise contrôlée des opérations, aucune gestion de rôles ; audit complet (`actorId`, `actorType`, `action`, `targetType`, `targetId`, `result`, `correlationId`) sans secrets ni tokens ; rétention configurable (3 ans proposés, à confirmer).
- **Architecture technique, Workflow & Fiabilité (§13–§20)** :
  - Stack (§13) : Java 25, Spring Boot, Maven, PostgreSQL (`identity_db`), Spring Data JPA, Flyway, Keycloak/OIDC, Spring Security OAuth2 Resource Server, Jakarta Validation, MapStruct, Springdoc OpenAPI, Actuator + Micrometer, JUnit 5, Mockito, Testcontainers, JaCoCo, Spotless.
  - Workflow Keycloak (§17) : appel HTTP hors transaction SQL ; persistance intermédiaire et réconciliation si Keycloak réussit mais PostgreSQL échoue.
  - Sécurité (§19) : valider signature, `iss`, `aud`, `exp` ; JWT valide ≠ autorisation ; moindre privilège ; secrets hors Git ; HTTPS hors local ; anti mass-assignment ; pagination bornée ; logs sans `Authorization`/tokens/secrets.
  - Erreurs & fiabilité (§20, §28) : `@RestControllerAdvice` centralisant `{timestamp, status, code, message, path, traceId}` ; codes HTTP `400/401/403/404/409/502-503/500` et codes stables (`VALIDATION_ERROR`, `AUTHENTICATION_REQUIRED`, `PERMISSION_DENIED`, `IDENTITY_NOT_FOUND`, `EMAIL_ALREADY_EXISTS`, `INVALID_STATE_TRANSITION`, `DEPENDENCY_UNAVAILABLE`, `INTERNAL_ERROR`) ; timeouts explicites ; retries bornés avec backoff uniquement sur erreurs transitoires.
- **Modèle de données (§21, §23, §25)** :
  - UUID PK, `TIMESTAMPTZ` UTC, `snake_case` SQL, `created_at`/`updated_at`, `NOT NULL`/`UNIQUE`/`CHECK` explicites.
  - Index clés (§25) : `status`, `email`, `(user_id, changed_at)` sur `account_lifecycle_history`, `(status, next_retry_at)` sur `account_operation`, `(target_type, target_id, created_at)` sur `audit_entry`, `CHECK (attempt_count >= 0)`.
- **API (§26–§28)** : Base path `/api/v1`, JSON, ISO-8601 UTC, pagination (`page`, `size`, `sort`) bornée serveur, `PATCH` partiel.
- **Qualité, Tests, Observabilité, Exploitation (§29–§34)** :
  - `ddl-auto=validate`, Flyway immutable (jamais réécrire une migration appliquée), `open-in-view=false`, pas de N+1/EAGER systématique, pas de Redis/Kafka/RabbitMQ/Kubernetes au MVP (§32–§33).
  - Incréments I0 à I6 (§34) et Critères de sortie MVP (§30).

### 2.2 Architecture Spring Boot (`docs/DOCUMENTATION_architecture_spring_boot.md`)

- **Organisation modulaire (§1, §2, §3)** :
  - Packages par **module fonctionnel** (minuscules, singulier) + packages transverses `configs` et `enums` (aucune logique métier dans `configs`).
  - Structure interne standard d'un module (§4) : `entities/`, `repository/`, `dtos/{request,response}/`, `controllers/api/` *(arbitré sans `web`)*, `mapper/`, `services/`, `services/providers/`.
- **Flux & Dépendances (§5, §6, §10)** :
  - Flux strict : `Controller` → `Service` (interface) → `ServiceProvider` (`@Service`, `@Transactional`) → `Mapper` / `Repository`.
  - Un contrôleur reste fin, manipule uniquement des DTOs et ne touche jamais un `Repository` ou une `@Entity`.
  - Un module n'appelle **jamais** le `Repository` d'un autre module : il passe par son interface `Service`. Aucune dépendance circulaire.
  - MapStruct (`componentModel = "spring"`) centralise les conversions DTO ↔ Entité.
- **Nommage (§7, §8)** : `<Entité>Repository`, `<Entité><Action>Request`, `<Entité>Response`, `<Entité>Mapper`, `<Entité>Service`, `<Entité>ServiceProvider`, `<Entité>RestController`.

### 2.3 Sécurité Spring Boot (`docs/DOCUMENTATION_securite_spring_boot.md` — partie générique uniquement)

- **Conservé** :
  - API sans état `SessionCreationPolicy.STATELESS` et CSRF désactivé (§7.4, p. 8–9).
  - `@EnableWebSecurity` + `@EnableMethodSecurity` avec `@PreAuthorize` (§7.4 p. 8, §8 p. 10).
  - Réponses JSON normalisées pour `401` (`AuthenticationEntryPoint`) et `403` (`AccessDeniedHandler`) (§9, p. 11).
  - Routes publiques listées explicitement + `anyRequest().authenticated()` ; jamais de `permitAll()` global (§7.4 p. 9, §14 p. 13).
  - CORS configuré par liste explicite d'origines autorisées, jamais `*` avec credentials (§11, p. 12).
  - Secrets externalisés hors Git, validation stricte `@Valid`, logs sans tokens/mots de passe, messages d'échec d'authentification génériques (§5 p. 4, §9 p. 11, §11 p. 12).
  - Tests d'intégration sécurité 401/403 (§12, p. 12).
- **Exclu (arbitrage Keycloak + Security Service)** : §1–§4 (`jjwt`, refresh token en base), §6 (`login`/`refresh`/`logout`), §7.1–§7.3 (`JwtService`, `UserDetailsService`, `JwtAuthenticationFilter`), `PasswordEncoder`/`BCrypt`, §8 (`enum Role`), §10 (stockage client).

---

## 3. Matrice de traçabilité MVP (Annexe A du PRD enrichie)

| Exigence / Lot | Description synthétique | Module(s) cible(s) | Endpoint(s) / Composant(s) | Tests prévus | Incrément | Statut |
|---|---|---|---|---|---|---|
| **Socle technique** | Boot, Flyway, Actuator health, OpenAPI, erreurs JSON, CorrelationId, Security 401/403 | `configs` | `/actuator/health`, `/api-docs`, `GlobalExceptionHandler`, `SecurityConfig` | `ApplicationTests`, `FlywayMigrationTest`, `SecurityFoundationTest`, `AudienceJwtValidatorTest`, `CorrelationIdFilterTest`, `GlobalExceptionHandlerTest` | I0 | Terminé (`mvn verify` 17/17 vert) |
| **IDM-FR-001, 003, 006** | UUID ASPEN immuable, normalisation email, statut initial `PENDING_VERIFICATION` | `identity`, `enums` | `UserIdentity`, `UserIdentityService`, `UserIdentityServiceProvider`, `UserIdentityMapper`, `UserIdentityRepository`, `AccountStatus`, `AccountType`, `V2__create_user_identity.sql` | `UserIdentityServiceProviderTest`, `UserIdentityRepositoryIntegrationTest` | I1 | Terminé (`mvn verify` 37/37 vert) |
| **IDM-FR-002, 004, 005, 007** | Création contrôlée (`USER_CREATE`), liaison `keycloakUserId`, sans mot de passe, compensation/opérations | `identity`, `account`, `keycloak`, `integration` | `POST /api/v1/identities` (`AccountOperationRestController`), `KeycloakAdminService`, `AccountOperationService`, `SecurityDecisionService`, `V3__create_account_lifecycle_and_operation.sql` | `AccountOnboardingIntegrationTest`, `AccountOperationServiceProviderTest`, `AccountOperationRepositoryIntegrationTest`, `KeycloakAdminServiceProviderTest`, `SecurityDecisionServiceProviderTest` | I1 / I2 | Terminé (`mvn verify` 49/49 vert) |
| **MVP-03** | Passage `PENDING_VERIFICATION` → `ACTIVE` après confirmation vérification email | `account`, `keycloak`, `audit` | `POST /api/v1/identities/{id}/email-verification/confirmation`, `EmailVerificationConfirmationService`, `AccountLifecycleHistory`, `AuditService` | `AccountOnboardingIntegrationTest`, `AdminAccountOperationIntegrationTest` (transition `emailVerified` false/true, historique, audit, déblocage `/me`) | I2 / I5 | Terminé (`mvn verify` 70/70 vert) |
| **IDM-FR-010, 011, 014** | Consultation et modification profil `/me` via `sub`, coordonnées complémentaires, anti mass-assignment, DTO limités | `identity`, `enums` | `GET/PATCH /api/v1/identities/me`, `GET/POST/DELETE /api/v1/identities/me/contacts`, `UserContact`, `V4__create_user_contact_and_email_change_op.sql` | `ProfileAndEmailChangeIntegrationTest`, `UserContactServiceProviderTest`, `UserContactRepositoryIntegrationTest`, `UserIdentityServiceProviderTest` | I1 / I3 | Terminé (`mvn verify` 58/58 vert) |
| **IDM-FR-012** | Changement email via workflow Keycloak distinct | `identity`, `account`, `keycloak`, `audit` | `PATCH /api/v1/identities/me/email`, `POST /api/v1/identities/me/email/confirmation`, `EmailChangeService`, `AuditService` | `ProfileAndEmailChangeIntegrationTest` (conservation ancien email, 409/503, confirmation `emailVerified`, audit) | I3 / I5 | Terminé (`mvn verify` 70/70 vert) |
| **IDM-FR-013, MVP-06** | Consultation identité tierce et liste/recherche paginée admin | `identity`, `integration` | `GET /api/v1/identities/{id}`, `GET /api/v1/admin/identities`, `PageResponse` | `AdminLifecycleAndQueryIntegrationTest`, `UserIdentityServiceProviderTest` (pagination bornée, filtres, 403/503) | I4 | Terminé (`mvn verify` 64/64 vert) |
| **IDM-FR-020..024, MVP-07** | Suspension, réactivation, désactivation, suppression logique SAFE DELETE, révocation sessions Keycloak | `account`, `keycloak`, `identity`, `audit` | `POST /api/v1/admin/identities/{id}/{suspension,reactivation,disable}`, `DELETE /api/v1/admin/identities/{id}`, `AccountLifecycleService`, `AuditService` | `AccountLifecycleServiceProviderTest`, `AdminLifecycleAndQueryIntegrationTest`, `AdminAccountOperationIntegrationTest` (transitions, SAFE DELETE, révocation, 409/503, audit) | I4 / I5 | Terminé (`mvn verify` 70/70 vert) |
| **MVP-08, MVP-09** | Traçabilité audit sans secrets, `AccountOperation`, idempotence et reprise admin, contrat PM | `audit`, `account`, `identity`, `integration/project` | `V5__create_audit_entry_and_operation_retry_support.sql`, `AuditService`, `AuditDataSanitizer`, `AdminAccountOperationRestController` (`GET /api/v1/admin/account-operations`, `POST /api/v1/admin/account-operations/{id}/retry`), `ProjectMembershipService` | `AuditDataSanitizerTest`, `AuditServiceIntegrationTest` (succès/échec `REQUIRES_NEW`, expurgation secrets), `AdminAccountOperationIntegrationTest` (filtres, 403/503, double retry concurrent `FOR UPDATE SKIP LOCKED`) | I5 | Terminé (`mvn verify` 70/70 vert) |
| **MVP-10, §30–§32** | Durcissement sécurité, métriques Micrometer/Prometheus, OpenAPI complet, packaging & runbook local | Tous (`configs`, `account`, `keycloak`, `integration/security`, `identity`) | `OpenApiConfig`, `@ApiResponses` REST, compteurs/timers `aspen.*`, `/actuator/{health,metrics,prometheus}`, `docker-compose.yml`, `.env.example`, `docs/RUNBOOK_LOCAL.md` | `ObservabilityAndOpenApiIntegrationTest`, suite complète `mvn verify` (72/72), JaCoCo (`88,8 %` lignes / `56,9 %` branches), Spotless (107 fichiers), packaging JAR | I6 | Terminé (`mvn verify` 72/72 vert) |

---

## 3 bis. Matrice de traçabilité nouveaux modules (I7–I11)

| Exigences | Module(s) | Composant(s) / Migration(s) | Tests prévus | Incrément | Statut |
|---|---|---|---|---|---|
| **SES-001..020** | `session`, `keycloak`, `audit`, `integration/security` | `V6__create_session_tables.sql` (`user_session`, `session_event`), `SessionRestController`, `SessionService`, `SessionSyncService`, extension `KeycloakAdminService`, `SessionLifecycleHook` | `KeycloakAdminServiceProviderTest` (4), `SessionServiceProviderTest` (3), `SessionRepositoryIntegrationTest` (2), `SessionRestControllerIntegrationTest` (3), `ObservabilityAndOpenApiIntegrationTest` | I7 | **Terminé** (`mvn verify` 81/81 vert) |
| **PRE-001..014** | `preferences`, `enums`, `audit`, `integration/notification` | `V7__create_preferences_tables.sql` (`user_preferences`, `user_field_visibility`), `VisibilityFieldKey`, `PreferencesRestController`, `PreferencesService`, `NotificationPreferenceService` | `NotificationPreferenceServiceProviderTest` (2), `PreferencesServiceProviderTest` (3), `PreferencesRepositoryIntegrationTest` (1), `PreferencesRestControllerIntegrationTest` (2), `ObservabilityAndOpenApiIntegrationTest` | I8 | **Terminé** (`mvn verify` 89/89 vert) |
| **PRO-001..017** | `professional`, `preferences`, `enums`, `audit` | `V8__create_professional_tables.sql` (10 tables + seed `skill`/`language`), `ProfessionalRestController`, `ProfessionalService`, `ProfessionalMapper` | `ProfessionalServiceProviderTest` (3), `ProfessionalRepositoryIntegrationTest` (1), `ProfessionalRestControllerIntegrationTest` (2), `ObservabilityAndOpenApiIntegrationTest` | I9 | **Terminé** (`mvn verify` 95/95 vert) |
| **STO-001..015** | `storage`, `professional`, `account`, `audit`, `integration/objectstorage` | `V9__create_storage_tables.sql` (`profile_file`, extension `OperationType`/`TargetSystem`), `ProfileFileRestController`, `ProfileFileService`, `ObjectStorageService` | `ObjectStorageServiceProviderTest` (1), `ProfileFileServiceProviderTest` (2), `ProfileFileRepositoryIntegrationTest` (1), `ProfileFileRestControllerIntegrationTest` (2), `ObservabilityAndOpenApiIntegrationTest` | I10 | **Terminé** (`mvn verify` 101/101 vert) |
| **DIR-001..015** | `directory`, `identity`, `professional`, `preferences`, `storage`, `audit`, `integration/project` | `DirectoryRestController`, `DirectoryServiceProvider` (composition batch sans N+1), `ProjectMembershipServiceProvider` | `ProjectMembershipServiceProviderTest` (1), `DirectoryServiceProviderTest` (2), `DirectoryRestControllerIntegrationTest` (2), `ObservabilityAndOpenApiIntegrationTest` | I11 | **Terminé** (`mvnw verify` 106/106 vert) |

---

## 4. Points ouverts du PRD (§36)

| Sujet (§36) | Question / risque | Statut | Référence `DECISIONS.md` |
|---|---|---|---|
| **Vérification email** | Comment Identity reçoit une confirmation fiable de Keycloak (événement, webhook ou vérification contrôlée) ? | Acté (contrôle à la demande `EmailVerificationConfirmationService`) | `DEC-OPEN-01` |
| **Création partielle** | Stratégie de réconciliation/compensation si Keycloak réussit mais PostgreSQL échoue. | Acté (3 étapes idempotent avec `aspenIdentityId`) | `DEC-OPEN-02` |
| **Permissions admin** | Contrat exact de Security Service non figé (endpoints, claims, codes permissions, périmètre org). | Acté (contrat REST fail-closed + codes validés) | `DEC-OPEN-03` |
| **Association organisationnelle** | PM Service possède les memberships : le MVP Identity déclenche-t-il l'association ou est-elle gérée séparément ? | Acté (gérée séparément par PM Service au MVP) | `DEC-OPEN-04` |
| **Email unique & changement** | Règles de canonicalisation et synchronisation lors des changements d'email. | Acté (`strip().toLowerCase(Locale.ROOT)` + conservation ancien email jusqu'à vérif) | `DEC-OPEN-05` |
| **Suppression & rétention** | Période de grâce `DELETED`, déclenchement `ANONYMIZED` et durée de rétention d'audit (3 ans proposés). | Acté (SAFE DELETE `P30D`, rétention `P1095D`) | `DEC-OPEN-06` |
| **Téléphone (source de vérité)** | `user_identity.phone_number` vs `user_contact` : choisir une seule source de vérité. | Acté (`user_identity.phone_number`) | `DEC-OPEN-07` |
| **Versions techniques** | Compatibilité Java 25 / Spring Boot (`4.2.0` dans `pom.xml`) / dépendances. | Acté (à vérifier via `mvn verify` en I0) | `DEC-OPEN-08` |

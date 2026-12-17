# INDEX DE RÉFÉRENCE — ASPEN Identity Service

> Document d'indexation maintenu à jour à chaque incrément (I0–I11 livrés) et à chaque exigence du PRD « Intégration Keycloak » (KCB-001..014, §5).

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
| **Socle technique** | Boot, Flyway, Actuator health, OpenAPI, erreurs JSON, CorrelationId, Security 401/403, validation JWT durcie (algorithmes, claims `sub`/`typ`, `kid` compromis, audience obligatoire tous profils — `WP-ID-004`/`WP-ID-005`) | `configs` | `/actuator/health`, `/api-docs`, `GlobalExceptionHandler`, `SecurityConfig`, `JwtHeaderValidator`, `JwtClaimsValidator`, `AudienceJwtValidator` | `ApplicationTests`, `FlywayMigrationTest`, `SecurityFoundationTest`, `AudienceJwtValidatorTest`, `JwtHeaderValidatorTest`, `JwtClaimsValidatorTest`, `CorrelationIdFilterTest`, `GlobalExceptionHandlerTest` | I0 / `WP-ID-004`+`WP-ID-005` | Terminé (`mvn verify` 210/210 vert) |
| **IDM-FR-001, 003, 006** | UUID ASPEN immuable, normalisation email, statut initial `PENDING_VERIFICATION` | `identity`, `enums` | `UserIdentity`, `UserIdentityService`, `UserIdentityServiceProvider`, `UserIdentityMapper`, `UserIdentityRepository`, `AccountStatus`, `AccountType`, `V2__create_user_identity.sql` | `UserIdentityServiceProviderTest`, `UserIdentityRepositoryIntegrationTest` | I1 | Terminé (`mvn verify` 37/37 vert) |
| **IDM-FR-002, 004, 005, 007** | Création contrôlée (`USER_CREATE`), liaison `keycloakUserId`, sans mot de passe, compensation/opérations | `identity`, `account`, `keycloak`, `integration` | `POST /api/v1/identities` (`AccountOperationRestController`), `KeycloakAdminService`, `AccountOperationService`, `SecurityDecisionService`, `V3__create_account_lifecycle_and_operation.sql` | `AccountOnboardingIntegrationTest`, `AccountOperationServiceProviderTest`, `AccountOperationRepositoryIntegrationTest`, `KeycloakAdminServiceProviderTest`, `SecurityDecisionServiceProviderTest` | I1 / I2 | Terminé (`mvn verify` 49/49 vert) |
| **MVP-03** | Activation complète : `PENDING_VERIFICATION` → `ACTIVE` après vérification email ; parcours combiné `VERIFY_EMAIL`+`UPDATE_PASSWORD` (lien `12h`), renvoi sécurisé (`WP-ID-017`/`WP-ID-018`, `V11`) | `account`, `keycloak`, `audit` | `POST /api/v1/identities/{id}/email-verification/confirmation`, `POST /api/v1/identities/{id}/activation/resend`, `EmailVerificationConfirmationService`, `ActivationService`, `AccountLifecycleHistory`, `AuditService` | `AccountOnboardingIntegrationTest` (5), `ActivationServiceProviderTest` (4), `AdminAccountOperationIntegrationTest` (transition `emailVerified` false/true, historique, audit, déblocage `/me`, renvoi `12h`, ré-invitation) | I2 / I5 / `WP-ID-017`+`WP-ID-018` | Terminé (`mvn verify` 188/188 vert) |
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

---

## 5. Intégration Keycloak — PRD `PRD_ASPEN_Integration_Keycloak_Backend_v1_0`

> Indexation produite à l'**étape 0** de `docs/PROMPT_INTEGRATION_KEYCLOACK.md`.
> **Sources réelles** : `docs/PRD_ASPEN_Integration_Keycloak_Backend_v1_0 (1).md` (le prompt cite `PRD_Keycloak_Backend_v1.0.md`) et `docs/Best practices developpment.md` (le prompt cite `Bonnes_pratiques_backend.md`).
> **Périmètre de ce dépôt** : seul Identity Service est présent dans ce workspace. Security Service et Project Management Service sont tracés comme **contrat documenté** (`docs/contrats/security-service.md`, `integration/security/`, `integration/project/`) ; leur implémentation relève de leurs propres dépôts.

### 5.A Index des exigences KCB-001 → KCB-014

| ID | Exigence | Service(s) concerné(s) | Module cible | Critère d'acceptation lié (PRD §10) | Test(s) prévu(s) |
|---|---|---|---|---|---|
| **KCB-001** | Les trois microservices valident localement les access tokens émis par Keycloak | Identity (implémenté) ; Security / PM (contrat documenté, hors dépôt) | `configs/security` (`SecurityConfig`, `JwtDecoder`) | Les trois APIs acceptent un JWT valide du realm `aspen` et rejettent token invalide/expiré/mauvaise audience | `AudienceJwtValidatorTest`, `SecurityFoundationTest`, tests JWT (valide/invalide/expiré/absent/malformé) |
| **KCB-002** | Chaque API vérifie la signature avec les clés publiques JWKS | Identity ; Security / PM (contrat) | `configs/security` (`NimbusJwtDecoder.withJwkSetUri`) | Cache et rotation JWKS testés | Test rotation de clé JWKS (JWKS mocké WireMock/MockWebServer), signature invalide rejetée |
| **KCB-003** | Chaque API vérifie issuer, audience et expiration | Identity ; Security / PM (contrat) | `configs/security` (`JwtValidators.createDefaultWithIssuer`, `AudienceJwtValidator`) | Token expiré ou mauvaise audience rejeté (`401`) | `AudienceJwtValidatorTest`, cas issuer erroné / `aud` absent / token expiré |
| **KCB-004** | Mapping commun et documenté des claims d'identité | Les trois services (contrat) | `configs/security`, tous les controllers (`jwt.getSubject()`) | Extraction du sujet selon le claim commun retenu | Test de mapping `sub` → `keycloak_user_id` → identité ASPEN ; doc claims (§5.D `DEC-KCB-02`) |
| **KCB-005** | Identity utilise un client technique dédié pour Admin REST API | Identity | `keycloak` (`KeycloakAdminService` / `KeycloakAdminServiceProvider`) | Identity n'effectue que les opérations Admin REST autorisées | `KeycloakAdminServiceProviderTest` (WireMock), vérification `client_id` dédié |
| **KCB-006** | Authentification du client technique via Client Credentials | Identity | `keycloak/services/providers/KeycloakAdminServiceProvider` (`grant_type=client_credentials`, cache token, refresh sur 401) | Obtention token technique, expiration et renouvellement, erreurs Keycloak | `KeycloakAdminServiceProviderTest` : obtention, expiration, renouvellement, erreur token endpoint |
| **KCB-007** | Privilèges Admin REST selon le moindre privilège | Identity | Configuration realm Keycloak (hors code) + `aspen.integrations.keycloak.admin.*` | Rôles limités aux opérations users/sessions/events nécessaires | Revue de configuration realm ; test 403 Keycloak sur opération non autorisée (à prévoir) |
| **KCB-008** | Opérations d'administration auditées et idempotentes | Identity | `account` (`AccountOperation`, `idempotency_key`), `audit` (`AuditService`, `AuditDataSanitizer`) | Opérations journalisées sans secret/token ; rejeu sans doublon | `AuditServiceIntegrationTest`, `AdminAccountOperationIntegrationTest` (double retry `FOR UPDATE SKIP LOCKED`) |
| **KCB-009** | Identity bloque les comptes ASPEN non actifs côté backend | Identity | `configs/security` (`ActiveAccountFilter`, `ActiveAccountChecker`) | Compte non `ACTIVE` refusé sur opérations protégées | `ActiveAccountFilter` via tests 403 ; `ProfileAndEmailChangeIntegrationTest`, `AdminLifecycleAndQueryIntegrationTest` |
| **KCB-010** | Aucun microservice n'accède directement à PostgreSQL Keycloak | Les trois services | N/A (aucune datasource Keycloak dans `application*.yaml`) | Aucun microservice ne se connecte à la base Keycloak | Vérification config (absence de datasource Keycloak) ; revue de code |
| **KCB-011** | Tokens Google non acceptés comme access tokens des APIs ASPEN | Les trois services | `configs/security` (issuer + audience stricts) | Token émis par un autre issuer / autre audience rejeté (`401`) | Test token Google simulé (issuer `accounts.google.com` ou `aud` tiers) rejeté |
| **KCB-012** | Erreurs JWT/JWKS traitées de manière sûre ; token non vérifiable rejeté | Identity ; Security / PM (contrat) | `configs/security` (`RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`), `configs/exception` | `401` uniforme sans détail interne ; JWKS indisponible → rejet | `SecurityFoundationTest`, `GlobalExceptionHandlerTest`, test JWKS indisponible |
| **KCB-013** | Aucun secret ou token complet dans les logs | Les trois services | `audit` (`AuditDataSanitizer`), `configs/web` (`CorrelationIdFilter`) | Logs sans `Authorization`, token, secret ; audit expurgé | `AuditDataSanitizerTest`, test explicite absence de secret/token dans les logs |
| **KCB-014** | Opérations nécessitant Security échouent en fail closed | Identity (client) ; Security (autorité, hors dépôt) | `integration/security` (`SecurityDecisionService`, `SecurityDecisionServiceProvider`) | Security indisponible → `503 DEPENDENCY_UNAVAILABLE` ; refus → `403` | `SecurityDecisionServiceProviderTest`, tests 403/503 des endpoints protégés |

### 5.B Index des bonnes pratiques (`Best practices developpment.md`)

| § | Règles actionnables (résumé) | Modules / composants contraints |
|---|---|---|
| **1. Architecture & organisation** | Packages par module fonctionnel ; couches `Controller → Service (interface) → ServiceProvider → Repository/Mapper` ; DTO `record` jamais d'entité exposée ; sous-packages `entities/`, `repository/`, `dtos/`, `mapper/`, `services/`, `services/providers/` ; transverses dans `configs/`, `enums/`, `common/exceptions`. | Tous les modules (`identity`, `account`, `keycloak`, `audit`, `session`, `preferences`, `professional`, `storage`, `directory`, `integration/*`, `configs`) |
| **2. Conception API REST** | Ressources au pluriel, `/api/v1/...`, verbes HTTP corrects, codes de statut cohérents (`400/401/403/404/409/422/500`), pagination/tri bornés sur toute collection, format d'erreur uniforme, idempotence (`Idempotency-Key`), OpenAPI à jour. | `*/controllers/api/*`, `configs/web` (`PageResponse`, `OpenApiConfig`), `configs/exception` |
| **3. Validation & erreurs** | Bean Validation en bordure ; `@RestControllerAdvice` centralisé ; exceptions métier explicites (`ApiException`/`ErrorCode`) ; aucun détail interne (stack trace, SQL) exposé ; échouer vite. | `configs/exception` (`GlobalExceptionHandler`, `ApiErrorResponse`, `ErrorCode`), DTOs `dtos/request` |
| **4. Sécurité** | OAuth2/OIDC/JWT/Keycloak éprouvés, jamais de crypto maison ; moindre privilège `@PreAuthorize` côté serveur ; JWT durée courte + refresh à rotation ; secrets hors code (variables d'env / gestionnaire) ; HTTPS, HSTS, CORS restreint ; OWASP Top 10 ; rate limiting ; audit dépendances. | `configs/security` (`SecurityConfig`, `AudienceJwtValidator`, `ActiveAccountFilter`), `configs/properties` (`SecurityProperties`, `AspenIntegrationsProperties`), `keycloak` |
| **5. Persistance** | Migrations Flyway versionnées jamais réécrites ; `@Transactional` au niveau provider, courtes ; pas de N+1 (`JOIN FETCH`, projections, batch `IN`) ; index sur filtres/tri ; pool Hikari dimensionné ; contraintes d'intégrité en base ; `@Version` si concurrence (activé sur `user_identity` via `V10`, `DEC-IMPL-16`) ; sauvegardes testées. | `db/migration` (V1–V11), `*/repository`, `*/entities`, `configs/jpa` |
| **6. Qualité du code** | Nommage clair ; SOLID/DRY/KISS ; injection par constructeur ; immutabilité (records) ; pas de logique métier dans contrôleurs/entités ; analyse statique (Spotless) ; `Optional` explicite, pas de `null` sauvage. | Tous les modules ; `pom.xml` (Spotless, JaCoCo) |
| **7. Tests** | Pyramide : beaucoup d'unitaires (JUnit 5 + Mockito), intégration avec vraie base via Testcontainers, tests de contrat API (MockMvc/WireMock), déterministes et indépendants ; un test par bug corrigé ; couverture = indicateur. | `src/test` : `*ServiceProviderTest`, `*RepositoryIntegrationTest`, `*RestControllerIntegrationTest`, WireMock pour Keycloak/Security |
| **8. Performance & scalabilité** | Mesurer avant d'optimiser ; cache avec TTL et invalidation explicite ; pagination et requêtes ciblées ; appels externes avec timeouts/retries backoff/circuit breaker (Resilience4j) ; services stateless ; tests de charge avant pics. | `integration/*` (`RestClientSupport`, timeouts), `configs/web/RestClientSupport`, `configs/jpa` (Hikari) |
| **9. Observabilité** | Logs structurés JSON avec correlation ID propagé ; jamais de données sensibles journalisées ; métriques Micrometer (latence, débit, erreurs) ; Actuator ; probes liveness/readiness ; alertes sur symptômes. | `configs/web` (`CorrelationIdFilter`), `application.yaml` (Actuator/Micrometer), `audit` |
| **10. Configuration & environnements** | Externaliser la config (12 facteurs) ; profils `local`/`test`/`prod` avec parité ; valeurs par défaut sûres ; validation au démarrage (échec rapide si variable obligatoire manquante) ; feature flags. | `application.yaml`, `application-{local,test,prod}.yaml`, `configs/properties/*` |
| **11. CI/CD & déploiement** | CI à chaque commit (build, tests, analyse, scan) ; artefact immuable (image Docker) promu ; conteneur minimal non-root, versions figées ; déploiements progressifs ; IaC versionnée ; Conventional Commits, PR relues. | `pom.xml`, `docker-compose.yml`, `.env.example`, `docs/RUNBOOK_LOCAL.md` |
| **12. Documentation** | README à jour (lancement, variables, tests) ; doc d'architecture + ADR ; API documentée OpenAPI avec exemples ; commentaires expliquant le *pourquoi* ; runbooks d'exploitation. | `README.md`, `docs/*` (ce fichier, `DECISIONS.md`, `RUNBOOK_LOCAL.md`), `configs/web/OpenApiConfig` |
| **13. Checklist pré-production** | Entrées validées, erreurs uniformes ; auth/authz sur chaque endpoint ; aucun secret dans Git ; migrations testées ; index et requêtes vérifiées ; tests verts en CI ; logs/métriques/health ; timeouts et pannes des dépendances ; sauvegarde/restauration ; doc et rollback à jour. | Vérifiée à chaque incrément (critères de fin du prompt) |
| **14. Pour aller plus loin** | OWASP Top 10 / ASVS ; Twelve-Factor App ; *Clean Code* / *Clean Architecture* ; doc officielle Spring Boot ; Google SRE Book. | Références — pas de contrainte code directe |

### 5.C Matrice de traçabilité KCB → bonnes pratiques → implémentation

| KCB | Bonne(s) pratique(s) (§) | Implémentation Identity Service (fichiers / classes) | Statut |
|---|---|---|---|
| KCB-001 | §4, §9 | `configs/security/SecurityConfig.java` (`oauth2ResourceServer().jwt()`), `JwtDecoder` (`NimbusJwtDecoder`), `application.yaml` §6 (`issuer-uri`, `jwk-set-uri`) | **Implémenté** (Security/PM : contrat à documenter) |
| KCB-002 | §4, §8 | `SecurityConfig.jwtDecoder` → `NimbusJwtDecoder.withJwkSetUri` + `JdkClientHttpRequestFactory` (timeouts `aspen.security.jwt.jwks-*-timeout` / `KEYCLOAK_JWKS_*_TIMEOUT`) ; cache JWK set + refresh sur `kid` inconnu | **Implémenté** — test rotation JWKS ajouté (`jwksKeyRotationAcceptsNewKidAndRejectsRetiredKid`) |
| KCB-003 | §4, §3 | `JwtValidators.createDefaultWithIssuer(issuerUri)` (signature, `iss`, `exp`) + `configs/security/AudienceJwtValidator.java` (`aud` via `aspen.security.jwt.audience` / `KEYCLOAK_AUDIENCE`) ; **échec rapide au démarrage hors profils `local`/`test` si audience absente** (`DEC-KCB-01`) | **Implémenté** |
| KCB-004 | §4, §12 | `sub` JWT → `keycloak_user_id` (`UserIdentityRepository.findByKeycloakUserId`) → `user_identity.id` (UUID ASPEN) ; `sid` pour les sessions ; mapping documenté dans `docs/contrats/jwt-validation-contract.md` §4 (`DEC-KCB-02`) | **Implémenté (doc)** — en attente de validation `DEC-KCB-02` |
| KCB-005 | §4, §5 | `keycloak/services/KeycloakAdminService.java` + `providers/KeycloakAdminServiceProvider.java` ; config `aspen.integrations.keycloak.admin.client-id/client-secret` (`KEYCLOAK_ADMIN_CLIENT_ID`, `KEYCLOAK_ADMIN_CLIENT_SECRET`) | **Implémenté** (client dédié à confirmer côté realm → `DEC-KCB-03`) |
| KCB-006 | §4, §8 | `getAdminAccessToken` : `POST /realms/{realm}/protocol/openid-connect/token` `grant_type=client_credentials`, cache `CachedToken` avec marge 30 s, refresh unique sur 401 | **Implémenté** |
| KCB-007 | §4 | Aucun code : rôle client Keycloak à définir (moindre privilège) → `DEC-KCB-03` ; propriétés `aspen.integrations.keycloak.admin.*` déjà externalisées | **À faire** (configuration realm + validation) |
| KCB-008 | §5, §9, §3 | `account_operation` (`idempotency_key`, `FOR UPDATE SKIP LOCKED`), `audit_entry` + `AuditService`/`AuditDataSanitizer`, appel Keycloak hors transaction (`DEC-006`) | **Implémenté** |
| KCB-009 | §4 | `configs/security/ActiveAccountFilter.java` + `ActiveAccountChecker` (statut `≠ ACTIVE` → `403`) ; `/me` exempté du filtre, contrôlé au niveau service (`DEC-CONF-08`) | **Implémenté** — périmètre exact des endpoints à acter → `DEC-KCB-05` |
| KCB-010 | §4, §10 | Aucune datasource Keycloak dans `application*.yaml` ; accès Keycloak uniquement via Admin REST (`KeycloakAdminServiceProvider`) | **Implémenté** (par conception) |
| KCB-011 | §4 | Rejet par `iss` strict (`createDefaultWithIssuer`) + `aud` (`AudienceJwtValidator`, obligatoire hors `local`/`test`) ; token Google = issuer/audience étrangers → `401` ; test dédié `googleIssuerTokenIsRejected` | **Implémenté** |
| KCB-012 | §3, §4 | `RestAuthenticationEntryPoint` (401 JSON `{timestamp,status,code,message,path,traceId}`), `RestAccessDeniedHandler` (403), `GlobalExceptionHandler` ; échec JWKS/décodage → `401` sans détail interne ; tests `jwksUnavailableRejectsUnverifiableToken`, `jwksKeyRotationAcceptsNewKidAndRejectsRetiredKid` | **Implémenté** |
| KCB-013 | §9, §4 | `AuditDataSanitizer` (expurge secrets, masque `Bearer`/JWT), aucun log `Authorization`/token ; `CorrelationIdFilter` propage `traceId` (MDC) ; logs JSON `logstash` en profil `prod` (`logging.structured.format.console`) ; test explicite `logsDoNotExposeBearerTokenOrSecrets` | **Implémenté** |
| KCB-014 | §4, §8 | `integration/security/SecurityDecisionService` + `SecurityDecisionServiceProvider` (façade `@PreAuthorize`) et `SecurityServiceClient`/`SecurityServiceClientProvider` (appel HTTP `POST /api/v1/authorization/decisions`) : fail closed (`503 DEPENDENCY_UNAVAILABLE` si indisponible/illisible, `403` si refus non-`ALLOW`) ; timeouts `aspen.integrations.security-service.*` ; authentification sortante hybride `aspen.integrations.service-auth.mode` (`USER_BEARER` par défaut / `TECHNICAL`, `OutboundAuthInterceptor` + `ServiceTokenService`, `WP-ID-008`) + résilience mutualisée `OutboundCallExecutorProvider` (retry borné, circuit breaker, bulkhead, fail closed `503`, `WP-ID-009`) + `X-Correlation-Id` ; **codes de permission centralisés** dans `integration/security/PermissionCode` (SpEL `T(...).CODE`) ; **matrice self-service** `configs/security/SelfServiceEndpoints` (`/identities/me*` exemptés) ; **contexte serveur vérifiable** (`WP-ID-006` : `DecisionContextFactory`/`DecisionContextFactoryProvider` → `AuthorizationDecisionRequest.context` = `authTime`/`tokenIssuedAt`/`tokenAgeSeconds`/`correlationId`, dérivé du JWT validé + MDC, `null` si aucun indice) | **Implémenté** (contrat aligné PRD — `DEC-INT-SEC-01` Option A ; `DEC-INT-SEC-02`/`DEC-INT-SEC-09` ACTÉS, Incréments 5–6 ; LOT-ID-04 `WP-ID-006`+`WP-ID-007` ; matrice fail-closed au niveau endpoint (`SecurityDecisionFailClosedIntegrationTest`) ; garde de classification (`EndpointClassificationGateTest`, `WP-ID-007` : SpEL central + exemptions exact-match) ; test de contrat DTO/enums ↔ `docs/contrats/security-service-openapi.json` (`SecurityContractOpenApiTest`, OPEN-10 levé) ; index d'intégration : [`docs/INDEX_INTEGRATION_SECURITY.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/INDEX_INTEGRATION_SECURITY.md)) |

### 5.D Registre des points ouverts (PRD §12) — hypothèses `[À VALIDER]`

> Chaque point ouvert reçoit une **hypothèse par défaut explicite**, rendue configurable (propriété `application*.yaml` / variable d'environnement) et marquée `[À VALIDER]`. Aucune valeur n'est figée en dur. Les entrées correspondantes sont consignées dans `docs/DECISIONS.md` (`DEC-KCB-01` à `DEC-KCB-08`).

| # | Point ouvert (PRD §12) | Hypothèse par défaut proposée `[À VALIDER]` | Propriété / variable de configuration | Référence |
|---|---|---|---|---|
| 1 | **Audiences exactes** attendues par les trois API | Une audience dédiée par API : `aspen-identity-api` (Identity), `aspen-security-api` (Security), `aspen-project-api` (PM) — audiences déclarées côté realm Keycloak et vérifiées par `AudienceJwtValidator` ; audience **obligatoire** en `prod` (échec rapide au démarrage si absente, à implémenter) | `aspen.security.jwt.audience` ← `KEYCLOAK_AUDIENCE` (existant) ; par environnement dans `application-{local,test,prod}.yaml` | `DEC-KCB-01` |
| 2 | **Mapping final des claims** (`sub`, `email`, `username`, rôles/scopes) et identifiant ASPEN de référence | `sub` = identifiant utilisateur Keycloak (= `user_identity.keycloak_user_id`) ; `email` = email ; `preferred_username` = username ; `sid` = session Keycloak ; identifiant ASPEN de référence = `user_identity.id` (UUID) résolu via `keycloak_user_id` ; rôles/scopes techniques Keycloak **jamais** autoritatifs pour les permissions métier (décision via `SecurityDecisionService`) | N/A (mapping documenté ici + `docs/contrats/security-service.md`) ; claim sujet fixe `sub` | `DEC-KCB-02` |
| 3 | **Rôles Admin REST** nécessaires au client Identity | Client dédié `aspen-identity-admin` (Client Credentials, secret longue durée rotatif) avec le rôle realm **`manage-users`** uniquement — couvrant create/read/update/enable/disable/logout/sessions/events sur les utilisateurs du realm `aspen` ; **pas** de `realm-admin` ni de rôles composites élargis | `aspen.integrations.keycloak.admin.client-id` ← `KEYCLOAK_ADMIN_CLIENT_ID` ; `client-secret` ← `KEYCLOAK_ADMIN_CLIENT_SECRET` (existant) ; définition des rôles côté realm Keycloak (hors code) | `DEC-KCB-03` |
| 4 | **Politique de cache JWKS** et tolérance à l'indisponibilité | Cache du JWK set géré par Nimbus (refresh automatique sur `kid` inconnu / rotation) ; pas de TTL supplémentaire au MVP ; JWKS indisponible → token non vérifiable rejeté (`401`), jamais de contournement | `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` ← `KEYCLOAK_JWK_SET_URI` (existant) ; timeouts HTTP du `JwtDecoder` à expliciter | `DEC-KCB-04` |
| 5 | **Contrôle du statut ASPEN** sur les endpoints/opérations protégées | Blocage de tout compte `≠ ACTIVE` sur les endpoints protégés via `ActiveAccountFilter` (JWT valide mais compte suspendu/désactivé/supprimé → `403`) ; `/api/v1/identities/me` exempté du filtre mais le statut est contrôlé au niveau service selon `DEC-CONF-08` | Aucun nouveau paramètre ; comportement porté par `ActiveAccountChecker`/`UserIdentityServiceProvider` | `DEC-KCB-05` |
| 6 | **Durées access/refresh token** et révocation | Côté realm Keycloak (hors code) : access token court (cible `access-token-lifespan` ≤ 5 min), refresh token avec rotation activée ; Identity ne stocke ni n'émet de refresh token ; révocation des sessions via Admin API (`logout`, `sessions/{id}`) lors des transitions de cycle de vie | Paramètres realm Keycloak documentés dans le runbook ; pas de propriété Identity supplémentaire | `DEC-KCB-06` |
| 7 | **Événements Keycloak** pour le suivi des sessions | Polling périodique de Admin API Events (`GET /admin/realms/{realm}/events`) via `KeycloakAdminService.listUserEvents` — aucun SPI/webhook ni broker (cohérent avec `DEC-SES-01`) ; intervalle et rétention externalisés | `aspen.session.event-polling-interval` ← `SESSION_EVENT_POLLING_INTERVAL` ; `aspen.session.history-retention` ← `SESSION_HISTORY_RETENTION` (existants) | `DEC-KCB-07` |
| 8 | **Claim `permissions`** dans les access tokens (autorisation endpoints Security) | **ACTÉ** : Identity publie les codes de permission du sujet comme **attribut utilisateur Keycloak `permissions`** (Admin API, rôle `manage-users` existant) ; protocol mapper Keycloak → claim `permissions` ; les rôles realm ne sont jamais autoritatifs (KC-SEC-005) ; absent/vide → fail closed côté Security | **Implémenté** : `POST /api/v1/internal/permissions` (`InternalPermissionsRestController` + `PermissionsSyncService`, allowlist `aspen.security.internal.allowed-client-ids`) + `KeycloakAdminService.updateUserAttributes` (fusion sans écrasement) ; reste : appel côté Security + mapper realm | `DEC-KCB-08`, `DEC-IMPL-15` |

### 5.E Périmètre exclu (PRD §4 — garde-fous)

Les points suivants sont **explicitement hors périmètre** et ne doivent pas être implémentés :

- Serveur d'authentification ASPEN ou stockage des mots de passe dans les bases ASPEN (Keycloak reste propriétaire de l'authentification).
- Acceptation directe des tokens Google par les APIs ASPEN (Google est brokerisé côté Keycloak ; un token Google brut est rejeté par `iss`/`aud`).
- Accès SQL à PostgreSQL Keycloak depuis les microservices (uniquement Admin REST API).
- Gestion des permissions métier détaillées par Keycloak (Keycloak = authN + rôles techniques ; Security Service = autorisation métier ASPEN).
- Utilisation des tokens Google pour accéder aux services ASPEN.

Compléments structurels déjà arbitrés (`AGENTS.md §2`, `DEC-002`) : pas de module `auth`, pas de `jjwt`, pas de génération/refresh de JWT côté Identity, pas de `BCrypt`, pas de `UserDetailsService`, pas de `/api/auth/*`, pas de champ mot de passe, pas d'enum `Role` faisant autorité, pas de Redis/Kafka/RabbitMQ/Kubernetes, pas de stockage binaire en PostgreSQL.

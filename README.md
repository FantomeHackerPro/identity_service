# ASPEN Identity Service

Microservice Spring Boot de gestion des identités applicatives ASPEN, de leur cycle de vie, des coordonnées, des sessions Keycloak, des préférences/visibilités, du profil professionnel, du stockage de fichiers, de l'annuaire contextuel, de l'audit métier et de l'orchestration avec **Keycloak**, **Security Service**, **PM Service**, **Notification Service** et **Object Storage**.

> **État d'avancement** : socle MVP + modules `session`, `preferences`, `professional`, `storage` et `directory` **livrés** (`442/442` tests verts via `.\mvnw.cmd verify`, port local `8082`).

---

## Prérequis

- **Java 25** (`java -version`)
- **Docker** (pour PostgreSQL 16 local et les tests d'intégration Testcontainers)
- **Maven Wrapper** fourni (`./mvnw` sous Linux/macOS ou `.\mvnw.cmd` sous Windows)

---

## Prise en main rapide (Local)

### 1. Configurer les variables d'environnement
Copier le modèle [`.env.example`](.env.example) vers `.env` à la racine *(ne jamais committer `.env`)* et renseigner les mots de passe/secrets locaux :

```powershell
Copy-Item .env.example .env
```

Variables minimales à vérifier dans `.env` :
- `DB_USERNAME`, `DB_PASSWORD` (PostgreSQL `identity_db`)
- `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_JWK_SET_URI`, `KEYCLOAK_AUDIENCE`
- `KEYCLOAK_BASE_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_ADMIN_CLIENT_ID`, `KEYCLOAK_ADMIN_CLIENT_SECRET`
- `SECURITY_SERVICE_URL`, `PROJECT_SERVICE_URL`, `NOTIFICATION_SERVICE_URL` (`NOTIFICATION_SYNC_ENABLED=false` par défaut hors intégration déployée), `OBJECT_STORAGE_URL` (`OBJECT_STORAGE_ENABLED=false` par défaut)

> **Intégration Keycloak** : les JWT des API sont validés localement (signature JWKS, `iss`, `aud`, `exp`) — voir [contrat JWT commun](docs/contrats/jwt-validation-contract.md). `KEYCLOAK_AUDIENCE` est **obligatoire hors profils `local`/`test`** (échec rapide au démarrage sinon). Timeouts JWKS configurables : `KEYCLOAK_JWKS_CONNECT_TIMEOUT` (défaut `PT2S`), `KEYCLOAK_JWKS_READ_TIMEOUT` (défaut `PT5S`). En profil `prod`, les logs console sont structurés JSON (format `logstash`, surchargeable via `LOGGING_STRUCTURED_FORMAT_CONSOLE`) avec le `traceId` de corrélation dans le MDC.

### 2. Démarrer PostgreSQL 16 (Docker Compose)

```powershell
docker compose --env-file .env up -d postgres
```

### 3. Lancer le microservice (profil `local`)

```powershell
$env:SPRING_PROFILES_ACTIVE="local"
.\mvnw.cmd spring-boot:run
```

> Aucun profil Spring n'est activé implicitement (`RG-ID-INC-01-001`) : `SPRING_PROFILES_ACTIVE` doit être défini explicitement (`local`, `test`, `prod`).
> Les migrations Flyway (`V1` → `V22`, 24 tables + seed des catalogues `skill` et `language`) s'appliquent automatiquement au démarrage sur `identity_db`.

### 4. Vérifier les endpoints locaux

| Ressource | URL locale | Accès |
|---|---|---|
| **Health check** | `http://localhost:8082/actuator/health` | Public (`show-details: never`) |
| **Swagger UI** *(profil `local`)* | `http://localhost:8082/swagger-ui.html` | Public en `local` uniquement |
| **OpenAPI JSON** | `http://localhost:8082/api-docs` | Public en `local`, JWT requis en `prod` |
| **Métriques Prometheus** | `http://localhost:8082/actuator/prometheus` | Authentifié par Bearer JWT |

### 5. Démo MVP — comptes fictifs & référence stable (`ID-M05` / `ID-M07`)

Stack locale attendue : **Keycloak `8080`**, **Security `8081`**, **Identity `8082`**, **PM `8083`**.

Trois comptes fictifs (aucune PII réelle, aucun secret versionné), **préparés hors caméra** dans le realm Keycloak `aspen` :

| Compte | Rôle démo |
|---|---|
| `owner` | Owner d'une organisation de démonstration |
| `member` | Membre de la même organisation, sans droit de création de projet |
| `external` | Utilisateur externe, sans appartenance |

Association à une identité ASPEN par la **voie contrôlée et idempotente** `POST /api/v1/identities` (permission `USER_CREATE`, en-tête `Idempotency-Key` unique) — une même clé ne crée **jamais** de doublon :

```powershell
$token = "<access_token Keycloak (aud aspen-identity-api)>"
Invoke-RestMethod -Method Post -Uri "http://localhost:8082/api/v1/identities" `
  -Headers @{ Authorization = "Bearer $token"; "Idempotency-Key" = "<uuid-stable>" } `
  -ContentType "application/json" `
  -Body '{"email":"owner@example.invalid","firstName":"Owner","lastName":"Demo"}'
```

**Référence stable à consommer par le PM Service (`ID-M07`)** : le champ `id` (UUID ASPEN) renvoyé par `GET /api/v1/identities/me`. PM stocke cet `id` une fois — aucun appel Identity à chaque requête et aucun accès direct à la base Identity.

---

## Tests, Qualité & Packaging

Lancer l'ensemble de la chaîne (formatage Spotless, tests unitaires Mockito, intégration Testcontainers PostgreSQL + WireMock, rapport JaCoCo, build du JAR exécutable) :

```powershell
.\mvnw.cmd spotless:apply verify
```

Résultat vérifié :
- **442/442 tests verts** (`0` échec, `0` erreur, `0` ignoré)
- **Couverture JaCoCo** : rapport `target/site/jacoco/index.html` (seuils bloquants en `verify`, `ASP-ID-INC-19-010`)
- **Package exécutable** : `target/identity-service-0.1.0-SNAPSHOT.jar`

Exécuter le JAR en production :

```bash
java -Dspring.profiles.active=prod -jar target/identity-service-0.1.0-SNAPSHOT.jar
```

---

## Endpoints API principaux (`/api/v1` — 80 endpoints)

- **Onboarding & vérif email** : `POST /api/v1/identities`, `POST /api/v1/identities/{id}/email-verification/confirmation`, `POST /api/v1/identities/{id}/activation/resend` *(renvoi du lien d'activation, validité `12h`)*
- **Espace utilisateur (`/me`)** : `GET/PATCH /api/v1/identities/me`, `PATCH /api/v1/identities/me/email`, `POST /api/v1/identities/me/email/confirmation`, `GET/POST/DELETE /api/v1/identities/me/contacts`
- **Administration & cycle de vie** : `GET /api/v1/identities/{id}`, `GET /api/v1/admin/identities`, `POST /api/v1/admin/identities/{id}/{suspension,reactivation,disable}`, `DELETE /api/v1/admin/identities/{id}` *(SAFE DELETE)*
- **Opérations interservices** : `GET /api/v1/admin/account-operations`, `POST /api/v1/admin/account-operations/{id}/retry`
- **Sessions Keycloak** : `GET /api/v1/sessions/me`, `GET /api/v1/sessions/me/current`, `GET /api/v1/sessions/me/history`, `DELETE /api/v1/sessions/me/{sessionId}`, `DELETE /api/v1/sessions/me/others`, `GET/DELETE /api/v1/sessions/users/{userId}*`
- **Préférences & visibilité** : `GET/PATCH /api/v1/preferences/me`, `GET/PUT /api/v1/preferences/me/visibility`, `PATCH /api/v1/preferences/me/visibility/{fieldKey}`, `GET /api/v1/preferences/users/{userId}`
- **Profil professionnel** : `GET/PUT/PATCH /api/v1/professional/me`, `GET /api/v1/professional/catalog/{skills,languages}`, `GET/POST/PATCH/DELETE /api/v1/professional/me/{skills,experiences,certifications,educations,languages,links}*`, `GET/PUT /api/v1/professional/me/availability`, `GET /api/v1/professional/me/availability/history`, `POST /api/v1/professional/users/{userId}/certifications/{certificationId}/verification`
- **Stockage fichiers** : `POST /api/v1/profile-files/uploads`, `POST /api/v1/profile-files/{fileId}/complete`, `GET /api/v1/profile-files/me`, `GET /api/v1/profile-files/{fileId}`, `GET /api/v1/profile-files/{fileId}/download`, `DELETE /api/v1/profile-files/{fileId}`, `POST /api/v1/profile-files/{fileId}/certifications/{certificationId}`, `/api/v1/profile-files/users/{userId}*`
- **Annuaire & recherche** : `GET /api/v1/directory/users`, `GET /api/v1/directory/users/{userId}`, `GET /api/v1/directory/users/{userId}/professional-profile`

---

## Architecture & Documentation

```text
src/main/java/fr/ece/identity_service/
├── configs/       # Sécurité JWT, CORS, OpenAPI, erreurs JSON, corrélation, SchedulingConfig, SPI
├── enums/         # Statuts de compte, opérations, visibilité, notifications et échelles pro
├── identity/      # Identités ASPEN, profil /me, coordonnées user_contact
├── account/       # Orchestration Keycloak 3 étapes, cycle de vie, reprise d'opérations
├── keycloak/      # Client Keycloak Admin API (client_credentials, sessions, events)
├── audit/         # Audit JSONB sans secrets (REQUIRED / REQUIRES_NEW)
├── session/       # Projection sessions Keycloak, révocation, polling/réconciliation, purge P90D
├── preferences/   # Langue préférée, notifications et règles de visibilité par champ
├── professional/  # Profil pro, catalogues, compétences, expériences, certifications, formations, dispo, liens
├── storage/       # Métadonnées fichiers (profile_file), validation MIME/taille, URLs pré-signées Object Storage
├── directory/     # Annuaire & recherche multi-critères filtrée par visibilité et contexte PM
└── integration/   # Clients Security Service, PM Service, Notification Service & Object Storage
```

- [Documentation technique complète & détail des services](docs/DOCUMENTATION_MICROSERVICE.md)
- [Cahier des charges complet (fonctionnalités, entités, architecture, dépendances)](docs/CAHIER_DES_CHARGES.md)
- [Guide de test complet sur Swagger UI (scénarios et résultats attendus)](docs/GUIDE_TEST_SWAGGER.md)
- [Runbook d'exécution locale & production](docs/RUNBOOK_LOCAL.md)
- [Contrat d'intégration Security Service](docs/contrats/security-service.md)
- [Contrat commun de validation JWT](docs/contrats/jwt-validation-contract.md)
- [Index de traçabilité](docs/INDEX.md) & [Journal des décisions](docs/DECISIONS.md)

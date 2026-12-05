# ASPEN Identity Service (MVP)

Microservice Spring Boot de gestion des identités applicatives ASPEN, de leur cycle de vie, des coordonnées utilisateurs, de l'audit métier et de l'orchestration avec **Keycloak** et **Security Service**.

---

## Prérequis

- **Java 25** (`java -version`)
- **Docker** (pour PostgreSQL local et les tests d'intégration Testcontainers)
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
- `SECURITY_SERVICE_URL`

### 2. Démarrer PostgreSQL 16 (Docker Compose)

```powershell
docker compose --env-file .env up -d postgres
```

### 3. Lancer le microservice (profil `local`)

```powershell
.\mvnw.cmd spring-boot:run
```

> Les migrations Flyway (`V1` → `V5`) s'appliquent automatiquement au démarrage sur `identity_db`.

### 4. Vérifier les endpoints locaux

| Ressource | URL locale | Accès |
|---|---|---|
| **Health check** | `http://localhost:8080/actuator/health` | Public (`show-details: never`) |
| **Swagger UI** *(profil `local`)* | `http://localhost:8080/swagger-ui.html` | Public en `local` uniquement |
| **OpenAPI JSON** | `http://localhost:8080/api-docs` | Public en `local`, JWT requis en `prod` |
| **Métriques Prometheus** | `http://localhost:8080/actuator/prometheus` | Authentifié par Bearer JWT |

---

## Tests, Qualité & Packaging

Lancer l'ensemble de la chaîne (formatage Spotless, tests unitaires Mockito, intégration Testcontainers PostgreSQL + WireMock, rapport JaCoCo, build du JAR exécutable) :

```powershell
.\mvnw.cmd spotless:apply verify
```

Résultat vérifié :
- **72/72 tests verts** (`0` échec, `0` erreur, `0` ignoré)
- **Couverture JaCoCo** : `target/site/jacoco/index.html` (`88,8 %` lignes / `56,9 %` branches)
- **Package exécutable** : `target/identity-service-0.1.0-SNAPSHOT.jar`

Exécuter le JAR en production :

```bash
java -Dspring.profiles.active=prod -jar target/identity-service-0.1.0-SNAPSHOT.jar
```

---

## Endpoints API principaux (`/api/v1`)

- **Onboarding & vérif email** : `POST /api/v1/identities`, `POST /api/v1/identities/{id}/email-verification/confirmation`
- **Espace utilisateur (`/me`)** : `GET/PATCH /api/v1/identities/me`, `PATCH /api/v1/identities/me/email`, `POST /api/v1/identities/me/email/confirmation`, `GET/POST/DELETE /api/v1/identities/me/contacts`
- **Administration & cycle de vie** : `GET /api/v1/identities/{id}`, `GET /api/v1/admin/identities`, `POST /api/v1/admin/identities/{id}/{suspension,reactivation,disable}`, `DELETE /api/v1/admin/identities/{id}` *(SAFE DELETE)*
- **Opérations interservices** : `GET /api/v1/admin/account-operations`, `POST /api/v1/admin/account-operations/{id}/retry`

---

## Architecture & Documentation

```text
src/main/java/fr/ece/security_service/
├── configs/       # Sécurité JWT, CORS, OpenAPI, erreurs JSON, corrélation, propriétés
├── enums/         # Statuts de compte, types d'opérations et d'audit
├── identity/      # Identités ASPEN, profil /me, coordonnées user_contact
├── account/       # Orchestration Keycloak 3 étapes, cycle de vie, reprise d'opérations
├── keycloak/      # Client Keycloak Admin API (client_credentials + cache token)
├── audit/         # Audit JSONB sans secrets (REQUIRED / REQUIRES_NEW)
└── integration/   # Clients/contrats Security Service (fail-closed) & PM Service
```

- [Documentation technique complète & détail des services](docs/DOCUMENTATION_MICROSERVICE.md) *(inclut le parcours détaillé d'authentification d'un utilisateur `ACTIVE`)*
- [Cahier des charges complet (fonctionnalités, entités, architecture, dépendances)](docs/CAHIER_DES_CHARGES.md)
- [Guide de test complet sur Swagger UI (scénarios & résultats attendus)](docs/GUIDE_TEST_SWAGGER.md)
- [Runbook d'exécution locale & production](docs/RUNBOOK_LOCAL.md)
- [Index de traçabilité MVP](docs/INDEX.md) & [Journal des décisions](docs/DECISIONS.md)

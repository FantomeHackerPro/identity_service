# Runbook d'exécution locale & packaging — ASPEN Identity Service

## 1. Prérequis
- **JDK 25** (`java -version`)
- **Docker** (pour PostgreSQL 16 local et les tests d'intégration Testcontainers)
- **Maven Wrapper** inclus (`./mvnw` / `.\mvnw.cmd`)

---

## 2. Configuration locale (sans secrets dans Git)
1. Copier [`.env.example`](../.env.example) vers `.env` à la racine (ne jamais versionner `.env`).
2. Renseigner `DB_PASSWORD` et `KEYCLOAK_ADMIN_CLIENT_SECRET` (ainsi que `SECURITY_SERVICE_URL` / `PROJECT_SERVICE_URL` / `NOTIFICATION_SERVICE_URL` / `OBJECT_STORAGE_URL` selon besoin).
3. Démarrer la base PostgreSQL 16 locale (crée automatiquement `identity_db`) :
   ```powershell
   docker compose --env-file .env up -d postgres
   ```
   > **Note Windows** : vérifier qu'aucun autre serveur PostgreSQL local n'occupe déjà le port `5432`. Les migrations Flyway **`V1` → `V10`** s'appliquent automatiquement au démarrage (`ddl-auto: validate`). En cas de conflit de checksum sur une base locale réutilisée après test, réinitialiser le schéma de dev (`DROP SCHEMA public CASCADE; CREATE SCHEMA public;`) plutôt que d'altérer un fichier `V1..V10`.

---

## 3. Lancement de l'application

### Profil `local`
- Swagger UI et OpenAPI activés (`aspen.security.swagger-public: true`).
- CORS local autorisé (`http://localhost:3000,http://localhost:5173`).
- Tâches planifiées Session (`aspen.session.scheduling-enabled: true`, désactivées en profil `test`) protégées contre les exécutions concurrentes multi-instances par verrous consultatifs PostgreSQL (`pg_try_advisory_lock` / `pg_try_advisory_xact_lock`).
- Coordination Notification Service (`aspen.integrations.notification-service.sync-enabled: false` par défaut tant que le service cible n'est pas déployé).

```powershell
$env:SPRING_PROFILES_ACTIVE="local"
.\mvnw.cmd spring-boot:run
```

> Aucun profil n'est activé implicitement (`RG-ID-INC-01-001`) : `SPRING_PROFILES_ACTIVE` (ou `-Dspring-boot.run.profiles=local`) doit être fourni explicitement.

### Endpoints utiles en local
- Health check public (sans détails) : `GET http://localhost:8080/actuator/health`
- Spécification OpenAPI JSON : `GET http://localhost:8080/api-docs`
- Swagger UI : `http://localhost:8080/swagger-ui.html`
- Métriques & Prometheus (protégés par JWT) :
  - `GET http://localhost:8080/actuator/metrics`
  - `GET http://localhost:8080/actuator/prometheus`

---

## 4. Profil `prod`
Activer avec `SPRING_PROFILES_ACTIVE=prod` et injecter toutes les variables par secret manager / environnement :
- `ddl-auto: validate`, `open-in-view: false`, `show-details: never`, `swagger-public: false`.
- `KEYCLOAK_AUDIENCE` obligatoire en production pour valider le claim `aud` des JWT.
- `CORS_ALLOWED_ORIGINS` doit lister explicitement les origines front autorisées (aucun `*`).
- PostgreSQL doit rester sur un réseau privé (non exposé publiquement), avec un utilisateur applicatif à privilèges limités.

---

## 5. Build, tests, qualité & packaging
Exécuter la vérification complète (formatage Spotless, tests unitaires Mockito, intégration Testcontainers PostgreSQL + WireMock, rapport JaCoCo, packaging JAR) :

```powershell
.\mvnw.cmd spotless:apply verify
```

Résultat de référence (`I11`) :
- **106/106 tests verts** (`0` échec, `0` erreur, `0` ignoré)
- **Package exécutable** : `target/identity-service-0.1.0-SNAPSHOT.jar`
- **Rapport de couverture JaCoCo** (`173` classes) : `target/site/jacoco/index.html` (`79,9 %` lignes / `54,0 %` branches)

Exécution du JAR packagé :
```bash
java -Dspring.profiles.active=prod -jar target/identity-service-0.1.0-SNAPSHOT.jar
```

# Runbook d'exécution locale & packaging — ASPEN Identity Service (MVP)

## 1. Prérequis
- **JDK 25** (`java -version`)
- **Docker** (pour PostgreSQL local et les tests d'intégration Testcontainers)
- **Maven Wrapper** inclus (`./mvnw` / `.\mvnw.cmd`)

---

## 2. Configuration locale (sans secrets dans Git)
1. Copier [`.env.example`](../.env.example) vers `.env` à la racine (ne jamais versionner `.env`).
2. Renseigner `DB_PASSWORD` et `KEYCLOAK_ADMIN_CLIENT_SECRET`.
3. Démarrer la base PostgreSQL locale (crée automatiquement `identity_db`) :
   ```bash
   docker compose --env-file .env up -d postgres
   ```

---

## 3. Lancement de l'application

### Profil `local`
- Swagger UI et OpenAPI activés (`aspen.security.swagger-public: true`).
- CORS local autorisé (`http://localhost:3000,http://localhost:5173`).

```powershell
.\mvnw.cmd spring-boot:run
```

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

Artefacts générés :
- Package exécutable : `target/identity-service-0.1.0-SNAPSHOT.jar`
- Rapport de couverture JaCoCo : `target/site/jacoco/index.html`

Exécution du JAR packagé :
```bash
java -Dspring.profiles.active=prod -jar target/identity-service-0.1.0-SNAPSHOT.jar
```

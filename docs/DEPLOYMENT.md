# Déploiement — ASPEN Identity Service (`WP-ID-077`, `INC-20-031..036`)

## 1. Artefacts & versioning (`20-031`)

| Artefact | Contenu | Traçabilité |
|---|---|---|
| `target/identity-service-*.jar` | JAR Spring Boot + `META-INF/sbom/application.cdx.json` (SBOM CycloneDX 1.5) + `git.properties` + `build-info.properties` | Commit Git exact (`git.commit.id`) |
| Image `aspen-identity-service:<tag>` | Runtime JRE 25 minimal, non-root (uid 10001) | Tag = `git describe --tags --always` + digest image inspectable |
| `docker-compose.yml` | PostgreSQL 16 + service `identity-service` (profil `app`) | Versionné Git |

Convention de tag : `git describe --tags --always` (ex. `v1.4.2-3-g7e5bda8`) ; les images sont **immuables** — jamais de re-tag d'un même nom sur un contenu différent.

## 2. Build de l'image (`20-025/026/027`)

```bash
docker build -t aspen-identity-service:$(git describe --tags --always) .
```

Durcissement (`Dockerfile`) :
- **Multi-stage** : build Maven dans `maven:3.9-eclipse-temurin-25` (digest épinglé), runtime `eclipse-temurin:25-jre-noble` (digest épinglé) — aucune chaîne d'outils de build dans l'image finale.
- **Non-root** : utilisateur `aspen` uid/gid 10001, `USER aspen` — `027`.
- **Sonde** : `HEALTHCHECK` sur `/actuator/health/liveness` (bash `/dev/tcp`, zéro dépendance) — `029`.
- **Graceful shutdown** : `java` en PID 1 (ENTRYPOINT exec) + `server.shutdown=graceful` — SIGTERM propagé, `030`.
- JVM : `MaxRAMPercentage=75`, `UseContainerSupport`.

Runtime recommandé : `read_only: true` + `tmpfs: /tmp` + `security_opt: no-new-privileges` (voir `docker-compose.yml`).

## 3. Environnement Docker Compose intégré (`20-028`)

```bash
docker compose up -d postgres                 # socle DB (comportement historique inchangé)
docker compose --profile app up -d --build    # + Identity Service
```

Le service `identity-service` (profil `app`) dépend de `postgres` healthy, expose `127.0.0.1:8080`, et reçoit la configuration par variables d'environnement (`docs/ENVIRONMENT_VARIABLES.md`). Keycloak et les services Security/Project/Notification restent **externes** (pas de contrat d'infrastructure inventé — `DEV-AI-10/11`).

## 4. Procédure de déploiement reproductible (`20-032`)

```bash
# 1. CI verte sur le commit (status check « verify » + « image scan »)
# 2. Build + scan local de l'image
docker build -t aspen-identity-service:$(git describe --tags --always) .
trivy image --severity HIGH,CRITICAL --ignore-unfixed --exit-code 1 aspen-identity-service:<tag>

# 3. Déploiement + contrôles explicites (staging par défaut)
DEPLOY_TARGET=staging ./scripts/deploy.sh <tag> https://staging.exemple

# 4. Production : confirmation explicite obligatoire (INC-20-036)
DEPLOY_TARGET=prod DEPLOY_CONFIRM=I_UNDERSTAND ./scripts/deploy.sh <tag> https://prod.exemple
```

`scripts/deploy.sh` vérifie : présence de l'image taguée, exécution des **smoke tests** (`scripts/smoke-test.sh` : liveness, readiness, info/commit, 401 auth, Prometheus, api-docs), et **refuse** tout déploiement `prod` sans `DEPLOY_CONFIRM=I_UNDERSTAND`.

## 5. Migrations contrôlées (`20-033`)

- Flyway s'exécute **au démarrage** du conteneur (`spring.flyway`, migrations `V1`–`V19`, `ddl-auto=validate`).
- Avant rollout : la CI prouve `FlywayMigrationTest` ; en déploiement, surveiller les logs `org.flywaydb` — un échec Flyway fait échouer le démarrage (fail-fast, la release n'est pas promue).
- **Règle EXPAND_CONTRACT** (AGENTS §8) : toute migration est compatible version N et N-1 — additif d'abord, retrait en release ultérieure. Jamais de `flyway repair`/down-migration en production.

## 6. Smoke tests post-déploiement (`20-034`)

```bash
./scripts/smoke-test.sh [BASE_URL]   # 6 contrôles, exit 1 si échec
```

Contrôles : `liveness` (200 `UP`), `readiness` (200), `actuator/info` → **401** (endpoints sensibles non exposés sans credential), `401` sur endpoint métier protégé, `actuator/prometheus` → **401** (scrape réservé aux credentials Prometheus).

## 7. Rollback compatible données (`20-035`)

- **Stratégie** : re-déployer l'image de la version précédente (tag conservé, immuable) — `docker run`/orchestrateur avec l'ancien tag.
- **Compatibilité données** garantie par EXPAND_CONTRACT : la version N-1 ignore les ajouts de colonnes/tables de N ; les données écrites par N restent lisibles.
- **Jamais** de restauration de sauvegarde pour un rollback applicatif ; la restauration PITR est un scénario DR distinct (`WP-ID-079/080`).
- Si la migration N a déjà été appliquée : la version N-1 doit être compatible (contrainte respectée par construction des migrations EXPAND_CONTRACT — toute exception documentée dans `docs/DECISIONS.md`).

## 8. Scan des images (`20-021`)

Job CI `image-scan` : build de l'image puis **Trivy** `v0.68.2` — bloque sur CVE `HIGH`/`CRITICAL` **avec correctif disponible** ; exceptions via `.trivyignore` + `docs/VULNERABILITY_EXCEPTIONS.md` ; rapport SARIF archivé.

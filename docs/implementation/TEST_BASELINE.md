# Baseline du patrimoine de tests — ASPEN Identity Service (`WP-ID-065`, `INC-19-001..004`)

> Référentiel de non-régression : comment reproduire, inventorier et interpréter la suite de tests.
> Dernière exécution de référence : `mvnw verify` → **BUILD SUCCESS**, **350/350 tests**, 0 échec
> (`2026-12-16`, voir `VALIDATION_REPORT.md` §38/§39).

## 1. Baseline reproductible (`19-001`)

| Composant | Version |
|---|---|
| Java | **25** (LTS, `java.version`/`maven.compiler.release`) |
| Spring Boot | **4.2.0** (parent `spring-boot-starter-parent`) |
| Maven | **3.10.1** (Wrapper `apache-maven-3.10.1`) |
| Flyway | via `spring-boot-starter-flyway` + `flyway-database-postgresql` |
| PostgreSQL (tests) | conteneur Testcontainers `postgres:16-alpine` |
| WireMock | **3.13.0** (`wiremock-standalone`, stubs Keycloak/Security/Project/Notification/ObjectStorage) |
| JUnit 5 / Mockito / AssertJ | via `spring-boot-starter-test` |
| JaCoCo | **0.8.14** (`prepare-agent` + `report` + `check` — seuils `COVERAGE_BASELINE.md`) |
| Spotless | **2.44.5** + google-java-format **1.27.0** (check en phase `verify`) |
| Commit de référence | `7e5bda8` (arbre de travail : voir `git status`) |

**Commande de référence** : `.\mvnw.cmd verify` — compile, 350 tests (unitaires + IT Testcontainers +
gate tests), jar, rapport JaCoCo + check de seuils, Spotless. Temps constaté : ~3–6 min.

## 2. Inventaire (`19-003`)

- **76 fichiers** de test sous `src/test/java` (paquetage miroir `fr.ece.identity_service.*`).
- **350 tests** exécutés, **0 échec/erreur/ignoré** à la baseline.
- **33 contextes Spring** (`@SpringBootTest` / `AbstractPostgresIntegrationTest`) — IT complètes
  avec PostgreSQL réel (Testcontainers) et migrations Flyway V1→V19 réellement appliquées.
- **28 fichiers** utilisant Testcontainers et/ou WireMock.
- Catégories : unitaires providers (Mockito), IT contrôleurs (`MockMvc` + JWT signés RS256),
  repository ITs, gate tests (`ModulePreservationGateTest`, `EndpointClassificationGateTest`,
  `UserAttributeCatalogueGateTest`, `KeycloakGovernanceGateTest`, `FlywayMigrationTest`).
- Traçabilité test ↔ exigence : `TEST_MATRIX.csv` + `TRACEABILITY_MATRIX.csv`.

## 3. Compatibilité des versions (`19-002`)

- `java.version=25` + `maven.compiler.release=25` — JDK 25 obligatoire (toolchain unique).
- Spring Boot **4.2.0** impose Java 17+ ; la combinaison 25/4.2.0 est prouvée par chaque
  `BUILD SUCCESS` (compile + 350 tests).
- Versions de plugins externes épinglées dans `<properties>` (jacoco, spotless,
  compiler, wiremock, mapstruct, lombok) — pas de plage flottante.
- Dependances managées par le parent Spring Boot ; overrides explicites versionnés.

## 4. Anomalies préexistantes & points de vigilance (`19-004`)

| Anomalie / vigilance | Statut | Mitigation en place |
|---|---|---|
| Timeouts WireMock trop courts sur machine lente (flaky `Request cancelled`) | **CORRIGÉ** (`WP-ID-019`) | timeouts portés à 2000/2500 ms + `fixedDelay` test ajusté à 3500 ms |
| Jauge `aspen.session.inbox.backlog` absente du scrape avant le 1er passage worker | **CONNU** | enregistrée à l'exécution de `processDueInboxEvents` ; IT force un drain (`WP-ID-071`) |
| `CA-19-016/017` : pas de Keycloak/Security **réel** en test (WireMock uniquement) | **ASSUMÉ** | `RISK-05` / `POC-AD-ADV-01..12` — tests E2E réels = `WP-ID-067` |
| `CA-19-051/052` : pas de tracing OpenTelemetry | **ASSUMÉ** | `INC-19-051/052` `PARTIALLY_IMPLEMENTED`, dépendance `DEV-AI-07` à justifier |
| `CA-19-057/058` : alertes non reçues par une plateforme réelle | **ASSUMÉ** | règles YAML livrées (`WP-ID-071`), provisioning plateforme hors dépôt |
| Tests `@Scheduled` désactivés ou à délai long en IT | **CONNU** | scheduling conditionné (`scheduling-enabled`) ou appels directs des méthodes worker |

## 5. Rejouer la baseline

```bash
./mvnw.cmd clean verify          # suite complète + seuils JaCoCo + Spotless
./mvnw.cmd verify -DskipTests   # build seul (les seuils JaCoCo réutilisent jacoco.exec)
./mvnw.cmd test -Dtest=FooTest  # test ciblé
```

Tout écart (échec, skip, nouveau flaky) doit être consigné ici et dans
`VALIDATION_REPORT.md` avant clôture d'unité.

# CI/CD — ASPEN Identity Service (`WP-ID-074`, `INC-20-013..018`)

## Pipeline (`.github/workflows/ci.yml`)

- **Déclencheurs** : `push`/`pull_request` sur `main`/`develop` + `workflow_dispatch`.
- **Job `verify`** (ubuntu-latest, JDK 25 Temurin, cache Maven, timeout 30 min) :
  `./mvnw -B verify` — une seule commande reproductible qui enchaîne :
  1. compilation (`maven-compiler-plugin`, release 25) — `20-014` ;
  2. `spotless:check` (google-java-format) — `20-014` ;
  3. **351 tests** : unitaires Mockito, IT Testcontainers `postgres:16-alpine`,
     WireMock (Keycloak/Security/Project/Notification/ObjectStorage) — `20-015` ;
  4. `jacoco:check` seuils bloquants (INSTRUCTION/LINE/METHOD ≥ 0,80, BRANCH ≥ 0,55) — `20-016` ;
  5. validations contractuelles : `KeycloakGovernanceGateTest` (realm/sécrets),
     `EndpointClassificationGateTest`, `UserAttributeCatalogueGateTest`,
     `ModulePreservationGateTest`, `FlywayMigrationTest` (V1→V19), tests normalisation
     événements — `20-017`.
- **Artefacts** : `surefire-reports/` + `target/site/jacoco/` uploadés à chaque run
  (rétention 14 j) — traçabilité des exécutions.
- **Job `image-scan`** (trivy, `WP-ID-076/077`) : `docker build` de l'image multi-stage puis **Trivy v0.68.2** — bloque sur CVE `HIGH`/`CRITICAL` avec correctif disponible (`ignore-unfixed`), exceptions via `.trivyignore` + `docs/VULNERABILITY_EXCEPTIONS.md`, rapport SARIF archivé (`trivy-sarif`).
- Docker est préinstallé sur les runners GitHub-hosted → Testcontainers fonctionnel
  sans service container supplémentaire.

## Blocage des fusions non conformes (`20-018`)

Le pipeline produit le status check **`verify (build + tests + gates)`**. Côté dépôt
GitHub (paramétrage hors code — action unique à réaliser) :

1. *Settings → Branches → Branch protection rule* sur `main` (et `develop`) ;
2. cocher **Require status checks to pass** → sélectionner `verify (build + tests + gates)` ;
3. recommander **Require branches to be up to date** + reviews selon gouvernance.

Tant que le check n'est pas vert, la fusion est refusée par GitHub — la non-conformité
(ne compilation, test en échec, seuil JaCoCo, gate contractuel) bloque mécaniquement.

## Reproduction locale

```bash
./mvnw.cmd verify          # identique au job CI (Docker Desktop requis pour les IT)
./mvnw.cmd verify -DskipTests   # build seul
```

## Supply chain (`WP-ID-075`)

- SBOM CycloneDX généré à chaque build (`target/classes/META-INF/sbom/application.cdx.json`, embarqué dans le JAR) et archivé comme artefact CI `sbom-cyclonedx`.
- Scan CVE des dépendances : `./mvnw.cmd -Psupply-chain verify` (OWASP dependency-check, rapport `target/dependency-check/`) — non câblé dans `verify` (téléchargement NVD lourd) ; exceptions via `dependency-check-suppressions.xml` + `docs/VULNERABILITY_EXCEPTIONS.md`.
- Traçabilité artefact : `git.properties` + `META-INF/build-info.properties` dans le JAR.
- Alertes Dependabot automatiques (`.github/dependabot.yml`).

## Hors périmètre (WP suivantes)

- `INC-20-021` scan d'image (Trivy) → avec le Dockerfile `WP-ID-076/077`.
- `INC-20-025..036` image Docker & déploiement → `WP-ID-076/077`.

# Baseline de couverture — ASPEN Identity Service (`WP-ID-066`, `INC-19-005/006`)

> Conditions d'exécution : `.\mvnw.cmd verify` (Windows) / `./mvnw verify`, JDK 25, Maven Wrapper,
> Testcontainers PostgreSQL `16-alpine` + WireMock. Rapport généré : `target/site/jacoco/index.html`
> (+ `jacoco.csv`, `jacoco.xml`).

## Seuils bloquants (`pom.xml` → `jacoco:check`, phase `verify`)

| Compteur | Minimum | Mesuré (`2026-12-16`, 350 tests) |
|---|---|---|
| `INSTRUCTION` | **0,80** | 84,09 % |
| `LINE` | **0,80** | 84,17 % |
| `BRANCH` | **0,55** | 60,49 % |
| `METHOD` | **0,80** | 85,10 % |

Toute régression sous ces seuils fait échouer `mvnw verify` (`Coverage checks have not been met`).
Preuve de blocage : seuil `BRANCH=0.99` temporaire → `BUILD FAILURE` ; restauration `0.55` → `BUILD SUCCESS`.

## Évolution

| Date | Commit/WP | Tests | Instruction | Branche | Ligne | Méthode |
|---|---|---|---|---|---|---|
| 2026-12-16 | `WP-ID-066` | 350 | 84,09 % | 60,49 % | 84,17 % | 85,10 % |

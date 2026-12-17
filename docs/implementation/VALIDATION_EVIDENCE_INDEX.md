# Index des preuves de validation — ASPEN Identity Service (`WP-ID-072`, `INC-20-060`)

> Registre consolidé associant chaque livraison (`WP-ID-*` `DONE`) à ses preuves de conformité :
> section de [`VALIDATION_REPORT.md`](./VALIDATION_REPORT.md), contrats versionnés
> ([`docs/contrats/`](../contrats/)), tests ([`TEST_MATRIX.csv`](./TEST_MATRIX.csv)) et registres
> (`REQUIREMENTS_REGISTER.json`, `ACCEPTANCE_CRITERIA_REGISTER.json`, `BUSINESS_RULES_REGISTER.json`,
> `TRACEABILITY_MATRIX.csv`). Mise à jour obligatoire à chaque clôture d'unité.

## 1. Quality gates de référence (toute livraison)

| Gate | Preuve | Référence |
|---|---|---|
| Compilation + tests | `mvnw verify` → **BUILD SUCCESS**, **350/350** tests, 0 échec | dernier run `2026-12-16` (§37–§40) |
| Formatage | Spotless `check` — **374/374** fichiers | `pom.xml` phase `verify` |
| Couverture | JaCoCo `check` — INSTRUCTION/LINE/METHOD ≥ 0,80, BRANCH ≥ 0,55 (blocage prouvé `CA-19-010`) | `COVERAGE_BASELINE.md` |
| Schéma | Flyway **V1→V19** ordre+SUCCESS, `ddl-auto=validate` | `FlywayMigrationTest` |
| Architecture | Gate tests : endpoints classifiés, catalogue attributs, gouvernance realm, préservation modules | `EndpointClassificationGateTest`, `UserAttributeCatalogueGateTest`, `KeycloakGovernanceGateTest`, `ModulePreservationGateTest` |
| Tests | 76 fichiers / 33 contextes Spring / 28 Testcontainers+WireMock | `TEST_BASELINE.md` |

## 2. Index WP → preuves

| WP | Livrable | Priorité | Preuve (`VALIDATION_REPORT.md`) |
|---|---|---|---|
| `WP-ID-001` | Établir la baseline technique et de sécurité | P0 | §1–8 / §26–30 (preuves mutualisées) |
| `WP-ID-002` | Versionner la gouvernance Keycloak | P0 | §15 |
| `WP-ID-003` | Sécuriser les configurations et clients OIDC | P0 | §4 |
| `WP-ID-004` | Renforcer la validation JWT locale | P0 | §11 |
| `WP-ID-005` | Normaliser les audiences et catégories de jetons | P0 | §11 |
| `WP-ID-006` | Faire évoluer le contrat de décision Security | P0 | §12 |
| `WP-ID-007` | Généraliser l'évaluation centralisée | P0 | §12 |
| `WP-ID-008` | Implémenter l'authentification interservices hybride | P0 | §13 |
| `WP-ID-009` | Mutualiser la résilience fail-closed | P0 | §13 |
| `WP-ID-010` | Classifier et sécuriser les endpoints | P0 | §6 |
| `WP-ID-011` | Sécuriser les exemptions et prévenir les récursions | P0 | §14 |
| `WP-ID-012` | Valider les fondations de sécurité | P0 | §16 |
| `WP-ID-013` | Consolider le catalogue des attributs | P0 | §17 |
| `WP-ID-014` | Formaliser la propriété et les permissions | P0 | §5, §18 |
| `WP-ID-015` | Faire évoluer le modèle user_identity | P1 | §9 |
| `WP-ID-016` | Introduire le username indépendant | P1 | §9 |
| `WP-ID-017` | Renforcer le provisionnement idempotent | P1 | §10 |
| `WP-ID-018` | Compléter l'activation et la vérification | P1 | §10 |
| `WP-ID-019` | Harmoniser la validation des profils | P1 | §31 |
| `WP-ID-020` | Préserver les modules et données existants | P0 | §19 |
| `WP-ID-021` | Valider les migrations et le provisionnement | P1 | §32 |
| `WP-ID-022` | Évaluer et étendre account_operation | P0 | §20 |
| `WP-ID-023` | Implémenter l'atomicité Outbox | P0 | §21 |
| `WP-ID-024` | Introduire l'Inbox persistante | P0 | §22 |
| `WP-ID-025` | Normaliser les événements Keycloak | P1 | §27 |
| `WP-ID-026` | Développer l'Event Listener SPI | P1 | §28 |
| `WP-ID-027` | Étendre le polling natif | P1 | §1–8 / §26–30 (preuves mutualisées) |
| `WP-ID-028` | Implémenter la déduplication | P0 | §23 |
| `WP-ID-029` | Mutualiser les reprises et workers | P1 | §25 |
| `WP-ID-030` | Introduire la réconciliation | P1 | §29 |
| `WP-ID-031` | Étendre les projections de sessions | P1 | §30 |
| `WP-ID-032` | Implémenter la révocation Security First | P0 | §24 |
| `WP-ID-033` | Valider la concurrence et les pannes | P1 | §26 |
| `WP-ID-065` | Consolider le patrimoine de tests | P0 | §40 |
| `WP-ID-066` | Introduire les seuils de couverture | P0 | §39 |
| `WP-ID-069` | Appliquer les politiques de conservation | P1 | §37 |
| `WP-ID-070` | Étendre les métriques et traces | P1 | §37 |
| `WP-ID-071` | Construire la supervision et les alertes | P1 | §38 |

## 3. Contrats versionnés produits

| Contrat | Version | WP |
|---|---|---|
| `keycloak-realm` (gouvernance realm) | `keycloak-realm-v1.1` | `WP-ID-002/040` |
| `attributs-utilisateur` | `attributs-utilisateur-v1.2` | `WP-ID-013/014/019` |
| `sync-outbox` (`account_operation`) | `sync-outbox-v1.5` | `WP-ID-022/023/028/029/032/069/070` |
| `inbox-evenements` | `inbox-events-v1.3` | `WP-ID-024/030/031` + reports `10-009/010` |
| `catalogue-evenements-keycloak` | `evenements-keycloak-v1.2` | `WP-ID-025` + audit `INC-03` + `WP-ID-040` (`CREDENTIAL_UPDATED`) |
| `event-listener-spi` | `event-listener-spi-v1.0` | `WP-ID-026` |
| `polling-checkpoints` | `polling-checkpoints-v1.0` | `WP-ID-027` |
| `reconciliation-identity-keycloak` | `reconciliation-v1.1` | `LOT-ID-11` phases 1–2 |
| `recuperation-native` | `recuperation-native-v1.0` | `WP-ID-040` |

## 4. Écarts et dépendances résiduels (non couverts par les preuves)

| Écart | Statut | Dépendance |
|---|---|---|
| `INC-04` challenges / Step-Up (`WP-ID-035..038`) — `WP-ID-034`/`039`/`040` `DONE` | `NOT_STARTED` | `POC-AD-ADV-01..12` Keycloak réel (`RISK-05`) ; `INC-14-006` → `OPEN-DEC-11` |
| `INC-14` suite (assistée/critique `WP-ID-041/042`, MFA `WP-ID-043..045`, fédération `WP-ID-046`, contournements `WP-ID-047`) ; `INC-13` soldé hors `015` (`OPEN-DEC-10`) ; `INC-14-001..006/016/017/019/020` traités `WP-ID-040` | majoritairement `NOT_IMPLEMENTED` | increments non démarrés + `POC-AD-ADV` |
| `INC-17` cycle de vie complet (suspension, suppression, restauration) | `PARTIALLY_IMPLEMENTED` | `WP-ID-047..057` non démarrés |
| `INC-19-051/052` OpenTelemetry/W3C | `PARTIALLY_IMPLEMENTED` | dépendance `DEV-AI-07` + collecteur OTLP |
| `INC-20` durcissement ops (CI/CD, Docker, sauvegardes, SLO) | majoritairement `NOT_IMPLEMENTED` | `WP-ID-073..080` non démarrés |
| `10-003` jar SPI Keycloak | `PARTIALLY_IMPLEMENTED` | artefact externe (`DEV-AI-07/11`) |
| `OPEN-DEC-09` escalade Security formelle | ouvert | contrat Security à définir |
| `CA-19-016/017`, `CA-19-027/028`, alertes plateforme | `NOT_ASSESSED` | Keycloak/Security réels, plateforme Prometheus/Grafana |

## 5. Règle de consolidation

Toute livraison `DONE` doit être répercutée ici dans le même incrément : ligne §2, contrat §3
si applicable, et section `VALIDATION_REPORT.md` correspondante. Une preuve n'est recevable
qu'avec exécution réelle (`mvnw verify` vert, sortie de test, artefact versionné) — jamais
d'extrapolation.

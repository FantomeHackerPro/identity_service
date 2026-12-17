# Plan d'Implémentation Incrémental — ASPEN Identity Service

> Ce plan orchestre les **8 incréments (`INC-00`..`INC-08`)** et les **80 unités de travail (`WP-ID-001`..`WP-ID-080`)** selon les dépendances réelles et les priorités `P0` → `P1` → `P2`.  
> **Politique obligatoire** : `PRESERVE_EXTEND` · `EXPAND_CONTRACT` (migrations à partir de `V10__...`) · `REUSE_FIRST` · `FAIL_CLOSED` · Quality Gates bloquants.

---

## INC-00 — Baseline technique et de non-régression *(En cours — clôture finale requiert Docker hors sandbox)*

| WP | Intitulé | Priorité | État | Action immédiate |
|---|---|---|---|---|
| `WP-ID-001` | Établir la baseline technique et de sécurité | `P0` | `PARTIALLY_DONE_BASELINE` | Compilation, Spotless (289/289) et 78/78 tests unitaires/WireMock validés. **Restant** : exécuter la suite complète `mvnw verify` (152 tests + JaCoCo) hors sandbox avec Docker actif et lever les décisions `OPEN-DEC-01..04`. |

---

## INC-01 — Fondations de sécurité (`LOT-ID-01`..`LOT-ID-06`, 68 exigences, `P0`)

| WP | Intitulé | Priorité | Lots / Exigences ciblés | Dépendances |
|---|---|---|---|---|
| `WP-ID-002` | Versionner la gouvernance Keycloak | `P0` | `LOT-ID-01` (`ASP-ID-INC-01-006..012`) | `WP-ID-001` |
| `WP-ID-003` | Sécuriser les configurations et clients OIDC | `P0` | `LOT-ID-01/02` (`01-001..005` : supprimer profil implicite `local`, validation démarrage, secrets) | `WP-ID-001` |
| `WP-ID-004` | Renforcer la validation JWT locale | `P0` | `LOT-ID-03` (`03-002..009` : algorithmes, `typ`/ID token, JWKS `RestClient`, `OPEN-DEC-01`) | `WP-ID-003` |
| `WP-ID-005` | Normaliser les audiences et catégories de jetons | `P0` | `LOT-ID-03` (`03-001`, `03-004`, `03-010`, `03-011` / `OPEN-DEC-02`) | `WP-ID-004` |
| `WP-ID-006` | Faire évoluer le contrat de décision Security | `P0` | `LOT-ID-04` (`04-003`, `04-004`, `04-007..009`) | Contrat Security |
| `WP-ID-007` | Généraliser l'évaluation centralisée | `P0` | `LOT-ID-04` (`04-001`, `04-002`, `04-010..012`) | `WP-ID-006` |
| `WP-ID-008` | Implémenter l'authentification interservices hybride | `P0` | `LOT-ID-06` (`06-001..005`, `06-011`) | `WP-ID-005` |
| `WP-ID-009` | Mutualiser la résilience fail-closed | `P0` | `LOT-ID-06` (`06-006..010` : timeouts unifiés, circuit breaker, bulkhead sans fallback permissif) | `WP-ID-008` |
| `WP-ID-010` | Classifier et sécuriser les endpoints | `P0` | `LOT-ID-05` (`05-001..004`, `05-007..010` : catalogue exhaustif des 79+ endpoints, Actuator, test CI bloquant) | `WP-ID-004` |
| `WP-ID-011` | Sécuriser les exemptions et prévenir les récursions | `P0` | `LOT-ID-05` (`05-005`, `05-006`) | `WP-ID-010` |
| `WP-ID-012` | Valider les fondations de sécurité | `P0` | Tests de non-régression + sécurité `INC-01` | `WP-ID-002..011` |

---

## INC-02 — Identité et profil (`LOT-ID-07`..`LOT-ID-08`, 30 exigences)

| WP | Intitulé | Priorité | Cible |
|---|---|---|---|
| `WP-ID-013` | Consolider le catalogue des attributs | `P0` | `LOT-ID-08` (`08-001..003`) |
| `WP-ID-014` | Formaliser la propriété et les permissions | `P0` | `LOT-ID-08` (`08-005..007`), `LOT-ID-07` (`07-016` fix `accountType`) |
| `WP-ID-020` | Préserver les modules et données existants | `P0` | Non-régression `professional`, `preferences`, `storage`, `directory` |
| `WP-ID-015` | Faire évoluer le modèle `user_identity` | `P1` | Migration `V10+` (`@Version`, `username`, champs sync) |
| `WP-ID-016` | Introduire le username indépendant | `P1` | `LOT-ID-07` (`07-003..006`) |
| `WP-ID-017` | Renforcer le provisionnement idempotent | `P1` | `LOT-ID-07` (`07-007..010`, `07-015`) |
| `WP-ID-018` | Compléter l'activation et la vérification | `P1` | `LOT-ID-07` (`07-011..014`, lien 12h, renvoi sécurisé) |
| `WP-ID-019` | Harmoniser la validation des profils | `P1` | `LOT-ID-08` (`08-004`, `08-008..013`) |
| `WP-ID-021` | Valider les migrations et le provisionnement | `P1` | Tests Flyway + non-régression `INC-02` |

---

## INC-03 — Synchronisation (`LOT-ID-09`..`LOT-ID-12`, 62 exigences)

- **P0** : `WP-ID-022` (évaluer/étendre `account_operation`), `WP-ID-023` (atomicité Outbox), `WP-ID-024` (Inbox persistante), `WP-ID-028` (déduplication), `WP-ID-032` (révocation Security-First).
- **P1** : `WP-ID-025` (normalisation événements), `WP-ID-026` (Event Listener SPI Keycloak), `WP-ID-027` (polling + checkpoints persistés), `WP-ID-029` (workers/leases/jitter), `WP-ID-030` (moteur réconciliation & conflits), `WP-ID-031` (extension `session`), `WP-ID-033` (tests concurrence/pannes).

## INC-04 — Protection avancée (`LOT-ID-13`..`LOT-ID-16`, 88 exigences)

- **P0** : `WP-ID-047` (prévenir contournements natifs Keycloak — **à traiter avant activation des parcours**).
- **P1** : `WP-ID-034..040`, `WP-ID-042..044`, `WP-ID-046` (opérations sensibles, challenges, réauth/Step-Up, preuves critiques, **fix idempotence/TTL changement d'email `WP-ID-039`**, récupération native + protection 24h, MFA privilégiés/facteurs, fédération Google & linking sécurisé).
- **P2** : `WP-ID-041` (récupération assistée/critique double approbation), `WP-ID-045` (WebAuthn/passkeys).

## INC-05 — Cycle de vie (`LOT-ID-17`, 60 exigences)

- **P0** : `WP-ID-048` (3 dimensions d'état), `WP-ID-049` (transitions & concurrence), `WP-ID-050` (restrictions Security-First).
- **P1** : `WP-ID-051` (désactivation/réactivation), `WP-ID-053` (gouvernance Owner via PM), `WP-ID-054` (Saga suppression), `WP-ID-055` (restauration restreinte `P30D`), `WP-ID-056` (effacement/anonymisation par catégorie), `WP-ID-057` (validation opérations irréversibles).
- **P2** : `WP-ID-052` (notifications d'inactivité).

## INC-06 — Contrats (`LOT-ID-18`, 60 exigences)

- **P0** : `WP-ID-058` (consolider contrats), `WP-ID-061` (interfaces internes), `WP-ID-064` (tests contractuels automatisés).
- **P1** : `WP-ID-059` (DTO/PATCH), `WP-ID-060` (RFC 9457 progressif), `WP-ID-062` (schémas événements), `WP-ID-063` (compatibilité Frontend / TypeScript).

## INC-07 — Qualité et observabilité (`LOT-ID-19`, 60 exigences)

- **P0** : `WP-ID-065` (patrimoine tests), `WP-ID-066` (seuils JaCoCo bloquants).
- **P1** : `WP-ID-067` (tests réels Keycloak/E2E), `WP-ID-068` (intégrité Audit), `WP-ID-069` (rétention/purge), `WP-ID-070` (métriques & OpenTelemetry W3C), `WP-ID-071` (Prometheus/Grafana/alertes), `WP-ID-072` (preuves de validation).

## INC-08 — Industrialisation (`LOT-ID-20`, 60 exigences)

- **P0** : `WP-ID-073` (profils & secrets stricts), `WP-ID-074` (GitHub Actions & Quality Gates).
- **P1** : `WP-ID-075` (scans vulnérabilités & SBOM), `WP-ID-076` (Dockerfile non-root), `WP-ID-077` (déploiement & migrations), `WP-ID-078` (tests charge & SLO), `WP-ID-079` (sauvegardes & PITR), `WP-ID-080` (exercices restauration & anti-résurrection).

---

## Première unité de travail recommandée (après validation du plan)

1. **Finaliser `WP-ID-001` (`INC-00`)** hors sandbox (`.\mvnw.cmd verify` avec Docker Desktop actif pour exécuter les 25 classes Testcontainers et capturer la baseline JaCoCo réelle).
2. **Démarrer l'implémentation sur `WP-ID-003` (`INC-01` — P0)** *(Sécuriser les configurations et clients OIDC : supprimer le profil implicite `local` dans `application.yaml`, renforcer la validation des paramètres critiques au démarrage, corriger les écarts immédiats de configuration sans bloquer sur les POCs Keycloak)*, puis **`WP-ID-014` (`fix accountType` mass-assignment)** dès que la séparation Security/Identity est traitée ou en ouverture d'`INC-02`.

# Performance, disponibilité & résilience — ASPEN Identity Service (`WP-ID-078`, `INC-20-037..048`)

## 1. Objectifs de performance des opérations critiques (`20-037`)

| Opération | Chemin technique | Cible p95 | Cible p99 | Source de mesure |
|---|---|---|---|---|
| Lecture profil `/me` | JWT + `@PreAuthorize` + SELECT JPA | ≤ 300 ms | ≤ 800 ms | Micrometer `http.server.requests` + `aspen.security.authorization.checks` |
| Consultation sessions | SELECT `user_session` indexé | ≤ 300 ms | ≤ 800 ms | idem |
| Provisioning compte | TX courte + appel Keycloak borné (timeouts `aspen.integrations.*`) | ≤ 5 s | ≤ 15 s | `aspen.account.operations.worker` + timers Outbox |
| Révocation session | UPDATE statut + événement | ≤ 500 ms | ≤ 1,5 s | `aspen.session.revocations` |
| Worker Inbox/Outbox | claim `FOR UPDATE SKIP LOCKED` par lot ≤ 500 | lot ≤ 30 s | — | `aspen.session.inbox.backlog`, `aspen.operations.backlog` |
| Réconciliation | bornée ≤ 1 000 identités/run, appels KC hors TX | run incremental ≤ 10 min | — | `aspen.reconciliation.runs` |

## 2. Baseline mesurée (`20-038`, environnement : image `aspen-identity-service:dev`, compose local, PostgreSQL 16 conteneur, JDK 25, `scripts/load-test.sh`)

| Endpoint | Charge | Requêtes | Erreurs | p50 | p95 | p99 | Débit |
|---|---|---|---|---|---|---|---|
| `/api-docs` (stack Spring complète) | C=10, 30 s | 376 | 0 | 68 ms | 123 ms | 149 ms | 12,5 req/s |
| `/actuator/health/liveness` | C=20, 15 s | 251 | 0 | 55 ms | 88 ms | 123 ms | 16,7 req/s |
| `/api-docs` (1ʳᵉ passe, JIT froid) | C=10, 30 s | 255 | 0 | 93 ms | 318 ms | 7 970 ms | 8,5 req/s |

**Réserve de mesure** : `load-test.sh` est séquentiel par worker (curl) — le débit est borné par le client, pas par le serveur ; les percentiles de latence restent représentatifs. Les endpoints authentifiés exigent un realm Keycloak réel → baseline fonctionnelle à refaire en staging (`WP-ID-067` dépend `RISK-05`).

## 3. Tests de charge représentatifs (`20-039`)

- Exécuter en staging avant chaque release majeure : `./scripts/load-test.sh <url> 20 120` sur endpoints publics + scénario authentifié via token de test.
- Critère de non-régression : p95 ≤ cible §1, zéro erreur 5xx, backlog workers stable (`aspen.operations.backlog`/`aspen.session.inbox.backlog` → 0 après drain).

## 4. Requêtes PostgreSQL critiques (`20-040`)

Index couvrant les chemins chauds (vérifié `EXPLAIN`-able) :
- `account_operation (status, next_retry_at)` — claim Outbox ; **V20** : `(updated_at) WHERE status IN ('COMPLETED','CANCELLED')` pour la purge.
- `inbox_event` : `(next_attempt_at) WHERE RECEIVED/FAILED` (V18) ; **V20** : `(processed_at) WHERE PROCESSED` pour la purge.
- `audit_entry` : **V20** `(created_at)` pour la purge (l'index V5 mène par `target_type/target_id` — inutilisable seul).
- `reconciliation_run/divergence` : index statut/run/identity (V17).
- `user_session` : index statut/expiry pour sessions actives.

## 5. Dimensionnement pools & workers (`20-041`)

- **HikariCP** : `maximum-pool-size`/`minimum-idle` externalisés (`HIKARI_MAX_POOL_SIZE`, `HIKARI_MIN_IDLE` — défauts 10/2). Règle : `pool ≤ (workers planifiés simultanés + marge requêtes HTTP)` ; ne pas dépasser ~20 par instance sans dimensionnement PostgreSQL `max_connections`.
- **Workers planifiés** : tous sous `FOR UPDATE SKIP LOCKED` ou advisory lock — aucun worker dédié par instance requis ; scaler horizontalement sans risque de double-traitement (§7).
- **Timeouts outbound** : `aspen.integrations.*` bornés (2–5 s) — aucune thread bloquée indéfiniment sur dépendance.

## 6. Stabilité sous charge prolongée (`20-042`)

Procédure : `load-test.sh` 30–120 min en staging + surveillance `aspen.operations.backlog`, `aspen.session.inbox.backlog`, jauges Hikari (`hikaricp.connections.*`), GC. Critère : latence stable ±20 %, aucune fuite (pool/threads stables), backlogs drainés.

## 7. Disponibilité parcours protégés & multi-instance (`20-043`/`20-047`)

- **Multi-instance** : workers sous `FOR UPDATE SKIP LOCKED` (claims Inbox/Outbox) ou **advisory locks session** `700_001..700_007` (poll événements, réconciliation sessions, purges, worker Inbox, purge opérations, purge audit, runs réconciliation) → une seule instance exécute chaque tâche planifiée ; les autres ignorent proprement.
- **Stateless** : JWT autosuffisant (pas de session serveur), aucun état en mémoire partagé → scale-out horizontal transparent.
- **Disponibilité mesurée** : healthcheck Docker/K8s sur `/actuator/health/liveness` ; readiness DB (`/readiness`) — une instance non prête n'est pas routée.

## 8. Budgets d'erreur & SLO (`20-044`)

| SLO | Cible |
|---|---|
| Disponibilité API protégée | 99,9 % / 30 j (≈ 43 min d'indispo) |
| Taux d'erreur 5xx | < 0,1 % des requêtes |
| Latence p95 endpoints profil | ≤ 300 ms |
| Backlog Outbox/Inbox | drain < 5 min en régime nominal |

Alertes correspondantes : `docs/observabilite/alertes-prometheus.yml` (backlogs, échecs workers, timeouts Security fail-closed).

## 9. Résilience aux pannes des dépendances (`20-045`)

- **Security Service** : fail-closed `503` si indisponible/timeout — décision jamais devinée (`SecurityDecisionFailClosedIntegrationTest`).
- **Keycloak** : appels admin bornés (connect/read timeouts) ; échec Outbox classé transitoire/définitif → retry backoff ou FAILED administrable ; lecture JWKS bornée.
- **PostgreSQL** : Hikari `connection-timeout` 30 s ; workers reprennent après crash (leases + `SKIP LOCKED`).

## 10. Redémarrage contrôlé des traitements async (`20-046`)

- Ops `PROCESSING` abandonnées → récupérées par lease (`recoverStaleProcessingOperations`, `updated_at < staleBefore`).
- Inbox `RECEIVED`/`FAILED` → `next_attempt_at` backoff ; `PROCESSED` acquittés non rejoués.
- Advisory locks session → relâchés automatiquement à la déconnexion (crash = libération immédiate, pas de verrou zombie).
- Réconciliation : runs `RUNNING` orphelins → statut `FAILED`/`INTERRUPTED` au prochain run (watermark = dernier run terminé).

## 11. Fail-closed préservé (`20-048`)

- `SecurityDecisionService` : indisponibilité ⇒ `503 DEPENDENCY_UNAVAILABLE` ; refus ⇒ `403` ; jamais de contournement.
- `StartupConfigurationValidator` : profil prod/staging refuse HTTP, secrets placeholder, swagger public.
- Endpoint non classifié ⇒ refus par gate test (`EndpointClassificationGateTest`).

# `account_operation` — support Outbox de synchronisation — `sync-outbox-v1.0`

> **Version** : `sync-outbox-v1.5` (`WP-ID-022`/`023`/`028`/`029`/`032`, `ASP-ID-INC-09-001..016`, `LOT-ID-09`/`LOT-ID-12`, `INC-03`)
> **Objet** : évaluation de la réutilisation de `account_operation` comme support Outbox et définition du cycle de vie des opérations de synchronisation.

## 1. Évaluation — `account_operation` comme support Outbox (`ASP-ID-INC-09-001`)

**Verdict : RÉUTILISÉ** (`REUSE_FIRST`, `DEV-AI-02/03`). La table `account_operation` (migrations `V3`/`V5`/`V11`) couvre les besoins Outbox sans nouvelle table :

| Besoin Outbox | Couverture existante |
|---|---|
| Intention de synchronisation persistée avant l'appel distant | `account_operation` créée en transaction courte (`PENDING`/`PROCESSING`) avant tout appel Keycloak/Security/PM/Stockage (`09-002/003` — pattern 3 étapes déjà appliqué à `CREATE_IDENTITY`, `FILE_*`, lifecycle) |
| Clé d'idempotence métier stable | `idempotency_key` + `request_hash` (SHA-256 payload) + unicité `(operation_type, idempotency_key)` (`09-004`) |
| Cycle de vie | `OperationStatus` : `PENDING → PROCESSING → COMPLETED` / `FAILED` (retry planifié) / `CANCELLED` (`09-005`) |
| Réessai borné | `attempt_count` + `next_retry_at` + `max-attempts` (`aspen.operations.retry`) |
| Exécution concurrente sûre | `FOR UPDATE SKIP LOCKED` (retry manuel + claim worker) (`09-007/008`) |
| Consultation/reprise admin | `GET /api/v1/admin/account-operations` + `POST .../{id}/retry` (`09-012/013`) |

## 2. Cycle de vie (`ASP-ID-INC-09-005`)

```
PENDING ──claim──▶ PROCESSING ──succès──▶ COMPLETED
   │                  │
   │                  └──échec transitoire──▶ FAILED (next_retry_at = now + backoff+jitter)
   │                  └──échec définitif─────▶ FAILED (next_retry_at = NULL)
   └──annulation explicite───────────────▶ CANCELLED
```

- `FAILED` avec `next_retry_at` échu = **éligible au claim worker** ; `FAILED` avec `next_retry_at NULL` = échec définitif (hors retry automatique, reprise manuelle admin possible via `retryOperation` si éligible).
- `COMPLETED`/`CANCELLED` = terminaux.

## 3. Politique de reprise (`ASP-ID-INC-09-009/010`)

- Backoff exponentiel borné : `initialInterval * multiplier^(attempt-1)`, plafonné par `maxAttempts`.
- **Jitter** (`jitter-ratio`, défaut `0.2`) : délai réel ∈ `base × (1 ± jitterRatio)` via `ThreadLocalRandom` — évite la synchronisation des retries (`computeBackoffDelayMs`).
- Transitoire vs définitif : `KeycloakOperationException.isTransientError()` / `OutboundCallExecutor` (`429`/`5xx`/timeout/réseau) → retry planifié ; erreurs métier (`4xx` définitives, `ApiException`) → `FAILED` sans `next_retry_at`.
- `09-011` (résultats distants incertains) : **couvert** (`WP-ID-028`) — voir §4bis.

## 4. Atomicité Outbox (`ASP-ID-INC-09-002/003`) — `WP-ID-023`

Règle structurante : **la modification locale et l'intention de synchronisation sont persistées dans la même transaction** ; **l'appel distant n'intervient qu'après le commit** de cette transaction ; **le résultat est persisté dans une transaction courte dédiée**.

| Flux | Transaction 1 (intention) | Appel distant (hors tx) | Transaction 2 (résultat) |
|---|---|---|---|
| `CREATE_IDENTITY` | `user_identity` + `account_lifecycle_history` + `account_operation PENDING` | Keycloak create/find + actions email | `linkKeycloakUserId` + `COMPLETED` (ou `FAILED` + `next_retry_at`) |
| `FILE_UPLOAD_INIT` (`storage`) | `profile_file INITIATED` + `account_operation` | `createPresignedUpload` | `COMPLETED` ou `FAILED` op **+** `profile_file FAILED` (commit unique) |
| `FILE_DELETE` (`storage`) | `account_operation` | `deleteObject` | `profile_file DELETED` **+** `COMPLETED` (commit unique) |
| Retry manuel / claim worker | `FAILED → PROCESSING` (`SKIP LOCKED`) | appel cible | `COMPLETED` / `FAILED` + backoff |
| Lifecycle restrictif (`SUSPEND`/`DISABLE`/`DELETE`, `DISABLE_KEYCLOAK`) | `account_operation` **puis restriction durable** : `applyLifecycleTransition` (statut) + `account_lifecycle_history` dans un commit **avant** tout appel distant | Keycloak `setUserEnabled(false)` + `revokeSessions` + hook sessions | `COMPLETED` + audit (ou `FAILED` + `next_retry_at` si transitoire) |

> **Security-First (`ASP-ID-INC-12-010`, `WP-ID-032`)** : pour les transitions restrictives, la restriction durable locale (statut du compte — bloquante via `ActiveAccountChecker` — et historique) est engagée **avant** les révocations distantes Keycloak. Un échec distant laisse donc le compte déjà restreint et l'opération `FAILED` rejouable (`retryOperation` → `executeLifecycleOperationRetry`, transition sautée si déjà appliquée). La restriction côté Security Service reste conditionnée au contrat de restriction dédié — point ouvert `OPEN-DEC-07` (`DEV-AI-11` : contrat non inventé). La réactivation (`ACTIVE`) ne révoque rien et conserve l'ordre historique (distant puis transition).

Garanties :

- **Jamais d'appel distant sans intention durable** : si la transaction d'intention échoue, aucun appel réseau n'est émis (fail closed — `shouldNotCallKeycloakWhenLocalTransactionFails`, `shouldNotCallRemoteStorageWhenSyncIntentCannotBePersisted`).
- **Jamais de modification locale sans issue Outbox** : `ProfileFile` et `account_operation` commit ensemble ou pas du tout (`AtomicReference` + callback unique dans `initiateUpload`).
- **Résultat atomique** : transition locale (`DELETED`/`FAILED`) et statut d'opération dans le même commit — pas d'état « fichier supprimé mais opération PROCESSING » orpheline.
- Jointure transactionnelle inter-beans par `TransactionTemplate` (`PROPAGATION_REQUIRED`) : `accountOperationService.*` participe à la transaction ambiante de l'appelant quand elle existe.
- Limite connue : une opération restée `PROCESSING` après crash entre commit et appel distant dépend de la lease/expiration (`WP-ID-029`, worker + reprise).

## 4bis. Déduplication des démarrages (`ASP-ID-INC-09-011`) — `WP-ID-028`

`AccountOperationServiceProvider.startExternalOperation` est la primitive unique d'ouverture d'une opération à exécution distante. Déduplication sous verrou sur `uq_account_operation_type_idempotency` (`operation_type`, `idempotency_key`) :

1. `SELECT … FOR UPDATE SKIP LOCKED` sur `(operation_type, idempotency_key)` dans la transaction d'intention ;
2. `COMPLETED` → retourne l'id existant **sans nouvel insert ni nouvelle exécution distante** ;
3. `PROCESSING` → `INVALID_STATE_TRANSITION` (rejet — pas de double claim) ;
4. `CANCELLED` → `INVALID_STATE_TRANSITION` ;
5. `FAILED`/`PENDING` → transition `PROCESSING`, `attemptCount+1`, reprise de l'exécution ;
6. Insert concurrent perdu sur la contrainte unique (`DataIntegrityViolationException`) → relecture hors verrou et rejeu des mêmes règles sur la ligne gagnante.

Conséquence : un rejeu client (même `Idempotency-Key`) ou un retry ne peut **jamais** doubler l'appel distant — la deuxième exécution n'obtient qu'une transition de la ligne existante.

Conventions mutualisées : `configs/idempotency/IdempotencySupport` (`ASP-ID-INC-18-051`) centralise `MAX_IDEMPOTENCY_KEY_LENGTH`, `sha256Hex` (payloads canoniques / `request_hash`), `resolveKeyOrAuto` / `resolveOptionalKey` — utilisé par `AccountOperationServiceProvider`, `AccountLifecycleServiceProvider`, `EmailChangeServiceProvider`, `ProfileFileServiceProvider` et `SessionSyncServiceProvider` (hash de déduplication d'événements).

## 5. Claim worker — primitive de réservation (`ASP-ID-INC-09-007/008`)

`AccountOperationService.claimDueOperations(now, limit)` :

- Requête native `FOR UPDATE SKIP LOCKED` sur `status='FAILED' AND next_retry_at <= now`, tri `next_retry_at ASC`, `LIMIT ≤ 100`.
- Passe les opérations à `PROCESSING`, `attemptCount+1`, `nextRetryAt=NULL`, dans une transaction courte.
- **Multi-instance safe** : deux workers ne peuvent pas réserver la même opération.
- **Consommateur** : worker planifié (`WP-ID-029`, livré — voir §5bis) — dispatch par `OperationType`/`TargetSystem`.

## 5bis. Worker Outbox planifié (`ASP-ID-INC-09-006/007/008`) — `WP-ID-029`

`AccountOperationServiceProvider.processDueOperations` (`@Scheduled`, `aspen.operations.worker.*`) :

- **Récupération des abandons** (`09-008`) : `recoverStaleProcessingOperations` sélectionne les `PROCESSING` dont `updated_at < now - stale-processing-timeout` (défaut `PT5M`) via `FOR UPDATE SKIP LOCKED`, puis les repasse en `FAILED` avec backoff borné (`LEASE_EXPIRED`) — ou échec définitif si `attempt_count >= max-attempts`.
- **Drain du lot** (`09-006`) : `claimDueOperations(now, batch-size)` (défaut `20`, plafond `100`) réclame les `FAILED` échus → dispatch mutualisé `dispatchClaimedOperation` (`CREATE_IDENTITY` → `executeKeycloakLinkStep`, sinon `executeLifecycleOperationRetry`) — le même chemin que le retry manuel admin.
- **Multi-instance safe** (`09-007`) : claim et récupération sous `SKIP LOCKED` ; exécution isolée par opération (un échec unitaire est journalisé, le lot continue).
- **Configuration** : `aspen.operations.worker.{enabled,fixed-delay,batch-size,stale-processing-timeout}` ; désactivé dans le profil `test` (`application-test.yaml`).

## 5ter. Conservation (`ASP-ID-INC-09-015`, `WP-ID-069`)

Trois purges planifiées quotiennes, chacune sous verrou consultatif PostgreSQL (multi-instance safe) et par lot borné :

| Table | Critère | Rétention | Verrou | Métrique |
|---|---|---|---|---|
| `account_operation` | `status IN ('COMPLETED','CANCELLED') AND updated_at < cutoff` | `aspen.operations.retention.completed-retention` (`P180D`) | `700_005` | `aspen.operations.purged` |
| `audit_entry` | `created_at < cutoff` | `aspen.audit.retention` (`P1095D`) | `700_006` | `aspen.audit.purged` |
| `inbox_event` | `status='PROCESSED' AND processed_at < cutoff` | `aspen.session.history-retention` (`P90D`) | `700_003` (purge session existante) | — |

Les opérations `FAILED`/`PENDING`/`PROCESSING`, les événements `RECEIVED`/`FAILED` sont **conservés** (files de reprise et administration). Minimisation : `account_operation` ne stocke aucun payload — `idempotency_key` + `request_hash` seuls.

## 5quater. Métriques de synchronisation (`ASP-ID-INC-09-016`, `WP-ID-070`)

- Jauge `aspen.operations.backlog` : opérations `FAILED` échues (`next_retry_at <= now`), rafraîchie à chaque passage du worker Outbox.
- Jauge `aspen.session.inbox.backlog` : événements Inbox `RECEIVED`/`FAILED` échus et rejouables, rafraîchie à chaque passage du worker Inbox.
- Compteur `aspen.account.operations.worker` tags `operation_type`/`outcome` (`success`/`failure`) par exécution du worker.
- Alertes Prometheus/Grafana : `WP-ID-071` (hors périmètre de ce contrat).

## 6. Hors périmètre / reporté

| Exigence | Statut | Suite |
|---|---|---|
| `09-002/003` atomicité Outbox | `IMPLEMENTED` (`WP-ID-023` — §4) ; exactly-once strict non garanti (au-moins-une-fois + idempotence `request_hash`) | `WP-ID-028` déduplication ✅ (`09-011` §4bis) |
| `09-006` worker de traitement automatisé | `IMPLEMENTED` (`WP-ID-029` — §5bis) |
| `09-014` fence de version obsolète | `IMPLEMENTED` | `@Version`→`409` + `request_hash` + moteur réconciliation `LOT-ID-11` |
| `09-015` rétention/minimisation `account_operation` | `IMPLEMENTED` (`WP-ID-069`) | purge `COMPLETED`/`CANCELLED` > `aspen.operations.retention.completed-retention` (`P180D`), lot borné, advisory lock — §5ter |
| `09-016` métriques/alertes sync | `IMPLEMENTED` (`WP-ID-070` métriques) | jauges `aspen.operations.backlog` / `aspen.session.inbox.backlog`, compteur `aspen.account.operations.worker` ; alertes = `WP-ID-071` |

## 7. Traçabilité

| Version | Date | WP | Changements |
|---|---|---|---|
| `sync-outbox-v1.0` | 2026-12-16 | `WP-ID-022` | Évaluation Outbox + cycle de vie + jitter `jitter-ratio` + `claimDueOperations` (`FOR UPDATE SKIP LOCKED`). |
| `sync-outbox-v1.1` | 2026-12-16 | `WP-ID-023` | §4 atomicité `09-002/003` : intention et modification locale dans le même commit (`ProfileFileServiceProvider`), résultat atomique, appels distants uniquement post-commit. |
| `sync-outbox-v1.2` | 2026-12-16 | `WP-ID-028` | §4bis déduplication `09-011` : `FOR UPDATE SKIP LOCKED` + rejeu sur contrainte unique ; `IdempotencySupport` mutualisé (`18-051`). |
| `sync-outbox-v1.3` | 2026-12-16 | `WP-ID-032` | §4 ligne lifecycle restrictif : restriction durable locale **avant** révocations distantes (Security-First `12-010`). |
| `sync-outbox-v1.4` | 2026-12-16 | `WP-ID-029` | §5bis worker Outbox planifié : récupération `PROCESSING` abandonnés (lease), drain `claimDueOperations`, dispatch mutualisé, `09-006/007/008`. |
| `sync-outbox-v1.5` | 2026-12-16 | `WP-ID-069`/`070` | §5ter conservation (`09-015` : purges `account_operation`/`audit_entry`/`inbox_event`) + §5quater métriques (`09-016` : jauges backlog + compteur worker). |

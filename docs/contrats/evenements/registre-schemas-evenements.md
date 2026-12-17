# Registre des schémas événementiels versionnés (`INC-18-049/050`)

Index consolidé de tous les contrats événementiels du service. Chaque contrat a
une **version sémantique de document** (`<nom>-v<MAJEUR>.<mineur>`) et une
**source machine** (enum/constante) — le document seul ne fait pas foi.

## 1. Contrats référencés

| Contrat | Version | Document | Source machine | Transport |
|---|---|---|---|---|
| Événements Keycloak (catalogue) | `evenements-keycloak-v1.2` | `synchronisation/catalogue-evenements-keycloak.md` | `KeycloakEventCatalogue.CATALOGUE_VERSION` + `KEYCLOAK_TYPE_TO_SESSION_EVENT_TYPE` | Admin API polling + SPI push |
| Inbox événements entrants | `inbox-events-v1.4` | `synchronisation/inbox-evenements.md` | `InboxEvent`/`InboxEventStatus` (V12/V15/V18) | `inbox_event` (PostgreSQL) |
| Outbox opérations de sync | `sync-outbox-v1.5` | `synchronisation/account-operation-outbox.md` | `OperationType` + `OperationStatus` + `idempotency_key` | `account_operation` (PostgreSQL) |
| Event Listener SPI | `event-listener-spi-v1.0` | `synchronisation/event-listener-spi.md` | `POST /api/v1/internal/session-events` (`SessionEventsIngestRequest`) | HTTP interne |
| Polling & checkpoints | `polling-checkpoints-v1.0` | `synchronisation/polling-checkpoints.md` | `SessionPollCheckpoint` (V18) | `session_poll_checkpoint` |
| Réconciliation Identity↔Keycloak | `reconciliation-v1.1` | `synchronisation/reconciliation-identity-keycloak.md` | `ReconciliationRun`/`ReconciliationDivergence` | tables + endpoints admin |
| Catalogue actions audit | `audit-catalogue` | `audit/catalogue-actions-audit.md` | `AuditRecordCommand` + `AuditIntegrityGateTest` | `audit_entry` (append-only V21) |

## 2. Enveloppe harmonisée (`18-050`)

Champs communs à toute enveloppe événementielle ASPEN :

| Champ | Règle |
|---|---|
| `type` / `eventType` | Type canonique stable (enum ou catalogue borné) — jamais de type libre non catalogué |
| `dedupKey` / `externalEventId` / `idempotencyKey` | Clé d'unicité métier : `dedup_key` inbox, `external_event_id` session_event, `idempotency_key`+`request_hash` account_operation |
| `occurredAt` / `receivedAt` | `Instant` UTC ISO-8601 ; `occurredAt` = temps producteur, `receivedAt` = temps réception |
| `source` | Producteur (`KEYCLOAK`, `IDENTITY_SERVICE`, `SYSTEM`, client service interne) |
| `correlationId` / `traceId` | Propagation `X-Correlation-Id` de bout en bout |
| `contractVersion` | **Version du schéma producteur** — présente dans `inbox_event.payload` (`evenements-keycloak-vX.Y`) ; un majeur différent rend le snapshot non rejouable (`INVALID_STATE_TRANSITION`) |
| `payload` / `metadata` | Données normalisées bornées — **aucun secret, jeton ni donnée brute non assainie** (`AuditDataSanitizer`, normaliseur) |

## 3. Versioning (`18-049`)

- Tout ajout/retrait de type, champ obligatoire ou rupture de mapping ⇒
  **nouvelle version de document** + bump de la constante machine + tests.
- Rétrocompatibilité mineure (`v1.x → v1.y`) : champs additifs tolérés.
- Rupture majeure (`v1 → v2`) : snapshots pré-changement **non rejouables** —
  détection par comparaison du segment majeur `contractVersion` dans
  `normalizedFromPayload` (`SessionSyncServiceProvider`).
- `contractVersion` absent (lignes pré-V15) = compatibilité historique assumée.

## 4. Garanties transverses

- **Déduplication** : unicité `dedup_key`/`external_event_id`/`idempotency_key`
  + `request_hash` — un événement dupliqué n'a aucun effet supplémentaire.
- **Rejeu borné** : worker Inbox backoff `next_attempt_at`, `attempt_count`
  plafonné ; rejeu admin explicite audité.
- **Aucun fallback permissif** : type hors catalogue ignoré, version
  incompatible refusée, dépendance indisponible ⇒ fail closed.

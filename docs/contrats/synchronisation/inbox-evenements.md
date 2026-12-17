# Inbox persistante des événements entrants — `inbox-events-v1.0`

> **Version** : `inbox-events-v1.4` (`WP-ID-024`/`WP-ID-030`/`WP-ID-031`/worker `10-009/010`, `ASP-ID-INC-10-007/008/014/015/016/009/010`, `LOT-ID-10`, `INC-03`)
> **Objet** : réception durable, dédupliquée et traçable des événements entrants avant traitement.

## 1. Modèle (`inbox_event`, migration `V12`)

| Colonne | Rôle |
|---|---|
| `dedup_key` | Clé de déduplication **unique** — `external_event_id` Keycloak (`event.id` ou hash canonique SHA-256) |
| `source` | Producteur (`KEYCLOAK` aujourd'hui ; extensible `IDENTITY_SERVICE`/`SYSTEM`) |
| `event_type` | Type brut de l'événement producteur |
| `status` | `RECEIVED` → `PROCESSED` / `FAILED` (`chk_inbox_event_status`) |
| `attempt_count` | Nombre de tentatives de traitement (`>= 0`) |
| `last_error_code` / `last_error_message` | Diagnostic du dernier échec (borné 100/500) |
| `received_at` / `processed_at` | Horodatage réception / acquittement |
| `next_attempt_at` | Prochaine tentative éligible du worker (`V18`, `10-010`) — `NULL` = immédiat, backoff après échec |

Aucune FK vers `user_identity` : un événement peut arriver pour une identité pas encore provisionnée — il est alors `FAILED(UNKNOWN_IDENTITY)` et rejoué au poll suivant.

## 2. Cycle de vie (`SessionSyncServiceProvider.ingestSingleEvent`)

```
 événement Keycloak (polling)
        │
        ▼
 [Tx1] inbox_event RECEIVED (dedup_key unique, attempt_count+1)
        │   └─ déjà PROCESSED → skip (retour false)
        ▼
 résolution identité (hors tx)
        │   └─ inconnue → [Tx] FAILED(UNKNOWN_IDENTITY) → rejoué au prochain poll
        ▼
 [Tx2] session_event + user_session upsert + inbox PROCESSED  (commit unique)
        │   └─ exception → [Tx3] FAILED(code) → rejoué au prochain poll
        ▼
   PROCESSED (acquitté, plus jamais retraité)
```

Garanties :

- **Persistance avant acquittement** (`10-007`) : l'événement est durable en `RECEIVED` avant tout traitement ; un crash entre `RECEIVED` et `PROCESSED` est rejoué naturellement (Keycloak re-livre la fenêtre, `dedup_key` évite le doublon).
- **Déduplication** (`10-008`) : `uq_inbox_event_dedup_key` + garde `PROCESSED` ; la couche `session_event.external_event_id` reste comme seconde barrière.
- **Reprise** (`10-010`) : `FAILED`/`RECEIVED` non acquittés sont retraités par le **worker dédié** (§3bis) avec backoff `next_attempt_at` ; la ré-ingestion d'un même `dedup_key` reste un fast-path (claim `RECEIVED` + traitement immédiat).
- **Ordre** (`10-014`, `IMPLEMENTED`, `WP-ID-030`) : chaque lot est trié par `occurred_at` croissant avant ingestion (polling paginé et batch SPI `ingestPushedEvents`) ; la projection `user_session` porte un watermark `last_event_at` — un événement plus ancien (`occurred_at < last_event_at`) est **ignoré pour la projection** mais reste tracé dans `session_event` avec `metadata.ignoreReason = "STALE_EVENT"` (`RG-ID-INC-10-008/014`) ; `occurred_at` absent ⇒ horloge de réception (normaliseur). En l'absence de version fiable, la réconciliation périodique interroge Keycloak, source d'autorité (`RG-ID-INC-10-009`).

## 3. Snapshot `payload` & rejeu administrateur (`10-016`, `WP-ID-031`, migration `V15`)

- **`inbox_event.payload` (jsonb, nullable)** : snapshot des champs normalisés du contrat `evenements-keycloak-v1.2` persisté à la réception (`rawType`, `type`, `userId` Keycloak, `sessionId`, `clientId`, `occurredAt`, `ipAddress`, `userAgent`, `result`, `metadata` bornée). **Aucun secret** (`RG-ID-INC-10-012`) — seules les données déjà assainies par `KeycloakEventNormalizer`. `null` pour les lignes antérieures à `V15` : consultables, non rejouables.
- **`contractVersion`** (`v1.4`, `WP-ID-062`) : version du contrat producteur (`evenements-keycloak-vX.Y`) persistée dans le snapshot ; un **majeur différent** rend le snapshot non rejouable (`INVALID_STATE_TRANSITION`) — absent = compatibilité historique.
- **Administration contrôlée** (`RG-ID-INC-10-013`) :
  - `GET /api/v1/admin/inbox-events` — liste paginée bornée (`size` ≤ 100), filtres `status`/`from`/`to`, tri borné (`createdAt|updatedAt|status|eventType|attemptCount|receivedAt`) — permission `INBOX_EVENT_READ`.
  - `GET /api/v1/admin/inbox-events/{id}` — détail + payload — `INBOX_EVENT_READ`.
  - `POST /api/v1/admin/inbox-events/{id}/retry` — rejeu : claim `FAILED → RECEIVED` sous `FOR UPDATE SKIP LOCKED` (`409` si non `FAILED`, verrouillé ou payload absent), re-traitement du snapshot **sans appel Keycloak** via le pipeline commun `processInboxReceipt` (même dédup `dedup_key`/`external_event_id`, même watermark `10-014`), acquittement `PROCESSED`/`FAILED` ; audité `INBOX_EVENT_RETRY` (`actorId` = `sub` JWT, `correlationId` = trace) — permission `INBOX_EVENT_RETRY`.
- **Métriques harmonisées** (`10-015`) : compteur Micrometer `aspen.session.events` tags `outcome` ∈ `ignored|duplicate|stale|processed|failed` et `type` ∈ `SessionEventType` — couvre ingestion (polling + SPI), worker et rejeu admin, exposition `/actuator/prometheus`.

## 3bis. Worker Inbox & backoff (`10-009`/`10-010`, `V18`)

- **Traitement asynchrone** (`10-009`) : `@Scheduled` `aspen.session.inbox-worker-interval` (défaut `PT30S`) + advisory lock `700_004` — `drainDueInboxEvents` réclame par `FOR UPDATE SKIP LOCKED` les `RECEIVED` non acquittés et `FAILED` dont `next_attempt_at` est échu, lot borné `inbox-worker-batch` (≤500), puis pipeline `processInboxReceipt` mutualisé (snapshot `payload`, aucun appel Keycloak). Un claim incrémente `attempt_count` et lève le backoff avant traitement.
- **Backoff borné** (`10-010`) : échec ⇒ `FAILED` + `next_attempt_at = now + min(base * 2^(attempts-1), max)` (`inbox-backoff-base` `PT1M`, `inbox-backoff-max` `PT1H`) ; `attempt_count >= inbox-max-attempts` (défaut 20) ⇒ échec définitif (plus éligible, motif `last_error_*` conservé) ; `PROCESSED` ⇒ `next_attempt_at` effacé ; rejeu admin `10-016` réinitialise l'échéance.
- Éligibilité : `payload IS NOT NULL` (lignes pré-V15 non rejouables exclues), tri `received_at`.

## 4. Hors périmètre / reporté

| Exigence | Statut | Suite |
|---|---|---|
| `10-001/002` catalogue + contrat événementiel versionné | `IMPLEMENTED` | `WP-ID-025` : `catalogue-evenements-keycloak.md` (`evenements-keycloak-v1.2`) + `KeycloakEventCatalogue`/`KeycloakEventNormalizer` |
| `10-003` SPI listener | `PARTIALLY_IMPLEMENTED` (contrat `event-listener-spi-v1.0` + endpoint reçus ; jar provider Keycloak = artefact externe documenté §6) | `WP-ID-026` |
| `10-006` interface interne sécurisée de réception | `IMPLEMENTED` | `WP-ID-026` : `POST /api/v1/internal/session-events` + `InternalServiceAuthGuard` (allowlist + scopes) + IT |
| `10-009` traitement async dédié | `IMPLEMENTED` | `V18` + worker `processDueInboxEvents` (§3bis) |
| `10-010` backoff/lease Inbox | `IMPLEMENTED` | `next_attempt_at` + backoff borné + `max-attempts` (§3bis) |
| `10-012/013` checkpoints + chevauchements/pagination polling | `IMPLEMENTED` | `WP-ID-027` : `session_poll_checkpoint` (V13) + fenêtre chevauchante + pagination bornée |
| `10-015` harmonisation métriques événementielles | `IMPLEMENTED` | `WP-ID-031` : compteur `aspen.session.events` (`outcome`/`type`) sur tout le pipeline |
| `10-016` administration des événements en échec | `IMPLEMENTED` | `WP-ID-031` : §3 (payload V15 + endpoints admin + audit) |

## 4. Traçabilité

| Version | Date | WP | Changements |
|---|---|---|---|
| `inbox-events-v1.0` | 2026-12-16 | `WP-ID-024` | Table `inbox_event` (V12) + `InboxEventStatus` + refactor `ingestSingleEvent` (réception durable → traitement → acquittement atomique). |
| `inbox-events-v1.1` | 2026-12-16 | `WP-ID-030` | Ordonnancement `10-014` acté : tri `occurred_at` à l'ingestion, watermark `last_event_at`, stale tracé `STALE_EVENT`, `occurred_at` absent ⇒ horloge réception. |
| `inbox-events-v1.2` | 2026-12-16 | `WP-ID-031` | §3 : colonne `payload` jsonb (V15), endpoints admin `/api/v1/admin/inbox-events` (lecture + retry), métrique `aspen.session.events`. |
| `inbox-events-v1.3` | 2026-12-16 | `WP-ID-069/070` | §3bis : worker Inbox `@Scheduled` + advisory lock `700_004`, backoff `next_attempt_at` borné (V18), métriques backlog. |
| `inbox-events-v1.4` | 2026-12-16 | `WP-ID-062` | §3 : `contractVersion` dans le snapshot `payload` ; majeur incompatible ⇒ non rejouable (`INVALID_STATE_TRANSITION`). |

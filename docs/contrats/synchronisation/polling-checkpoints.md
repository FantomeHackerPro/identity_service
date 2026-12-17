# Polling des événements Keycloak & checkpoints — `polling-checkpoints-v1.0`

> Mécanisme de polling Admin `GET /events` étendu : pagination complète, fenêtre
> chevauchante et checkpoint durable (`ASP-ID-INC-10-011/012/013`, `WP-ID-027`,
> `RG-ID-INC-10-007/010`).

## 1. Fenêtre et chevauchement (`10-013`)

- Fenêtre balayée : `[today - pollingLookbackDays, today]` (`LocalDate`, granularité jour de
  l'API Admin `/events`).
- `aspen.session.polling-lookback-days` (défaut `1`, borné `0..7`) : la fenêtre **re-couvre**
  les événements tardifs et rattrape un poll manqué — les relectures sont absorbées par la
  déduplication `dedup_key` (`inbox_event` + `session_event.external_event_id`).
- **Aucun ordre global** n'est supposé (`RG-10-007`) : `occurredAt` porte l'horodatage source.

## 2. Pagination (`10-011`/`10-013`)

- Pages de `200` événements (`first = page * 200`, `max = 200`), boucle jusqu'à page courte ou
  vide — **toutes** les pages de la fenêtre sont consommées (avant : page unique `0..200`).
- Plafond `aspen.session.polling-max-pages` (défaut `10` → 2000 événements, borné `1..50`) :
  atteinte sur page pleine ⇒ `scanComplete=false`, la fenêtre sera rebalayée au prochain poll.

## 3. Checkpoint persistant (`10-012`, `RG-10-010`)

Table `session_poll_checkpoint` (migration `V13`) — une ligne par source
(`checkpoint_key = KEYCLOAK_EVENTS`) :

| Colonne | Rôle |
|---|---|
| `window_from` / `window_to` | dernière fenêtre balayée |
| `max_event_time` | plus ancien `occurredAt` observé sur la fenêtre |
| `events_seen` | volume d'événements lus (toutes pages) |
| `scan_complete` | `true` si la dernière page était courte/vide (scan exhaustif) |
| `created_at` / `updated_at` | audit |

- **Progression après persistance** (`RG-10-010`) : le checkpoint n'est écrit qu'**après** la
  boucle d'ingestion complète — jamais avant l'acquittement des événements.
- Échec Keycloak en cours de pagination : les pages déjà ingérées le restent (Inbox), le
  checkpoint enregistre `scan_complete=false` — reprise naturelle au poll suivant.
- Échec d'écriture du checkpoint : journalisé, ne bloque pas le poll (les événements sont déjà
  durables ; la fenêtre sera rebalayée — dédup absorbe).

## 4. Concurrence

- Polling sous advisory lock PostgreSQL `700_001` (une seule instance poll à la fois) ;
  l'endpoint SPI `/internal/session-events` alimente la même Inbox sans verrou de poll.
- `session_poll_checkpoint` upsert par `checkpoint_key` PK — pas de ligne orpheline.

## 5. Traçabilité

| Exigence | Couverture |
|---|---|
| `10-011` étendre le polling | pagination multi-pages `ingestEventWindow` |
| `10-012` checkpoints persistés | table V13 + `persistPollCheckpoint` après ingestion |
| `10-013` chevauchements + pagination | `polling-lookback-days` + boucle pages + `scan_complete` |
| `RG-10-007/010` | pas d'ordre global ; checkpoint post-persistance |

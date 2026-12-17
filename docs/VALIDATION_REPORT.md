
## §29 — WP-ID-027 : Polling natif étendu & checkpoints persistés (`LOT-ID-10`, `P1`)

| Contrôle | Statut réel | Résultat observé |
|---|---|---|
| **Pagination multi-pages (`10-011/013`)** | **PASS** | `ingestEventWindow` boucle `first=page*200`/`max=200` jusqu'à page courte/vide ou plafond `aspen.session.polling-max-pages` (défaut 10, borné `1..50`) ; page pleine au plafond ⇒ `scan_complete=false`, fenêtre rebalayée au poll suivant — 8 tests unitaires provider |
| **Checkpoint durable (`10-012`, `RG-10-010`)** | **PASS** | Table `session_poll_checkpoint` (migration `V13`, EXPAND_CONTRACT, `CHECK` fenêtre/`events_seen`) + `persistPollCheckpoint` écrit **après** l'ingestion complète (jamais avant acquittement) ; échec checkpoint journalisé sans bloquer le poll ; `SessionPollCheckpointRepositoryIntegrationTest` 2/2 (upsert PK + contraintes) |
| **Chevauchement fenêtre (`10-013`)** | **PASS** | `polling-lookback-days` (défaut `1`, borné `0..7`) : fenêtre `[today-lookback, today]` re-couvre les retards et rattrape un poll manqué ; relectures absorbées par `dedup_key` Inbox/`external_event_id` |
| **Pas d'ordre global (`RG-10-007`)** | **PASS** | `occurredAt` = horodatage source Keycloak (fallback horloge) ; `max_event_time` = plus ancien observé — aucune hypothèse de tri |
| **Compilation** | **PASS** | `274` classes main + tests |
| **Formatage (`spotless:check`)** | **PASS** | `346/346` fichiers Java conformes |
| **Suite de tests complète (`surefire`)** | **PASS** | **`300` tests exécutés, `0` échec, `0` erreur, `0` ignoré** |
| **Couverture JaCoCo** | **MESURÉE** | Instruction `83,65 %`, Branche `60,22 %`, Ligne `83,48 %` |
| **`BUILD SUCCESS`** | **PASS** | `Total time: 03:42 min` (`.\mvnw.cmd verify`) |

**Conséquence traçabilité** : `WP-ID-027` → `DONE` ; `ASP-ID-INC-10-011/012/013` → `IMPLEMENTED` (`PRESERVE`) ; `RG-ID-INC-10-007/010` → `IMPLEMENTED` ; `CA-ID-INC-10-009/010/011` → `VALIDATED`. **Reste `LOT-ID-10` P1** : `10-009` async, `10-010` backoff Inbox, `10-014` ordre (`WP-ID-030`), `10-015/016` (`WP-ID-031`/backlog).

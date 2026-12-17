# Réconciliation Identity ↔ Keycloak — `reconciliation-v1.0`

> **Version** : `reconciliation-v1.1` (`LOT-ID-11` phases 1-2, `ASP-ID-INC-11-001..014`, `INC-03`)
> **Objet** : détection, classification, traçabilité et résolution contrôlée des divergences entre l'autorité Identity (`user_identity`) et sa réplique Keycloak.

## 1. Modèle (migrations `V17`)

### `reconciliation_run`

| Colonne | Rôle |
|---|---|
| `run_type` | `INCREMENTAL` / `FULL` / `TARGETED` (`chk_reconciliation_run_type`) |
| `status` | `RUNNING` → `COMPLETED` / `FAILED` (`chk_reconciliation_run_status`) |
| `triggered_by` | `sub` JWT admin, `scheduler` ou `trace:*` |
| `window_start` / `window_end` | Fenêtre d'analyse |
| `identities_scanned` | Identités effectivement comparées |
| `divergences_*` | Compteurs par état (`detected`, `auto_resolved`, `pending_human`, `escalated`, `blocked`) — `CHECK >= 0` |
| `error_message` | Cause bornée (2000 car.) si `FAILED` |
| `started_at` / `completed_at` | Horodatage exécution |

### `reconciliation_divergence`

| Colonne | Rôle |
|---|---|
| `run_id` | FK `reconciliation_run` (`ON DELETE CASCADE`) |
| `user_identity_id` | Identité ASPEN concernée (UUID, pas de FK dure vers un autre module — ici même module `identity`) |
| `attribute` | Attribut catalogue (`firstName`, `lastName`, `email`, `username`, `keycloakUser`) |
| `local_value` / `remote_value` | Valeurs **assainies** — jamais de secret ni donnée d'authentification (`RG-10-012`-like) |
| `severity` | `INFO` / `WARNING` / `CRITICAL` (`11-005`) |
| `policy` | `AUTO_FIX_LOCAL` / `HUMAN_REVIEW` / `ESCALATE_SECURITY` / `BLOCK_AUTO_FIX` (`11-006/010`) |
| `status` | `OPEN` / `AUTO_RESOLVED` / `AUTO_FIX_FAILED` / `PENDING_HUMAN` / `ESCALATED` / `BLOCKED` / `RESOLVED` |
| `resolution` / `resolution_note` / `resolved_by` / `resolved_at` | Décision humaine (`APPLY_LOCAL` / `APPLY_REMOTE` / `IGNORE`) + traçabilité (`11-013/014`) |

Unicité `(run_id, user_identity_id, attribute)` : une divergence par attribut par exécution.

## 2. Périmètre de comparaison (`11-004`)

Seuls les attributs **répliqués** du catalogue `attributs-utilisateur-v1.2` sont comparés, selon leur source d'autorité `IDENTITY_DB` :

| Attribut | Sévérité | Politique | Correction automatique |
|---|---|---|---|
| `firstName` / `lastName` (`REPLICATE_ON_WRITE`) | `WARNING` | `AUTO_FIX_LOCAL` | `PUT users/{id}` (`updateUserProfile`) — `IDENTITY_DB` font foi |
| `email` / `username` (`REPLICATE_ON_PROVISIONING`) | `CRITICAL` | `HUMAN_REVIEW` | **Jamais** automatique (`11-008/010`) → `PENDING_HUMAN` |
| `keycloakUser` (lien absent : `keycloak_user_id` local nul ou utilisateur Keycloak introuvable) | `CRITICAL` | `ESCALATE_SECURITY` | `ESCALATED` — jamais de provisionnement automatique |

Les attributs `NOT_REPLICATED`/`SYSTEM`/`KEYCLOAK_TO_IDENTITY_READ_ONLY` ne sont pas comparés (pas de double source de vérité — `RG-08-002/010`).

## 3. Exécutions (`11-001/002/003`)

- `INCREMENTAL` : identités `deleted_at IS NULL` avec `updated_at > started_at` du dernier run **ou** `keycloak_sync_status = FAILED` (reprise des échecs `DEC-IMPL-38`), tri `updated_at`, lot borné `aspen.reconciliation.batch-size` (défaut 200, max 1000).
- `FULL` : toutes les identités non supprimées, même borne par exécution.
- `TARGETED` : une `identityId` (404 si inexistante).
- Planification : `@Scheduled` incremental (`aspen.reconciliation.incremental-interval`, défaut `PT15M`) + full (`full-interval`, défaut `P1D`), désactivable (`scheduling-enabled`).

## 4. Pipeline transactionnel (AGENTS §5)

```
[Tx1] run RUNNING + sélection candidats (SELECT borné)
   │  (hors tx) par identité : lecture locale + GET Keycloak
   │  comparaison → divergences ; auto-fix AUTO_FIX_LOCAL via PUT users/{id}
   │  (hors tx) jamais d'appel réseau dans une transaction
[Tx2] par identité : persistance divergences (statuts finaux)
[Tx3] run COMPLETED + compteurs + audit RECONCILIATION_RUN
   └─ exception → run FAILED + audit RECONCILIATION_RUN (recordFailure)
```

Correction auto (`11-007`) : uniquement `AUTO_FIX_LOCAL` (noms). Échec Keycloak ⇒ `AUTO_FIX_FAILED` (pas de `FAILED` de run pour une divergence unitaire). Divergences `email`/`username` ⇒ `PENDING_HUMAN` ; lien cassé ⇒ `ESCALATED` (escalade Security/ops `11-009`).

## 5. API admin (`11-013/014`)

Base `/api/v1/admin/reconciliation` — permissions `RECONCILIATION_READ` / `RECONCILIATION_RUN` / `RECONCILIATION_RESOLVE` (catalogue `PermissionCode`, fail-closed `503`) :

| Endpoint | Rôle |
|---|---|
| `POST /runs` | Déclenchement manuel `{runType, identityId?}` |
| `GET /runs` / `GET /runs/{id}` | Historique des exécutions (filtres `type`/`status`, tri whitelisté, `size` ≤ 100) |
| `GET /divergences` / `GET /divergences/{id}` | Consultation des divergences (filtres `runId`/`status`) |
| `POST /divergences/{id}/resolve` | Décision humaine `{decision, note?}` — `409` si non résolvable |

### Décisions (`11-008`)

- `IGNORE` → `RESOLVED` sans correction.
- `APPLY_LOCAL` → pousse `local_value` vers Keycloak : noms via `updateUserProfile`, `email`/`username` via `updateUserAccountFields` (`PUT users/{id}`). Refusé (`400`) sur divergence de lien `keycloakUser`.
- `APPLY_REMOTE` → rapatrie `remote_value` en local **noms uniquement** (normalisation `ContactNormalizer`) ; refusé (`400`) sur `email`/`username` (données sensibles — changement d'identifiant = workflow dédié).
- Traçabilité : `resolved_by` (sub JWT), `resolved_at`, `resolution_note`, audit `RECONCILIATION_DIVERGENCE_RESOLVE`.

### Garde d'obsolescence (`RG-ID-INC-11-006`, phase 2)

Avant tout `APPLY_LOCAL`/`APPLY_REMOTE` (`IGNORE` exempté), la valeur distante est **relue** chez Keycloak (`GET /users/{id}`) et comparée à `remote_value` enregistré :

- identique → application normale ;
- différente (ou utilisateur disparu) → divergence **rafraîchie** (`remote_value` = valeur courante, statut repassé `OPEN` si encore résolvable) et résolution rejetée **`409 CONCURRENT_MODIFICATION`** — une décision humaine n'est jamais appliquée sur une divergence périmée.

### Rétention (`11-014` EXTEND, phase 2)

`@Scheduled` quotidien (`retention-purge-interval`, `P1D`) : suppression des `reconciliation_run` plus vieux que `aspen.reconciliation.retention` (défaut `P90D`) par lot borné (500), divergences supprimées explicitement puis runs (`FK ON DELETE CASCADE` en filet) ; métrique `aspen.reconciliation.purged_runs`.

## 6. Observabilité (`11-014`)

- Compteurs Micrometer : `aspen.reconciliation.runs{result=completed|failed}`, `aspen.reconciliation.auto_fixes{result=applied|failed}` — exposition `/actuator/prometheus`.
- Audit : `RECONCILIATION_RUN` (succès/échec, compteurs) + `RECONCILIATION_DIVERGENCE_RESOLVE`.

## 7. Hors périmètre (phase 2+)

| Sujet | Suite |
|---|---|
| Conflits `user_contact` (coordonnées secondaires) | Extension du comparateur (`11-004` itératif) |
| Escalade Security Service formelle (`11-009` dédié) | Notification/événement vers Security (`DEC-INT-SEC-*`) — consigné `OPEN-DEC-09` (pas de contrat existant, `DEV-AI-11`) |
| `APPLY_REMOTE` sur email/username | Workflow de vérification dédié (changement d'identifiant) |
| Rétention/purge des runs | Politique `aspen.audit.retention`-like (`11-015` n'existe pas — rétention à arbitre) |
| UI de validation humaine | Frontend (hors dépôt) |

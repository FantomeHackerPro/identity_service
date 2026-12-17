# Runbook — ASPEN Identity Service (`WP-ID-071`, `INC-19-060`)

> Procédures de diagnostic et de traitement des incidents adossées aux alertes
> [`alertes-prometheus.yml`](./alertes-prometheus.yml) et au dashboard
> [`dashboard-identity-service.json`](./dashboard-identity-service.json).
> Endpoint métriques : `GET /actuator/prometheus` (JWT requis — `401` sinon).

## 1. Backlog Outbox (`AspenOperationsBacklogHigh` / `Critical`)

**Symptôme** : `aspen_operations_backlog` > 50 (warning) / > 200 (critical) pendant 10 min.

**Diagnostic** :
1. `SELECT status, count(*) FROM account_operation GROUP BY status;` — part des `FAILED` échus.
2. `SELECT operation_type, error_code, count(*) FROM account_operation WHERE status='FAILED' GROUP BY 1,2 ORDER BY 3 DESC;`
3. Corréler avec `AspenKeycloakCallsFailing` : si Keycloak est dégradé, les échecs sont transitoires et le backoff `aspen.operations.retry.*` absorbe la reprise.
4. Si `error_code` dominant = `LOCAL_PERSISTENCE_ERROR` → incident base de données, pas Keycloak.

**Traitement** :
- Transitoire : laisser le worker (`aspen.operations.worker.fixed-delay`, défaut `PT15S`) reprendre ; backoff exponentiel + jitter bornés.
- Définitif (`next_retry_at IS NULL`) : inspection manuelle — `POST /api/v1/admin/account-operations/{id}/retry` après correction de la cause ; jamais de suppression manuelle (piste d'audit).
- Saturation durable : escalade exploitation ; envisager gel des écritures amont.

## 2. Backlog Inbox (`AspenInboxBacklogHigh`)

**Symptôme** : `aspen_session_inbox_backlog` > 100 pendant 10 min.

**Diagnostic** :
1. `SELECT status, count(*) FROM inbox_event GROUP BY status;`
2. `SELECT failure_reason, count(*) FROM inbox_event WHERE status='FAILED' GROUP BY 1;`
3. `UNREPLAYABLE_PAYLOAD` → événement reçu avant migration V15 (payload absent) : non rejouable, à clôturer manuellement après analyse ; les suivants sont rejouables.

**Traitement** :
- Événements `RECEIVED`/`FAILED` échus : rejoués automatiquement par `processDueInboxEvents` (`PT30S`, backoff `inbox-backoff-*`, plafond 20 tentatives).
- Rejeu manuel ciblé : `POST /api/v1/admin/inbox-events/{id}/retry` (`INBOX_EVENT_RETRY`).
- Consultation : `GET /api/v1/admin/inbox-events?status=FAILED&from=…&to=…`.

## 3. Révocation de session en échec (`AspenSessionRevocationFailures`)

**Symptôme** : `increase(aspen_session_revocations_total{outcome="failure"}[15m]) > 0`.

**Diagnostic** :
1. Identifier le scope (`OWN_SINGLE`/`OWN_OTHERS`/`ADMIN_SINGLE`/`ADMIN_ALL`) et l'utilisateur via `audit_entry` (`SESSION_REVOKE*`).
2. Vérifier `user_session.status` : la projection locale est-elle `REVOKED` alors que Keycloak a échoué ? (ordre Security-First `12-010` : restriction locale d'abord pour SUSPEND/DISABLE/DELETE ; pour les révocations pures, l'échec distant laisse la session Keycloak active.)
3. `GET /admin/realms/aspen/users/{id}/sessions` côté Keycloak pour confirmer l'état réel.

**Traitement** :
- Relancer la révocation (`DELETE /sessions/{id}` côté API ou endpoint admin équivalent) une fois Keycloak rétabli.
- Si impossible : escalade sécurité — une session révoquée côté Intent mais active côté Keycloak est un risque résiduel à traiter sous 1 h.

## 4. Décisions Security en timeout (`AspenSecurityDecisionTimeouts`) — **critical**

**Symptôme** : `increase(aspen_security_authorization_timeouts_total[15m]) > 0`.

**Diagnostic** : health check `GET /actuator/health` du service Security ; `AspenOutboundCallsFailing` concomitant ⇒ cause partagée.

**Traitement** : restaurer Security Service. Le comportement est **fail-closed** : les requêtes protégées renvoient `503` — c'est le comportement attendu, ne pas « contourner ».

## 5. Réconciliation en échec (`AspenReconciliationRunFailed` / `AutoFixFailed`)

**Diagnostic** :
1. `GET /api/v1/admin/reconciliation/runs` — dernier run `FAILED` avec motif.
2. `GET /api/v1/admin/reconciliation/divergences?status=AUTO_FIX_FAILED` ou `PENDING_HUMAN`/`ESCALATED`.

**Traitement** :
- `AUTO_FIX_FAILED` : `POST /divergences/{id}/resolve` avec `APPLY_LOCAL` après correction de la cause Keycloak (la garde d'obsolescence renvoie `409` si la valeur distante a changé — relire avant de retenter).
- `PENDING_HUMAN` (email/username) : décision humaine obligatoire — jamais d'auto-fix sur identifiants.
- `ESCALATED` (lien `keycloakUser` cassé) : escalade Security (`OPEN-DEC-09` pour le canal formel ; en attendant, traiter manuellement via admin Keycloak + réconciliation ciblée `POST /runs` `TARGETED`).

### 5bis. Comptes remote-only (`AspenRemoteOnlyUsersDetected`, anti-résurrection `INC-20-054`)

**Signification** : le run `FULL` a compté plus d'utilisateurs dans le realm Keycloak
(`GET /users/count`) que d'identités locales avec `keycloakUserId` renseigné. Causes possibles :
compte recréé manuellement dans Keycloak (contournement), restauration partielle (PITR/dump),
orphelin d'un DELETE raté.

**Diagnostic** : la valeur est dans la jauge `aspen_reconciliation_remote_only_users` et la
métadonnée `remoteOnlyUsers` de l'audit `RECONCILIATION_RUN` du dernier run FULL.

**Traitement** : revue humaine obligatoire — inventorier les utilisateurs Keycloak sans
`aspenIdentityId` correspondant (`GET /admin/realms/{realm}/users` côté admin), décider par
compte : lier (`APPLY`), désactiver (`enabled=false`), ou escalader. **Jamais** de suppression
automatique ni d'écriture Keycloak hors contrat (DEV-AI-10/11). Après un PITR, ce signal est
attendu : comparer la liste aux comptes supprimés entre le point de restauration et now.

## 6. Appels Keycloak dégradés (`AspenKeycloakCallsFailing`)

**Diagnostic** : `sum(rate(aspen_keycloak_calls_seconds_count{outcome="failure"}[10m])) / total > 20 %`. Découper par `operation` (`create_user`, `update_user_profile`, `list_sessions`…) pour isoler l'opération dégradée.

**Traitement** : cause côté Keycloak (realm, base, réseau). Les opérations métier sont **non bloquantes** par conception : `IDENTITY_DB` fait foi, `keycloak_sync_status=FAILED` + backoff Outbox ; la réconciliation `INC-11` rattrape les écarts.

## 7. Santé générale

- **Latence API** : `aspen_security_authorization_checks_seconds` (décision Security), `aspen_keycloak_calls_seconds`, `aspen_outbound_calls_seconds`, `aspen_project_calls_seconds`, `aspen_objectstorage_calls_seconds`.
- **JVM/datasource** : `process_cpu_usage`, `jvm_memory_*`, `hikaricp_connections_{active,pending}` — alerte maison si `hikaricp_connections_pending > 0` pendant 5 min (contention pool).
- **Purge** : compteurs `aspen.operations.purged`, `aspen.audit.purged`, `aspen.reconciliation.purged_runs` — une absence prolongée de purge peut signaler un verrou consultatif bloqué (`700_003..700_006`).

## 8. Corrélation logs ↔ métriques ↔ audit

- `traceId` propagé via `CorrelationIdFilter` (MDC) et `CorrelationIdPropagationInterceptor` (sortant) — retrouver une opération dans les logs par son `traceId`, puis l'audit `audit_entry` par `actor`/`action`/`target_id`.
- Tracing distribué OpenTelemetry : `INC-19-051/052` non livré (dépendance à justifier `DEV-AI-07`) — en attendant, corrélation par `traceId` + timestamps.

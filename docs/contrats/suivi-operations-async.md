# Suivi des opérations asynchrones — contrat consommateur — `async-ops-v1.0`

> **Version** : `async-ops-v1.0` (`WP-ID-063`, `ASP-ID-INC-18-054`, `CA-ID-INC-18-056`)
> **Objet** : comment un consommateur (Frontend, service ASPEN) suit une opération
> interservices longue sans appel réseau dans la requête initiale. Vue
> implémentation/producteur : `synchronisation/account-operation-outbox.md`
> (`sync-outbox-v1.5`).

## 1. Principe

Toute mutation déclenchant un effet distant (Keycloak, Security, PM, Object
Storage) est d'abord persistée comme `account_operation` en transaction courte,
avant l'appel réseau. Le consommateur reçoit la réponse métier immédiate ; le
résultat distant est reflété par le statut de la ressource et/ou par la
consultation des opérations.

## 2. Cycle de vie exposé (`OperationStatus`)

```
PENDING → PROCESSING → COMPLETED
                 ├──→ FAILED (retry automatique planifié si nextRetryAt ≠ null)
                 └──→ FAILED définitif (nextRetryAt = null)
PENDING/PROCESSING → CANCELLED (annulation explicite)
```

`COMPLETED`/`CANCELLED` sont terminaux. `FAILED` avec `nextRetryAt` échu est
rejoué par le worker Outbox (backoff exponentiel + jitter, borné par
`aspen.operations.retry.max-attempts`).

## 3. Endpoints de consultation et reprise

| Méthode | Chemin | Permission | Usage |
|---|---|---|---|
| GET | `/api/v1/admin/account-operations` | `ACCOUNT_OPERATION_READ` | Liste paginée filtrable : `status`, `operationType`, `from`, `to` (ISO-8601), `page`, `size` (borné), `sort` |
| POST | `/api/v1/admin/account-operations/{id}/retry` | `ACCOUNT_OPERATION_RETRY` | Reprise contrôlée d'une opération `FAILED` éligible (`409` si non rejouable/en cours) |

## 4. Champs du `AccountOperationResponse`

`id`, `userId`, `operationType` (`CREATE_IDENTITY`, `LINK_KEYCLOAK`,
`VERIFY_EMAIL_SYNC`, `CHANGE_EMAIL`, `REVOKE_SESSIONS`, `DISABLE_KEYCLOAK`,
`ENABLE_KEYCLOAK`, `FILE_UPLOAD_INIT`, `FILE_DELETE`, `RESEND_ACTIVATION`),
`targetSystem`, `targetStatus`, `status`, `attemptCount`, `idempotencyKey`,
`correlationId` (= `X-Correlation-Id` de la requête d'origine), `lastErrorCode`,
`lastErrorMessage`, `createdAt`, `updatedAt`, `nextRetryAt`, `completedAt`.
Dates ISO-8601 UTC.

## 5. Règles pour le consommateur

- **Pas de retry côté client** sur les mutations (`AGENTS` frontend, BP-23) :
  une opération `FAILED` est reprise par le worker ou par un admin via
  `/{id}/retry` — jamais en ré-émettant la mutation initiale.
- `correlationId` permet de relier l'opération à la trace applicative
  (`X-Correlation-Id` propagé de bout en bout, voir `appels-sortants.md`).
- Les erreurs de l'opération distante ne sont **pas** renvoyées au client de la
  mutation initiale : seul le statut de la ressource (`keycloakSyncStatus`,
  `status` de cycle de vie) et `lastErrorCode`/admin en portent trace.
- `409 CONCURRENT_MODIFICATION` possible sur les transitions concurrents
  (verrou optimiste `@Version`).

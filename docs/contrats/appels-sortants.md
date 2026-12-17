# Appels sortants — résilience & corrélation mutualisées — `outbound-resilience-v1.0`

> **Version** : `outbound-resilience-v1.0` (`WP-ID-063`, `ASP-ID-INC-18-052/053`)
> **Objet** : politique unique des appels HTTP sortants d'Identity Service vers
> les dépendances (Security, Keycloak, PM, Notification, Object Storage) —
> timeouts, retries, bulkhead, circuit breaker, propagation
> `X-Correlation-Id` et `Authorization`.

## 1. Exécuteur mutualisé (`ASP-ID-INC-18-052`)

`OutboundCallExecutor` (`configs/web/OutboundCallExecutorProvider`, bean
`outboundCallExecutor`) est **l'unique point d'entrée** des appels sortants
interservices :

- **Timeouts explicites** : `connectionTimeout`/`readTimeout` par dépendance
  (`aspen.integrations.*`, `RestClientSupport` — `HttpClient` JDK, HTTP/1.1).
- **Retries bornés** : `aspen.operations.retry.*` (`maxAttempts`,
  `initialInterval`, `multiplier`) uniquement sur erreurs transitoires décidées
  par `OutboundFailurePolicies` (`429`, `5xx`, réseau/timeout) — jamais sur les
  erreurs métier.
- **Bulkhead** : `Semaphore` par dépendance (`resilience.max-concurrent-calls`).
- **Circuit breaker fail-closed** : seuil d'échecs consécutifs → `OPEN`
  (`open-duration`), sonde `HALF_OPEN` unique ; saturation/circuit ouvert ⇒
  `503 DEPENDENCY_UNAVAILABLE`.
- **Métriques** : `aspen.outbound.calls{dependency,operation,outcome}`.

## 2. Chaîne d'intercepteurs par client

| Client | `OutboundAuthInterceptor` (JWT service) | `CorrelationIdPropagationInterceptor` | Bearer utilisateur |
|---|---|---|---|
| Security Service (`SecurityClientConfiguration`) | ✔ | ✔ | via `OutboundAuthInterceptor` |
| PM / Notification / Object Storage | ✔ | ✔ | via `OutboundAuthInterceptor` |
| Service Token (Keycloak `client_credentials`) | — | ✔ | — |
| **Keycloak Admin** (`KeycloakAdminServiceProvider`) | — | ✔ (`WP-ID-063`) | — |

`CorrelationIdPropagationInterceptor` propage le `X-Correlation-Id` du MDC
(alimenté par `CorrelationIdFilter` en entrée) ; `BearerTokenPropagationInterceptor`
propage le JWT utilisateur quand le contexte est propagé. Sans contexte HTTP
(worker, polling, réconciliation) aucun en-tête n'est ajouté — comportement
attendu.

## 3. Exception documentée — Keycloak Admin

`KeycloakAdminServiceProvider` conserve une politique dédiée, **assumée** :
cache de token admin (`client_credentials`) avec verrou, retry unique sur `401`
(token refresh), métriques `aspen.keycloak.calls{operation,outcome}`. Il n'est
**pas** routé par `OutboundCallExecutor` car ses appels servent aussi les flux
d'arrière-plan (polling événements, réconciliation, outbox worker) où la sémantique
retry/bulkhead par requête utilisateur ne s'applique pas. La propagation
`X-Correlation-Id` est néanmoins assurée (`WP-ID-063`).

## 4. Corrélation de bout en bout (`ASP-ID-INC-18-053`)

`CorrelationIdFilter` (entrée) : lit `X-Correlation-Id` (sanitizé
`^[a-zA-Z0-9._-]{1,100}$`, sinon UUID généré), alimente MDC `traceId`, attribut
requête et en-tête de réponse. `CorrelationIdFilter.resolveTraceId` alimente
`traceId` des réponses d'erreur et `correlationId` des `account_operation`
(voir `suivi-operations-async.md` §4) — traçabilité complète saisie → décision
Security → opération Outbox → audit.

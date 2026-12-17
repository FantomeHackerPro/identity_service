# Event Listener SPI Keycloak — `event-listener-spi-v1.0`

> Contrat du listener SPI côté Keycloak et de son interface de réception côté Identity Service
> (`ASP-ID-INC-10-003` SPI compatible, `ASP-ID-INC-10-006` interface interne sécurisée,
> `WP-ID-026`). Réception : `POST /api/v1/internal/session-events`.

## 1. Répartition des responsabilités

| Composant | Localisation | Rôle |
|---|---|---|
| Event Listener SPI (`keycloak-event-listener`) | **provider jar Keycloak** (artefact déployé dans `providers/` du serveur Keycloak — hors de ce dépôt, voir §6) | Capture les événements realm, filtre le catalogue `evenements-keycloak-v1.1`, pousse par lots HTTPS vers Identity |
| `InternalSessionEventRestController` | Identity Service (`session/controllers/api`) | Endpoint interne `POST /api/v1/internal/session-events` — auth service, ingestion Inbox |
| `SessionSyncService.ingestPushedEvents` | Identity Service | Pipeline Inbox identique au polling (`WP-ID-024`/`025`) |
| Polling Admin `GET /events` | Identity Service (`SessionSyncServiceProvider`) | Voie de secours — **doublons neutralisés** par `dedup_key` (`RG-ID-INC-10-006`) |

## 2. Contrat de poussée (payload)

- `POST /api/v1/internal/session-events`, `Content-Type: application/json`, corps :
  `{"events": [ <KeycloakUserEventRepresentation>, ... ]}` — **au plus 200 événements** par appel.
- Chaque événement reprend la forme Admin `GET /events` : `id`, `time` (epoch ms), `type`,
  `realmId`, `clientId`, `userId`, `sessionId`, `ipAddress`, `error`, `details`.
- Seuls les types du catalogue `evenements-keycloak-v1.1` sont poussés ; les autres sont filtrés
  côté SPI (économie de bande passante — le serveur ignorerait de toute façon).
- **Aucun secret** dans le payload : ni token, ni `Authorization`, ni credential (`RG-ID-INC-10-012`).

## 3. Sécurité de l'interface (`RG-ID-INC-10-001`)

- JWT Bearer **technique** `client_credentials` Keycloak (client de service dédié, ex.
  `aspen-event-listener`) — jamais de jeton utilisateur.
- Double barrière `InternalServiceAuthGuard` : `azp`/`client_id` ∈
  `aspen.security.internal.allowed-client-ids` **et** scopes ∈ `aspen.security.internal.required-scopes`.
- Échec ⇒ `403 PERMISSION_DENIED` ; payload invalide ⇒ `400` ; succès ⇒ `202` +
  `{received, ingested}`.
- L'endpoint est classé `INTERNAL_SERVICE` (`EndpointSecurityCatalog` + `EndpointExemptions`) :
  authentification JWT obligatoire, **pas** d'évaluation Security Service (anti-boucle).

## 4. Sémantique de livraison (`RG-ID-INC-10-004/005`)

- **At-least-once** : le SPI ré-émet un lot en cas de timeout/5xx avec backoff borné ; la
  ré-émission est sans danger — l'Inbox déduplique (`dedup_key` = `externalEventId`).
- **202 = reçu**, pas « traité » : l'acquittement durable est `inbox_event.PROCESSED` dans la
  transaction de traitement. Un `202` peut donc précéder le traitement effectif — le polling
  reste la voie de secours.
- **Non bloquant** (`ASP-ID-INC-10-005`) : le listener ne doit jamais faire échouer ni ralentir
  significativement le parcours d'authentification Keycloak — envoi asynchrone borné (file
  interne, taille et délai max documentés côté SPI), abandon après N tentatives.
- **Pas de dépendance circulaire** (`RG-ID-INC-10-011`) : le SPI ne consomme que l'Admin API
  events et un endpoint HTTP ; Identity ne dépend pas du SPI.
- **Ordre non garanti** (`RG-ID-INC-10-007`) : aucun ordre de livraison n'est supposé ;
  `occurredAt` porte l'horodatage source.

## 5. Déduplication SPI ↔ polling

- `externalEventId` = `id` Keycloak si présent, sinon `hash:` SHA-256 du tuple canonique —
  **identique** pour les deux voies ⇒ un événement reçu par SPI puis re-lu par polling (ou
  inversement) produit **une seule** ligne `session_event` (`existsByExternalEventId` +
  `uq_inbox_event_dedup_key` + `uq_session_event_external_event_id`).

## 6. Artefact SPI (hors dépôt)

Le provider jar `keycloak-event-listener` est un artefact Keycloak (`org.keycloak.events.EventListenerProviderFactory`)
à construire et déployer dans `providers/` — **non livré par ce service** (pas de dépendance
`keycloak-server-spi` ici, `DEV-AI-07`/`DEV-AI-11`). Le présent contrat + l'endpoint constituent
la moitié Identity ; la moitié Keycloak (filtrage catalogue, file d'envoi, backoff) est
spécifiée ici pour l'implémentation ultérieure. En l'absence du SPI déployé, le polling
`GET /events` reste la source unique — comportement actuel inchangé.

## 7. Traçabilité

| Exigence | Couverture |
|---|---|
| `10-003` SPI compatible | contrat §2-§6 (artefact Keycloak documenté, endpoint compatible) |
| `10-006` interface interne sécurisée | `POST /api/v1/internal/session-events` + `InternalServiceAuthGuard` + IT |
| `10-004/005` publication/non-blocage | §4 (at-least-once, 202 avant traitement, SPI async borné) |
| `RG-10-001/002/006/012` | §3 auth, §2 contrat versionné, §5 dédup, §2 pas de secrets |

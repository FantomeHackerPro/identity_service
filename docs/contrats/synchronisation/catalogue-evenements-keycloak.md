# Catalogue des événements Keycloak — `evenements-keycloak-v1.2`

> Contrat événementiel versionné ASPEN (`ASP-ID-INC-10-001` catalogue, `ASP-ID-INC-10-002`
> contrat versionné, `WP-ID-025`). Source machine : `KeycloakEventCatalogue` +
> `KeycloakEventNormalizer` (`session/services`).

## 1. Source et transport

- **Source** : Keycloak Admin API `GET /admin/realms/{realm}/events` (polling existant,
  `SessionSyncServiceProvider.pollKeycloakEvents`, fenêtre glissante J-1→J).
- **Réception** : chaque événement brut est normalisé **avant** toute persistance ; les
  événements hors catalogue ou incomplets (`userId` absent) sont ignorés sans écriture.
- **Persistance** : `inbox_event` (réception dédupliquée `dedup_key`) puis `session_event` +
  `user_session` — voir [`inbox-evenements.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/synchronisation/inbox-evenements.md).

## 2. Types consommés (mapping canonique)

| Type Keycloak brut | `SessionEventType` normalisé | Effet projection |
|---|---|---|
| `LOGIN` | `LOGIN` | `user_session` upsert `ACTIVE` si `result=SUCCESS` |
| `LOGIN_ERROR` | `LOGIN` | événement seul (`result=FAILURE`) |
| `LOGOUT` | `LOGOUT` | `user_session` → `TERMINATED`/`ended_at` si session connue (fin naturelle — `ASP-ID-INC-12-005`) |
| `LOGOUT_ERROR` | `LOGOUT` | événement seul (`result=FAILURE`) |
| `USER_SESSION_CREATE` | `SESSION_CREATED` | événement seul |
| `USER_SESSION_DELETE` | `SESSION_REVOKED` | `user_session` → `REVOKED`/`ended_at` si session connue (révocation — `ASP-ID-INC-12-005`) |
| `REMOVE_SESSION` | `SESSION_REVOKED` | `user_session` → `REVOKED`/`ended_at` si session connue |
| `UPDATE_PASSWORD` | `CREDENTIAL_UPDATED` | **toutes** les `user_session` `ACTIVE` de l'utilisateur → `REVOKED`/`ended_at` (`ASP-ID-INC-14-017`, `DEC-IMPL-45`) ; `session_event.session_id = NULL` |
| `UPDATE_CREDENTIAL` | `CREDENTIAL_UPDATED` | idem `UPDATE_PASSWORD` |

- `CREDENTIAL_UPDATED` est un événement **au niveau utilisateur** : il ignore le `sessionId`
  éventuel porté par l'événement et révoque l'intégralité des sessions `ACTIVE` — y compris la
  session à l'origine du changement de credential. Le watermark `last_event_at` protège chaque
  session contre un événement credential plus ancien que son dernier événement appliqué.
- Comparaison **insensible à la casse et aux espaces** (`strip` + `toUpperCase(Locale.ROOT)`).
- Tout autre type (`REGISTER`, événements admin, etc.) est **ignoré**.
- `SessionEventType.SESSION_SYNCED` / `SESSION_REVOCATION_FAILED` / `SESSION_STATE_UNKNOWN`
  sont des types **internes** (réconciliation, hooks) — jamais produits par ce catalogue.

## 3. Champs normalisés (`NormalizedEvent`)

| Champ | Règle |
|---|---|
| `rawType` | type brut trimé, tronqué à `60` (`inbox_event.event_type`) |
| `type` | `SessionEventType` via la table §2 |
| `externalEventId` | `id` Keycloak si présent (tronqué `200`) ; sinon `hash:` + SHA-256 du tuple canonique `type\|userId\|sessionId\|time\|clientId\|ipAddress` — **clé de déduplication** (`session_event.external_event_id`, `inbox_event.dedup_key`) |
| `userId` | sujet Keycloak (`sub`) — requis, trimé |
| `sessionId` | `sessionId` Keycloak trimé ou `null` |
| `clientId` | `clientId` Keycloak trimé ou `null` ; recopié dans `metadata.clientId` et `user_session.client_id` (tronqué `150`) |
| `occurredAt` | `time` epoch-ms → `Instant` ; **fallback horloge système** si absent |
| `ipAddress` | IP brute (parsing `InetAddress` côté provider) |
| `userAgent` | `details.user_agent` trimé, tronqué `500`, `null` si absent |
| `result` | `SUCCESS` si `error` absent/vide, `FAILURE` sinon |

## 4. Garanties

- **Normalisation avant persistance** : aucun champ brut Keycloak n'atteint `session_event`
  sans passage par `KeycloakEventNormalizer`.
- **Déduplication inchangée** : la règle `externalEventId` (id prioritaire, sinon `hash:`
  SHA-256) est identique à `WP-ID-024` — aucune régression de dédup.
- **Fail closed** : événement non mappable ⇒ `null` ⇒ ignoré ; aucune écriture partielle.
- **Versioning** : tout ajout/retrait de type ou changement de mapping ⇒ nouvelle version de
  ce document (`evenements-keycloak-vX.Y`) + mise à jour de `KeycloakEventCatalogue` +
  tests `KeycloakEventNormalizerTest`.

## 5. Hors périmètre (reports)

| Sujet | WP |
|---|---|
| Event Listener SPI Keycloak (push) | `WP-ID-026` (`10-003`) |
| Checkpoints/pagination du polling | `WP-ID-027` (`10-012/013`) |
| Réconciliation des flux | `WP-ID-030` (`10-014`) |
| Administration des échecs | `WP-ID-031`/backlog (`10-016`) |

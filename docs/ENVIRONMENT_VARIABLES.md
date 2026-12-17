# Variables d'environnement — ASPEN Identity Service (`WP-ID-073`, `INC-20-003/006`)

> Catalogue généré depuis les placeholders `${VAR:default}` de `src/main/resources/application*.yaml`.
> **Requis au démarrage** : variables sans défaut ou validées par `StartupConfigurationValidator`.
> **Requis en `prod`/`staging`** (colonne Contrainte) : HTTPS obligatoire, secrets non-placeholder,
> `swagger-public=false`, CORS non vide, credentials datasource + admin Keycloak (`validateStrictEnvironment`).

## Base de données

| Variable | Défaut | Contrainte |
|---|---|---|
| `DB_PASSWORD` | ∅ | **requis prod/staging**; secret — jamais commité |
| `DB_URL` | `jdbc:postgresql://localhost:5432/identity_db` | **requis prod/staging** |
| `DB_USERNAME` | ∅ | **requis prod/staging** |
| `HIKARI_MAX_POOL_SIZE` | `10` | ≥ workers simultanés + marge ; dimensionner vs `max_connections` PG |
| `HIKARI_MIN_IDLE` | `2` | ≤ `HIKARI_MAX_POOL_SIZE` |

## Keycloak / OIDC JWT

| Variable | Défaut | Contrainte |
|---|---|---|
| `IDENTITY_INTERNAL_ALLOWED_CLIENT_IDS` | `aspen-security-service` | — |
| `IDENTITY_INTERNAL_REQUIRED_SCOPES` | ∅ | — |
| `KEYCLOAK_ADMIN_CLIENT_ID` | ∅ | **requis prod/staging** |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | ∅ | **requis prod/staging**; secret — jamais commité |
| `KEYCLOAK_AUDIENCE` | `aspen-identity-api` | **requis prod/staging** |
| `KEYCLOAK_BASE_URL` | `http://localhost:8081` | **requis prod/staging**; HTTPS en prod/staging |
| `KEYCLOAK_BLOCKED_KEY_IDS` | ∅ | — |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8081/realms/aspen` | **requis prod/staging**; HTTPS en prod/staging |
| `KEYCLOAK_JWKS_CONNECT_TIMEOUT` | `PT2S` | ISO-8601 |
| `KEYCLOAK_JWKS_READ_TIMEOUT` | `PT5S` | ISO-8601 |
| `KEYCLOAK_JWK_SET_URI` | `http://localhost:8081/realms/aspen/protocol/openid-connect/certs` | **requis prod/staging**; HTTPS en prod/staging |
| `KEYCLOAK_REALM` | `aspen` | **requis prod/staging** |

## Interservices

| Variable | Défaut | Contrainte |
|---|---|---|
| `NOTIFICATION_SERVICE_URL` | `http://localhost:8084` | **requis prod/staging**; HTTPS en prod/staging |
| `NOTIFICATION_SYNC_ENABLED` | `false` | — |
| `OBJECT_STORAGE_URL` | `http://localhost:8085` | **requis prod/staging**; HTTPS en prod/staging |
| `PROJECT_SERVICE_URL` | `http://localhost:8083` | **requis prod/staging**; HTTPS en prod/staging |
| `SECURITY_SERVICE_URL` | `http://localhost:8082` | **requis prod/staging**; HTTPS en prod/staging |
| `SERVICE_AUTH_AUDIENCE` | ∅ | — |
| `SERVICE_AUTH_CLIENT_ID` | ∅ | — |
| `SERVICE_AUTH_CLIENT_SECRET` | ∅ | secret — jamais commité |
| `SERVICE_AUTH_MODE` | `USER_BEARER` | — |
| `SERVICE_AUTH_SCOPES` | ∅ | — |

## Résilience outbound

| Variable | Défaut | Contrainte |
|---|---|---|
| `OUTBOUND_CIRCUIT_OPEN_DURATION` | `PT30S` | ISO-8601 |
| `OUTBOUND_FAILURE_THRESHOLD` | `3` | — |
| `OUTBOUND_MAX_CONCURRENT_CALLS` | `16` | — |
| `OUTBOUND_RESILIENCE_ENABLED` | `true` | — |

## Compte, activation & username

| Variable | Défaut | Contrainte |
|---|---|---|
| `ACCOUNT_ACTIVATION_LINK_VALIDITY` | `PT12H` | ISO-8601 |
| `ACCOUNT_ACTIVATION_RESEND_COOLDOWN` | `PT5M` | ISO-8601 |
| `ACCOUNT_DELETION_GRACE_PERIOD` | `P30D` | ISO-8601 |
| `USERNAME_MAX_COLLISION_ATTEMPTS` | `5` | — |
| `USERNAME_MAX_LENGTH` | `64` | — |
| `USERNAME_MIN_LENGTH` | `3` | — |
| `USERNAME_PATTERN` | `^[a-z0-9][a-z0-9._-]{2,63` | — |
| `USERNAME_RESERVED` | `admin,administrator,root,system,systeme,support,aspen,keycloak,security,api,identity,service,help,helpdesk,moderator,owner,guest,postmaster,webmaster,noreply,no-reply,anonymous,www` | — |

## Audit

| Variable | Défaut | Contrainte |
|---|---|---|
| `AUDIT_PURGE_CRON` | `"0 45 3 * * *"` | — |
| `AUDIT_RETENTION` | `P1095D` | ISO-8601 |

## Opérations Outbox

| Variable | Défaut | Contrainte |
|---|---|---|
| `OPERATIONS_COMPLETED_RETENTION` | `P180D` | ISO-8601 |
| `OPERATIONS_PURGE_BATCH_SIZE` | `500` | — |
| `OPERATIONS_PURGE_CRON` | `"0 30 3 * * *"` | — |
| `OPERATIONS_STALE_PROCESSING_TIMEOUT` | `PT5M` | ISO-8601 |
| `OPERATIONS_WORKER_BATCH_SIZE` | `20` | — |
| `OPERATIONS_WORKER_ENABLED` | `true` | — |
| `OPERATIONS_WORKER_FIXED_DELAY` | `PT15S` | ISO-8601 |

## Sessions, Inbox & polling

| Variable | Défaut | Contrainte |
|---|---|---|
| `SESSION_EVENT_POLLING_INTERVAL` | `PT1M` | ISO-8601 |
| `SESSION_EXPOSE_IP_TO_OWNER` | `true` | — |
| `SESSION_HISTORY_RETENTION` | `P90D` | ISO-8601 |
| `SESSION_INBOX_BACKOFF_BASE` | `PT1M` | ISO-8601 |
| `SESSION_INBOX_BACKOFF_MAX` | `PT1H` | ISO-8601 |
| `SESSION_INBOX_MAX_ATTEMPTS` | `20` | — |
| `SESSION_INBOX_WORKER_BATCH` | `100` | — |
| `SESSION_INBOX_WORKER_INTERVAL` | `PT30S` | ISO-8601 |
| `SESSION_POLLING_LOOKBACK_DAYS` | `1` | — |
| `SESSION_POLLING_MAX_PAGES` | `10` | — |
| `SESSION_RECONCILIATION_INTERVAL` | `PT60M` | ISO-8601 |
| `SESSION_SCHEDULING_ENABLED` | `true` | — |

## Réconciliation

| Variable | Défaut | Contrainte |
|---|---|---|
| `RECONCILIATION_BATCH_SIZE` | `200` | — |
| `RECONCILIATION_FULL_INTERVAL` | `P1D` | ISO-8601 |
| `RECONCILIATION_INCREMENTAL_INTERVAL` | `PT15M` | ISO-8601 |
| `RECONCILIATION_RETENTION` | `P90D` | ISO-8601 |
| `RECONCILIATION_SCHEDULING_ENABLED` | `true` | — |

## Préférences

| Variable | Défaut | Contrainte |
|---|---|---|
| `PREFERENCES_DEFAULT_LOCALE` | `fr` | — |
| `PREFERENCES_MANDATORY_SECURITY_CATEGORIES` | `SECURITY_ALERTS` | HTTPS en prod/staging |
| `PREFERENCES_SUPPORTED_LOCALE_LIST` | `fr,en` | — |

## Stockage

| Variable | Défaut | Contrainte |
|---|---|---|
| `STORAGE_DEFAULT_MAX_SIZE_BYTES` | `10485760` | — |
| `STORAGE_DOWNLOAD_URL_TTL` | `PT5M` | HTTPS en prod/staging; ISO-8601 |
| `STORAGE_UPLOAD_URL_TTL` | `PT15M` | HTTPS en prod/staging; ISO-8601 |

## Serveur, logs & CORS

| Variable | Défaut | Contrainte |
|---|---|---|
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | **requis prod/staging** |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | `logstash` | — |
| `SERVER_PORT` | `8080` | — |

## Fichier local

Copier [`.env.example`](../../.env.example) vers `.env` (jamais commité — `DEV-AI-09`).
`.env.example` couvre les variables essentielles au développement local ; ce catalogue fait foi pour l'exhaustivité (72 variables).
# Registre consolidé des contrats d'API — ASPEN Identity Service

Référentiel : `ASP-ID-INC-18-002..012` (`WP-ID-058`). Source de vérité machine :
`EndpointSecurityCatalog` (90 routes classifiées, gardée par `EndpointClassificationGateTest`).
Spécification OpenAPI : `GET /api-docs` (springdoc, authentifiée JWT).

## 1. Inventaire & classification (`18-002/003/005`)

| Classe | Nb routes (ordre de grandeur) | Contrôle d'accès |
|---|---|---|
| `PUBLIC` | sondes santé, OpenAPI profil local | aucun / JWT non requis |
| `SELF_SERVICE_EXEMPTED` | `/me`, `/me/email`, contacts, sessions, préférences, profil pro, fichiers | JWT valide + `status=ACTIVE` + contrôles métier |
| `PROTECTED_PERMISSION` | `/admin/*`, créations identité, opérations | JWT + `SecurityDecisionService` (fail-closed 503) |
| `INTERNAL_SERVICE` | `/api/v1/internal/permissions`, `/internal/session-events` | jeton technique + allowlist `client_id`/`azp` |
| `INFRASTRUCTURE_AUTHENTICATED` | actuator | JWT |

**Interfaces redondantes/incompatibles** : aucune identifiée à ce jour — le catalogue est
l'unique référentiel ; `EndpointClassificationGateTest` refuse tout endpoint non classé
(90 découverts = 90 catalogués). Modules sans doublon : un contrôleur par ressource.

## 2. Propriétaires & consommateurs (`18-006`)

| Module (`ownerModule`) | Consommateurs |
|---|---|
| `account` | Frontend (parcours onboarding/compte), admin Identity |
| `identity` | Frontend (profil, contacts), admin (réconciliation) |
| `session` | Frontend (sessions), services internes (événements Keycloak→Inbox) |
| `preferences` | Frontend (préférences, visibilité) |
| `professional` | Frontend (profil pro), PM Service (consultation), directory |
| `storage` | Frontend (upload/download fichiers) |
| `directory` | Frontend annuaire, PM Service |
| `internal/*` | Security Service (`/internal/permissions`), Event Listener SPI (`/internal/session-events`) |

## 3. Versionnement & compatibilité (`18-007/008/009/010`)

- **URI** : tout est sous `/api/v1` — vérifié par gate (aucune route hors `/api/v1`).
- **Nomenclature** : ressource canonique `identities`. Exception acceptée et figée :
  sous-chemins `users/{userId}` dans les modules scopés (`/directory/users`,
  `/preferences/users`, `/sessions/users`, `/profile-files/users`,
  `/professional/users`) — renommage = rupture incompatible avec les consommateurs
  existants (`18-009`) ; les nouvelles routes utilisent `identities`.
- **Compat ascendante** : seuls les ajouts sont autorisés sans dépréciation — nouveau
  champ optionnel, nouvelle route, nouvelle valeur d'enum **additive**. Interdits :
  suppression/renommage de champ ou route, changement de type/sémantique, nouveau
  champ requis en entrée.
- **Adaptateurs** : aucun requis à ce jour (pas de rupture constatée).

## 4. Dépréciation & retrait (`18-011`)

Politique : une route/ champ déprécié est marqué `@Deprecated` + en-têtes
`Deprecation`/`Sunset` (RFC 8594/9745), annoncé ≥ 1 version mineure dans ce registre,
puis retiré uniquement après confirmation consommateurs (Frontend + services
internes). **Aucun endpoint déprécié à ce jour.**

## 5. Détection des ruptures (`18-012`)

Trois barrières :

1. `EndpointClassificationGateTest` — refuse tout endpoint non catalogué (ajout non
   déclaré) et vérifie `@PreAuthorize`/classification.
2. `ObservabilityAndOpenApiIntegrationTest.shouldExposeEveryCataloguedRouteInOpenApi`
   — **chaque route du catalogue doit figurer dans `/api-docs`** : un endpoint retiré
   ou masqué fait échouer la suite (rupture route-level).
3. Revue de diff OpenAPI : l'artefact `/api-docs` est produit à chaque build ;
   comparer les schémas avant release (procédure `docs/CI_CD.md`). Les évolutions de
   schéma (type/obligatoire d'un champ) restent validées par les IT existantes —
   un diff structurel complet est une amélioration planifiée (`WP-ID-064`).

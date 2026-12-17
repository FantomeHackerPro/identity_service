# Référentiel OpenAPI versionné — `openapi-v1.0`

> **Version** : `openapi-v1.0` (`WP-ID-063`, `ASP-ID-INC-18-055`, `CA-ID-INC-18-051/052`)
> **Objet** : comment le contrat OpenAPI d'Identity Service est versionné et
> comment les consommateurs (Frontend, services ASPEN) s'y conforment.

## 1. Exposition

- Spécification machine : `GET /api-docs` (springdoc, authentifiée JWT hors
  profils locaux) ; UI : `/swagger-ui.html`.
- `info.title` = `ASPEN Identity Service API` ; `info.version` = valeur de
  `aspen.service.version` (défaut `1.0.0`, `application.yaml`).
- Schémas de sécurité : `bearerAuth` (HTTP Bearer JWT Keycloak).

## 2. Double versionnement

| Niveau | Mécanisme | Règle |
|---|---|---|
| **Majeure** | Préfixe URI `/api/v1` | Rupture incompatible ⇒ nouveau préfixe (`/api/v2`) ; l'ancien est déprécié puis retiré après fenêtre annoncée |
| **Mineure/patch** | `info.version` sémantique + compat ascendante | Ajouts seuls autorisés sans dépréciation (champ optionnel en réponse, nouvelle route, valeur d'enum additive) |

## 3. Compatibilité ascendante (rappel `API_CONTRACTS.md` §3)

Autorisés sans préavis : ajout de route, ajout de champ **optionnel** en
réponse, ajout de valeur d'enum, assouplissement de validation.

Interdits sans nouvelle version majeure : suppression/renommage de champ ou de
route, changement de type ou de sémantique, nouveau champ **requis** en entrée,
changement de code d'erreur existant.

## 4. Dépréciation et retrait

- Route/champ déprécié : annotation `@Deprecated` + en-têtes `Deprecation`
  (RFC 8594) / `Sunset` (RFC 9745), annonce ≥ 1 version mineure dans
  `API_CONTRACTS.md` §4.
- Retrait uniquement après confirmation des consommateurs (Frontend,
  services internes) — jamais unilatéral.

## 5. Détection des ruptures (barrières automatisées)

1. `EndpointClassificationGateTest` — 91 routes découvertes = 91 cataloguées.
2. `ObservabilityAndOpenApiIntegrationTest.shouldExposeEveryCataloguedRouteInOpenApi`
   — chaque route du catalogue figure dans `/api-docs`.
3. `FrontendCompatibilityGateTest` — chaque route consommée par le Frontend
   (`frontend-compatibilite.md` §1) existe dans le catalogue.
4. Revue de diff de l'artefact `/api-docs` avant release (`docs/CI_CD.md`).

## 6. Version des contrats annexes

Les documents de `docs/contrats/` portent chacun une version propre
(`*-vX.Y`) citée dans `TESTS_CONTRACTUELS.md` ; une évolution incompatible
d'un contrat annexe suit la même règle de dépréciation que l'API.

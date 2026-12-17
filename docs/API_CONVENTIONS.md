# Conventions API — DTO, validation, pagination, sémantiques de modification

Registre des conventions contraignantes pour tous les contrats REST `/api/v1`
de l'Identity Service (`INC-18-014..018`). Toute exception doit être listée dans
`ContractConsolidationGateTest`/`ApiConventionsGateTest` avec sa justification.

## 1. DTO et validation (`18-014`, `18-016`)

- Trois couches strictement séparées : `dtos/request` (entrée), `dtos/response`
  (sortie), `entities` (persistance — jamais exposées, jamais liées à un contrat).
- **Tout paramètre `@RequestBody` est précédé de `@Valid`** — vérifié
  mécaniquement par `ApiConventionsGateTest`.
- Les DTO REST portent des annotations Bean Validation (`jakarta.validation`)
  sur chaque champ contraint : `@NotNull`/`@NotBlank`/`@NotEmpty` pour les
  obligatoires, `@Size`/`@Pattern`/`@Email` pour les formats.
- **Exception documentée** : `UserLanguageUpdateRequest` (PATCH tout-optionnel
  — champs `proficiency`/`visibility`/`archived` enums ou `Boolean`, l'absence
  vaut « inchangé » ; les enums sont auto-validés à la désérialisation).
- Les DTO de **commandes internes** (`keycloak/`, `integration/*`,
  `audit/AuditRecordCommand`) ne sont pas des entrées REST : ils sont validés
  au niveau service, pas par Bean Validation.
- **Anti mass-assignment** : aucun DTO `request` ne déclare `keycloakUserId`,
  `password`, `secret`, `token`, `roles`, `authorities`, `createdAt`,
  `updatedAt` ni `accountStatus`. Les champs `status` métier
  (`AvailabilityStatus`, `EducationStatus`…) restent autorisés — ils ne sont
  pas le cycle de vie du compte.

## 2. Types et formats JSON (`18-015`)

- Dates/heures : ISO-8601 UTC (`Instant` → `2026-12-16T14:30:00Z`).
- Identifiants : `UUID` sérialisés en chaîne.
- Noms de champs JSON : `camelCase` (stratégie Jackson par défaut, pas de
  `PropertyNamingStrategies`).
- Enums : nom exact de la constante (`ACTIVE`, `LanguageProficiency.B2`…).
- Pas de `null` explicite vs absent : les DTO PATCH traitent l'absence comme
  « inchangé » ; les DTO PUT exigent la représentation complète.

## 3. Pagination, tri, filtres (`18-017`)

- Paramètres uniformes : `page` (base 0, défaut `0`), `size` (défaut `20`),
  `sort` (`champ,direction`, ex. `createdAt,desc`).
- **Bornage serveur obligatoire** : `size` plafonnée à `MAX_PAGE_SIZE = 100`
  dans chaque provider paginé (`UserIdentityServiceProvider`,
  `AccountOperationServiceProvider`, `ReconciliationServiceProvider`,
  `SessionServiceProvider`, `ProfileFileServiceProvider`). `page < 0` → 0 ;
  `size <= 0` → défaut.
- **Tri sur liste blanche** : les champs de tri sont validés contre
  `ALLOWED_SORT_FIELDS` par provider ; un champ inconnu retombe sur le tri par
  défaut — jamais de tri injectable.
- Enveloppe de réponse unique : `PageResponse<T>{content,page,size,
  totalElements,totalPages}` (`configs/web/PageResponse`).

## 4. Sémantiques de modification (`18-018`)

- **`PATCH` = fusion partielle** : seul un champ présent (non `null`) dans le
  corps est modifié ; `null`/absent = inchangé. Utilisé pour les profils
  (`/me`, `/me/skills/{id}`, `/me/visibility/{fieldKey}`, langues,
  expériences, certifications, liens, disponibilités).
- **`PUT` = remplacement complet** de la sous-ressource : le corps doit
  représenter l'état cible intégral (ex. `/me/visibility`, profil
  professionnel `/me`).
- Les DTO `*PatchRequest`/`*UpdateRequest` n'exposent que les champs métier
  modifiables ; les DTO `*PutRequest` exigent les champs obligatoires du
  remplacement.
- `POST` = création ; `DELETE` = archivage/suppression logique quand le
  domaine l'exige (soft-delete), jamais de suppression physique exposée.

## 5. Erreurs (`18-019..024`, voir aussi `API_CONTRACTS.md` §4)

Deux formats négociés par `Accept` (`docs/contrats/errors/catalogue-codes-erreur.md`) :

- **Historique (défaut)** : `{timestamp,status,code,message,path,traceId}` en
  `application/json` via `@RestControllerAdvice`.
- **RFC 9457** : `Accept: application/problem+json` → `ProblemDetail`
  (`type` URN `urn:aspen:identity:error:<CODE>`, `title`, `status`, `detail`,
  `instance`, extensions `code`/`traceId`). Le 401 porte toujours
  `WWW-Authenticate: Bearer`. Codes PRD §28 ; aucun détail interne ni message
  de dépendance externe.

# Présentation du contrat — Project Management Service

> **Objet** : présenter au Project Management Service (PM) la **référence stable**
> d'identité qu'Identity Service expose, le **contrat réel** d'appel sortant
> (`integration/project/`) et l'**état des comptes fictifs** de recette — **sans
> PII réelle ni secret**.
> **Statut** : contrat **documenté** (Identity Service est le seul service présent
> dans ce dépôt ; l'implémentation de PM relève de son propre dépôt).
> **Décisions liées** : `DEC-OPEN-04` (association organisationnelle gérée par PM),
> `DEC-KCB-02` (mapping des claims), `outbound-resilience-v1.0`.

---

## 1. Frontière des responsabilités (`DEC-OPEN-04`)

| Domaine | Propriétaire | Identity Service |
|---|---|---|
| Identifiant ASPEN (`user_identity.id`), profil, coordonnées, état applicatif | **Identity Service** | Émet et détient |
| Organisations, invitations, **appartenances (memberships)**, projets | **Project Management Service** | Consommateur — **aucune** écriture ni copie faisant autorité dans `identity_db` |
| Authentification, mots de passe, sessions, tokens | **Keycloak** | Vérifie uniquement (`iss`/`aud`/`exp`/signature) |

- **Aucune FK ni jointure SQL inter-services** : l'échange est **REST/JSON versionné**
  sous `/api/v1`.
- Le MVP **n'appelle pas PM à la création d'identité** : `ensureOrganizationMembership`
  est **intentionnellement inactif** (voir §3.4).

## 2. Référence stable d'identité échangée avec PM

La référence stable partagée avec PM est **`user_identity.id`** (`UUID`, PK ASPEN),
**jamais** le `sub` Keycloak.

| Concept | Valeur | Résolution |
|---|---|---|
| Claim sujet du JWT | `sub` | Keycloak — **jamais** utilisée comme référence persistée |
| Identifiant Keycloak côté identity | `user_identity.keycloak_user_id` | = `sub` du JWT (`UserIdentityRepository.findByKeycloakUserId`) |
| **Identifiant ASPEN (référence stable)** | **`user_identity.id`** (`UUID`) | Résolu via `keycloak_user_id` ; immuable (`IDM-FR-001`) |

- `ASP-ID-INC-16-007`, `RG-ID-INC-16-005`, `RG-ID-INC-16-004` : l'UUID ASPEN est la
  clé d'échange inter-services ; il survit aux changements d'email et aux
  resynchronisations Keycloak.
- Mapping commun des claims : voir `docs/contrats/jwt-validation-contract.md` §4
  (`DEC-KCB-02`).

## 3. Contrat réel d'appel sortant — `POST /api/v1/memberships/verify`

**Interface** : `fr.ece.identity_service.integration.project.services.ProjectMembershipService`
**Client REST** : `ProjectMembershipServiceProvider`
(`integration/project/services/providers/`)

### 3.1 Endpoint

```
POST {PROJECT_SERVICE_URL}/api/v1/memberships/verify
Content-Type: application/json
```

`VERIFY_PATH = "/api/v1/memberships/verify"` (constante du provider).

### 3.2 Requête (`ContextMembershipVerifyRequest`)

```json
{
  "subject": "<sub JWT du demandeur>",
  "organizationId": "00000000-0000-0000-0000-000000000000",
  "projectId": "00000000-0000-0000-0000-000000000000",
  "targetIdentityId": "00000000-0000-0000-0000-000000000000"
}
```

| Champ | Type | Rôle |
|---|---|---|
| `subject` | `String` | Claim `sub` du demandeur (jamais une valeur frontend) |
| `organizationId` | `UUID` | Contexte organisation (optionnel selon l'appel) |
| `projectId` | `UUID` | Contexte projet (optionnel selon l'appel) |
| `targetIdentityId` | `UUID` | **Référence stable ASPEN** de l'identité cible (§2) |

> Si `subject` est absent/vide ⇒ **`403 PERMISSION_DENIED`** levé côté Identity
> **avant** tout appel réseau (`ProjectMembershipServiceProvider`).

### 3.3 Réponse (`ContextMembershipVerifyResponse`)

```json
{
  "member": true,
  "memberIdentityIds": ["00000000-0000-0000-0000-000000000000"],
  "sharedOrganization": true,
  "sharedProject": false
}
```

| Champ | Type | Rôle |
|---|---|---|
| `member` | `Boolean` | **Obligatoire** — résultat d'appartenance |
| `memberIdentityIds` | `Set<UUID>` | Identités ASPEN membres du contexte |
| `sharedOrganization` | `Boolean` | Périmètre organisation partagé |
| `sharedProject` | `Boolean` | Périmètre projet partagé |

- `isMember()` = `Boolean.TRUE.equals(member)` (vrai uniquement sur `true` littéral).
- **Réponse vide ou `member` absent ⇒ `503 DEPENDENCY_UNAVAILABLE`** (fail closed).

### 3.4 Sémantique `ensureOrganizationMembership`

```java
void ensureOrganizationMembership(UUID identityId, UUID organizationId);
```

**Intentionnellement inactif** (`DEC-OPEN-04`) : l'association organisationnelle est
**gérée séparément par PM Service** ; Identity ne déclenche ni n'écrit d'appartenance
au MVP. Activation ultérieure conditionnée à un besoin validé (ajout d'un
`organizationId` optionnel dans `UserIdentityCreateRequest`).

## 4. Client, résilience & observabilité

- **Config** (`application.yaml` → `aspen.integrations.project-management-service`) :

  | Propriété | Défaut | Variable |
  |---|---|---|
  | `base-url` | `http://localhost:8083` | `PROJECT_SERVICE_URL` |
  | `connection-timeout` | `3000` ms | — |
  | `read-timeout` | `5000` ms | — |

  (Type : `AspenIntegrationsProperties.ServiceEndpointProperties`.)

- **Exécuteur mutualisé** : appel via
  `OutboundCallExecutor.execute("project-management", "verify_context_membership", …)`
  avec `OutboundFailurePolicies.standard("Project management service unavailable")` —
  politique `outbound-resilience-v1.0` (`docs/contrats/appels-sortants.md`) :
  - retries bornés sur erreurs **transitoires** uniquement (`429`, `5xx`, réseau/timeout) ;
  - bulkhead par dépendance ; circuit breaker fail-closed
    (saturation/circuit ouvert ⇒ **`503 DEPENDENCY_UNAVAILABLE`** immédiat) ;
  - métriques `aspen.project.calls{outcome}` (`allowed` / `denied` / `error`).
- **Chaîne d'intercepteurs** : `OutboundAuthInterceptor` (Bearer service/utilisateur)
  + `CorrelationIdPropagationInterceptor` (`X-Correlation-Id` du MDC).
- **Traçabilité** : aucun jeton/secret journalisé ; `X-Correlation-Id` propagé de bout en bout.

## 5. Points ouverts / limites

| # | Point | Statut |
|---|---|---|
| A | **PM Service hors dépôt** : contrat présenté sur la base du client Identity ; toute évolution du contrat réel PM (schéma, chemins, enums) doit être confirmée côté PM avant recette cross-service. | À confirmer par PM |
| B | **Association organisationnelle inactive** : `ensureOrganizationMembership` no-op ; à activer uniquement si le besoin admin d'assigner une organisation dès la création est validé (`DEC-OPEN-04`). | Acté (MVP) |
| C | **Recette cross-service réelle** : dépend de l'énumération des `reasonCode`/permissions côté Security (`DEC-INT-SEC-02`/`OPEN-05`) ; cf. `docs/implementation/VALIDATION_REPORT.md` §60. | Point ouvert |

## 6. État des comptes fictifs (recette — sans PII réelle ni secrets)

Comptes de démonstration du realm `aspen` (emails **`*.local`**, identités de
recette, **aucune donnée personnelle réelle, aucun mot de passe ni secret**).
Source des identifiants : réponse `GET /api/v1/identities/me` (`UserIdentityResponse`).

| Rôle de recette | `username` | Email (fictif) | **Référence stable** `user_identity.id` | `status` | `accountType` | `keycloakSyncStatus` |
|---|---|---|---|---|---|---|
| Propriétaire / admin | `owner` | `owner@aspen.local` | `20137488-764b-4532-be5c-ef7e10f4427d` | `ACTIVE` | `STANDARD` | `SYNCED` |
| Membre | `member` | `member@aspen.local` | `d1617162-a07e-4667-99d4-a39e173e9ba0` | `ACTIVE` | `STANDARD` | `SYNCED` |
| Externe (hors organisation) | `external` | `external@aspen.local` | `6977256b-bd5b-4b64-b509-fc1b3cc4d32d` | `ACTIVE` | `STANDARD` | `SYNCED` |

- Ces UUID sont les **références stables** à utiliser dans
  `targetIdentityId`/`memberIdentityIds` lors de la vérification d'appartenance (§3).
- Les **mots de passe** de ces comptes sont détenus par **Keycloak** et ne figurent
  **jamais** dans `identity_db`, dans les documents ni dans les logs
  (`DEC-AI-12`, `KCB-013`).
- Recette d'acceptation runtime associée :
  `docs/implementation/VALIDATION_REPORT.md` §60 (`ID-T03` : trois références
  distinctes confirmées ; `ID-T05` : refus d'accès cross-compte `403`).

## 7. Références

- `docs/contrats/appels-sortants.md` — politique `outbound-resilience-v1.0`.
- `docs/contrats/interfaces-internes.md` — registre `/api/v1/internal/**`.
- `docs/contrats/jwt-validation-contract.md` §4 — mapping claims → identité ASPEN.
- `docs/DECISIONS.md` — `DEC-OPEN-04` (association organisationnelle).
- `docs/implementation/VALIDATION_REPORT.md` §60 — acceptation runtime `ID-T01..ID-T07`.
- Code : `integration/project/services/ProjectMembershipService.java`,
  `integration/project/services/providers/ProjectMembershipServiceProvider.java`,
  `integration/project/dtos/{request,response}/`.

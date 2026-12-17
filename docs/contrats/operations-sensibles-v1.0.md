# Opérations sensibles — catalogue versionné — `operations-sensibles-v1.0`

> **Version** : `operations-sensibles-v1.0` (`WP-ID-034`, `ASP-ID-INC-13-001/002`,
> `RG-ID-INC-13-001/002/006/008/009/010`, `CA-ID-INC-13-001/002/003`)
> **Source de vérité code** : `SensitiveOperationsCatalog`
> (`configs/security/SensitiveOperationsCatalog.java`) — gardée par
> `SensitiveOperationsGateTest`.
> **Statut challenges** : la classification est **déclarative**. L'émission et la
> consommation des challenges de réauthentification / Step-Up relèvent de
> `WP-ID-035..037` et dépendent de la validation `POC-AD-ADV-01..12` sur Keycloak
> réel (`auth_time`, `acr`, `amr`). Tant que ces WP ne sont pas livrés, aucune
> opération n'est *effectivement* soumise à un challenge — le catalogue fige le
> contrat et la criticité que le futur mécanisme devra appliquer.

## 1. Principe

Toute opération dont l'exécution engage la sécurité du compte (cycle de vie
administratif, changement d'email, gestion des sessions, rejeu d'opérations ou
de réconciliation) **doit être classifiée** (`RG-ID-INC-13-001`). Une opération
non classifiée ne bénéficie d'aucune politique permissive implicite
(`RG-ID-INC-13-002`) : par défaut elle reste soumise à sa permission Security
standard, sans exigence de fraîcheur renforcée.

Un jeton JWT valide ne constitue **jamais** une preuve suffisante pour une
opération sensible (`RG-ID-INC-13-006`) : le niveau de criticité détermine la
fraîcheur maximale de `auth_time` exigée.

## 2. Niveaux de criticité et fraîcheur

| Criticité | Fraîcheur max `auth_time` | Règle | Sémantique |
|---|---|---|---|
| `MEDIUM` | **30 min** (`PT30M`) | `RG-ID-INC-13-008` | Opérations administratives courantes à impact modéré |
| `HIGH` | **5 min** (`PT5M`) | `RG-ID-INC-13-009` | Impact significatif sur la sécurité du compte |
| `CRITICAL` | **2 min** (`PT2M`) + exigences renforcées | `RG-ID-INC-13-010` | Impact maximal ou irréversible (prise de contrôle, suppression) |

La fraîcheur est mesurée sur des informations fiables (`RG-ID-INC-13-007`) :
claim `auth_time` du JWT Keycloak, à consommer par `WP-ID-036/037` après
validation `POC-AD-ADV`.

## 3. Catalogue `operations-sensibles-v1.0`

| Clé | Méthode | Chemin | Criticité | Permission / portée | Module |
|---|---|---|---|---|---|
| `account.email.change` | PATCH | `/api/v1/identities/me/email` | CRITICAL | self-service | account |
| `account.email.change.confirm` | POST | `/api/v1/identities/me/email/confirmation` | CRITICAL | self-service | account |
| `account.identity.delete` | DELETE | `/api/v1/admin/identities/{id}` | CRITICAL | `identity.delete` | account |
| `account.identity.suspend` | POST | `/api/v1/admin/identities/{id}/suspension` | HIGH | `identity.suspend` | account |
| `account.identity.reactivate` | POST | `/api/v1/admin/identities/{id}/reactivation` | HIGH | `identity.enable` | account |
| `account.identity.disable` | POST | `/api/v1/admin/identities/{id}/disable` | HIGH | `identity.disable` | account |
| `account.sessions.revokeAllUser` | DELETE | `/api/v1/sessions/users/{userId}` | HIGH | `SESSION_REVOKE_ALL_USER` | session |
| `identity.reconciliation.resolve` | POST | `/api/v1/admin/reconciliation/divergences/{id}/resolve` | HIGH | `identity.reconciliation.resolve` | identity |
| `account.identity.create` | POST | `/api/v1/identities` | MEDIUM | `identity.create` | account |
| `account.identity.emailVerificationConfirm` | POST | `/api/v1/identities/{id}/email-verification/confirmation` | MEDIUM | `identity.enable` | account |
| `account.identity.activationResend` | POST | `/api/v1/identities/{id}/activation/resend` | MEDIUM | `identity.enable` | account |
| `account.operation.retry` | POST | `/api/v1/admin/account-operations/{id}/retry` | MEDIUM | `identity.operation.retry` | account |
| `session.inboxEvent.retry` | POST | `/api/v1/admin/inbox-events/{id}/retry` | MEDIUM | `INBOX_EVENT_RETRY` | session |
| `identity.reconciliation.run` | POST | `/api/v1/admin/reconciliation/runs` | MEDIUM | `identity.reconciliation.run` | identity |
| `account.sessions.revokeUserSession` | DELETE | `/api/v1/sessions/users/{userId}/{sessionId}` | MEDIUM | `SESSION_REVOKE_USER` | session |

## 4. Exclusions assumées

Ne sont **pas** classées sensibles (opérations ordinaires déjà couvertes par leur
permission standard, sans exigence de fraîcheur renforcée) : lectures, PATCH
profil self-service `/api/v1/identities/me`, contacts, préférences, parcours
professionnel, fichiers de profil, révocation de **ses propres** sessions
(`/api/v1/sessions/me*`), endpoints internes service-à-service et infrastructure.

## 5. Règles pour les consommateurs et implémentations futures

- **Admin vs cible** (`RG-ID-INC-13-017`) : l'acteur administratif est distingué
  de l'identité cible dans l'audit (`actorId` ≠ `targetId`) — voir
  `audit/catalogue-actions-audit.md`.
- **Preuves** (`RG-ID-INC-13-011/012`) : une preuve de challenge sera liée à
  l'`operationKey` du catalogue et à usage unique — format à figer par
  `WP-ID-035/038` après `POC-AD-ADV`.
- **Réévaluation** (`RG-ID-INC-13-013`) : un challenge réussi sera suivi d'une
  nouvelle décision Security transportant le contexte de preuve.
- **Audit** (`RG-ID-INC-13-020`) : challenges, décisions et résultats audités
  sans stockage de secrets ni de jetons.
- **Contournement** (`RG-ID-INC-13-018`) : les interfaces natives Keycloak ne
  doivent pas permettre de contourner ces politiques — à traiter en `WP-ID-047`.

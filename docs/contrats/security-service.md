# Contrat d'intégration — Security Service (`DEC-OPEN-03` & `DEC-CONF-09`)

> Statut : **ACTÉ** (contrat côté client Identity Service, découplé via `SecurityDecisionService` et vérifié par WireMock).

## Endpoint d'évaluation

`POST {SECURITY_SERVICE_URL}/api/v1/authorize`

### Requête (`AuthorizationDecisionRequest`)
```json
{
  "subject": "keycloak-sub-123",
  "permission": "USER_CREATE",
  "resourceId": "optional-target-id-or-null"
}
```

### Réponse (`AuthorizationDecisionResponse`)
```json
{
  "allowed": true,
  "reason": "Optional human-readable reason"
}
```

## Permissions utilisées par Identity Service
- `USER_CREATE` : création d'identité (`POST /api/v1/identities`)
- `USER_READ` : lecture d'identité tierce (`GET /api/v1/identities/{id}`)
- `USER_LIST` : liste/recherche admin (`GET /api/v1/admin/identities`)
- `USER_SUSPEND` : suspension (`POST /api/v1/admin/identities/{id}/suspension`)
- `USER_ENABLE` : réactivation / confirmation d'activation (`POST /api/v1/identities/{id}/email-verification/confirmation`, `POST /api/v1/admin/identities/{id}/reactivation`)
- `USER_DISABLE` : désactivation (`POST /api/v1/admin/identities/{id}/disable`)
- `USER_DELETE` : suppression logique (si activée en I4)
- `ACCOUNT_OPERATION_READ` : consultation opérations (`GET /api/v1/admin/account-operations`)
- `ACCOUNT_OPERATION_RETRY` : relance opération (`POST /api/v1/admin/account-operations/{id}/retry`)

## Permissions du module Session — I7 (`DEC-CROSS-01` — ACTÉ pour lot Session)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `SESSION_READ_OWN` : lister ses sessions actives et consulter sa session courante (`GET /api/v1/sessions/me`, `GET /api/v1/sessions/me/current`)
- `SESSION_HISTORY_READ_OWN` : consulter son historique (`GET /api/v1/sessions/me/history`)
- `SESSION_REVOKE_OWN` : révoquer une session propre ou les autres sessions (`DELETE /api/v1/sessions/me/{sessionId}`, `DELETE /api/v1/sessions/me/others`)
- `SESSION_READ_USER` : lister les sessions d'un tiers (`GET /api/v1/sessions/users/{userId}`)
- `SESSION_HISTORY_READ_USER` : consulter l'historique d'un tiers (`GET /api/v1/sessions/users/{userId}/history`)
- `SESSION_REVOKE_USER` : révocation administrative ciblée (`DELETE /api/v1/sessions/users/{userId}/{sessionId}`)
- `SESSION_REVOKE_ALL_USER` : révocation administrative globale (`DELETE /api/v1/sessions/users/{userId}`)

## Permissions du module Preferences — I8 (`DEC-CROSS-01` — ACTÉ pour lot Preferences)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `PREFERENCES_READ_OWN` : consulter ses préférences générales et règles de visibilité (`GET /api/v1/preferences/me`, `GET /api/v1/preferences/me/visibility`)
- `PREFERENCES_WRITE_OWN` : modifier ses préférences ou règles de visibilité (`PATCH /api/v1/preferences/me`, `PUT /api/v1/preferences/me/visibility`, `PATCH /api/v1/preferences/me/visibility/{fieldKey}`)
- `PREFERENCES_READ_USER` : consultation administrative des préférences et de la visibilité d'un tiers (`GET /api/v1/preferences/users/{userId}`)

## Permissions du module Professional — I9 (`DEC-CROSS-01` — ACTÉ pour lot Professional)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `PROFESSIONAL_READ_OWN` : consulter son profil professionnel, catalogues et historiques (`/api/v1/professional/me*`, `/api/v1/professional/catalog/*`)
- `PROFESSIONAL_WRITE_OWN` : créer, modifier, archiver ou supprimer logiquement ses éléments professionnels (`/api/v1/professional/me*`)
- `CERTIFICATION_VERIFY` : vérification administrative d'une certification utilisateur (`POST /api/v1/professional/users/{userId}/certifications/{certificationId}/verification`)

## Permissions du module Storage — I10 (`DEC-CROSS-01` — ACTÉ pour lot Storage)
> Contrôle `SecurityDecisionService` en stratégie fail-closed (`503`) y compris sur `*_OWN`.
- `STORAGE_READ_OWN` : lister ses fichiers, consulter ses métadonnées ou obtenir une URL pré-signée de téléchargement (`/api/v1/profile-files/me`, `/{fileId}`, `/{fileId}/download`)
- `STORAGE_WRITE_OWN` : initialiser un upload pré-signé, finaliser la vérification ou attacher un justificatif à une certification (`/api/v1/profile-files/uploads`, `/{fileId}/complete`, `/{fileId}/certifications/{certificationId}`)
- `STORAGE_DELETE_OWN` : supprimer un de ses fichiers (`/api/v1/profile-files/{fileId}`)
- `STORAGE_READ_USER` : consultation et téléchargement administratifs des fichiers d'un tiers (`/api/v1/profile-files/users/{userId}*`)
- `STORAGE_DELETE_USER` : suppression administrative d'un fichier d'un tiers (`DELETE /api/v1/profile-files/users/{userId}/{fileId}`)

## Permissions du module I11 (`DEC-CROSS-01` — ACTÉ)
- **Directory (I11)** : `DIRECTORY_SEARCH`, `DIRECTORY_READ`, `DIRECTORY_SEARCH_BY_EMAIL`, `DIRECTORY_ADMIN_SEARCH`

## Règles de résilience (fail closed)
- **Refus (`allowed: false`)** → `403 PERMISSION_DENIED`.
- **Timeout / erreur réseau / 5xx / 429 / réponse vide / erreur 4xx technique** → retries bornés sur erreurs transitoires puis **`503 DEPENDENCY_UNAVAILABLE`** (jamais d'autorisation par défaut).
- Aucun jeton `Authorization` ni secret n'est journalisé lors des appels.

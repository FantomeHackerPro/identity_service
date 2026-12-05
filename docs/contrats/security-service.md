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

## Règles de résilience (fail closed)
- **Refus (`allowed: false`)** → `403 PERMISSION_DENIED`.
- **Timeout / erreur réseau / 5xx / 429 / réponse vide / erreur 4xx technique** → retries bornés sur erreurs transitoires puis **`503 DEPENDENCY_UNAVAILABLE`** (jamais d'autorisation par défaut).
- Aucun jeton `Authorization` ni secret n'est journalisé lors des appels.

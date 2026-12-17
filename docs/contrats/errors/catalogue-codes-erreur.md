# Catalogue stable des codes d'erreur (`INC-18-021`)

Source de vérité : `configs/exception/ErrorCode.java`. Tout code listé ici est
stable — sa signification et son statut HTTP ne changent pas sans version de
contrat (`/api/v1`).

## Formats d'erreur

Deux représentations négociées par `Accept` (`INC-18-019/020`) :

- **Historique (défaut)** : `ApiErrorResponse` —
  `{timestamp, status, code, message, path, traceId}` en `application/json`.
- **RFC 9457** : `Accept: application/problem+json` → `ProblemDetail` —
  `{type: urn:aspen:identity:error:<CODE>, title, status, detail, instance,
  code, traceId}` en `application/problem+json`.

Les points d'entrée sécurité (401/403) appliquent la même négociation ; le 401
porte toujours le challenge `WWW-Authenticate: Bearer` (`INC-18-022`).

## Codes

| Code | HTTP | Usage |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Bean Validation, JSON malformé, paramètre/ type invalide |
| `AUTHENTICATION_REQUIRED` | 401 | JWT absent, invalide ou expiré (challenge `Bearer`) |
| `PERMISSION_DENIED` | 403 | Permission refusée, compte non `ACTIVE`, client service non autorisé |
| `IDENTITY_NOT_FOUND` | 404 | Identité introuvable |
| `RESOURCE_NOT_FOUND` | 404 | Route/ressource inexistante (`NoResourceFoundException`) |
| `EMAIL_ALREADY_EXISTS` | 409 | Unicité email violée |
| `USERNAME_ALREADY_EXISTS` | 409 | Unicité username violée |
| `USERNAME_RESERVED` | 400 | Username réservé par le système |
| `INVALID_STATE_TRANSITION` | 409 | Transition de cycle de vie interdite |
| `CONCURRENT_MODIFICATION` | 409 | `OptimisticLockingFailureException` (verrou optimiste) |
| `RATE_LIMIT_EXCEEDED` | 429 | Limitation de débit |
| `DEPENDENCY_UNAVAILABLE` | 503 | Keycloak / Security / PM / Object Storage indisponible ou timeout — **fail closed**, message normalisé sans détail distant (`INC-18-023`) |
| `INTERNAL_ERROR` | 500 | Erreur inattendue — message générique, détail uniquement dans les logs avec `traceId` (`INC-18-024`) |

## Règles

- `message`/`detail` : texte sûr destiné au client ; jamais de stack trace,
  requête SQL, en-tête, secret ou message brut de dépendance.
- `code` : identifiant stable machine, identique dans les deux formats.
- `traceId` : corrélation `X-Correlation-Id` pour jointure avec les logs.
- Erreurs des dépendances sortantes : toujours `DEPENDENCY_UNAVAILABLE` via
  `OutboundFailurePolicies` — le message distant n'est jamais propagé
  (`INC-18-023`).

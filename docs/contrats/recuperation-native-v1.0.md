# Récupération native de mot de passe — `recuperation-native-v1.0`

> Contrat versionné ASPEN (`LOT-ID-14`, `INC-14`, `WP-ID-040`). La récupération de mot de passe
> est **entièrement déléguée au flux natif Keycloak** : Identity n'expose aucun endpoint de
> mot de passe et ne manipule jamais de credential (`DEV-AI-12`, `RG-ID-INC-14-015`).

## 1. Périmètre

| Exigence | Traitement | Statut |
|---|---|---|
| `ASP-ID-INC-14-001` Privilégier la réinitialisation native Keycloak | Délégation native — aucun endpoint Identity | `IMPLEMENTED` (contrat) / validation live `POC-AD-ADV` |
| `ASP-ID-INC-14-002` Validité 15 min des liens | Comportement realm (`actionTokenGeneratedByUserLifespan`) — voir §3 | `EXTERNAL_DEPENDENCY` (realm = 300 s, plus strict) |
| `ASP-ID-INC-14-003` Anti-énumération | Comportement natif du flux `reset credentials` | `EXTERNAL_DEPENDENCY` (recette) |
| `ASP-ID-INC-14-004` Limitation des demandes abusives | `bruteForceProtected` + realm | `EXTERNAL_DEPENDENCY` (recette) |
| `ASP-ID-INC-14-005` MFA préservé | Flux natif : le credential TOTP/WebAuthn n'est pas touché par le reset password | `EXTERNAL_DEPENDENCY` (recette) |
| `ASP-ID-INC-14-006` Moyens alternatifs préenregistrés | Aucun moyen alternatif enrôlé à ce jour | `OPEN-DEC-11` |
| `ASP-ID-INC-14-016` Confiance des modifications d'identifiants à Keycloak | Délégation native — aucun endpoint Identity ne touche aux credentials | `IMPLEMENTED` (contrat) / validation live `POC-AD-ADV` |
| `ASP-ID-INC-14-017` Révocation des sessions post-récupération | Consommation `UPDATE_PASSWORD`/`UPDATE_CREDENTIAL` → `CREDENTIAL_UPDATED` → révocation de toutes les sessions `ACTIVE` (`evenements-keycloak-v1.2`, `DEC-IMPL-45`) | `IMPLEMENTED` |
| `ASP-ID-INC-14-019` Notification des opérations de récupération | Email du flux natif Keycloak (SMTP realm) — pas le contrat Notification Identity (`OPEN-DEC-10`) | `EXTERNAL_DEPENDENCY` |
| `ASP-ID-INC-14-020` Échecs partiels et reprises du processus | Flux natif Keycloak (lien à usage unique, expiration) + rejeu Inbox Identity sur événement | `EXTERNAL_DEPENDENCY` |

Hors périmètre de ce contrat : récupération **assistée** et **critique** (`INC-14-007..015`,
`018`, `021`, `022`) → `WP-ID-041`/`WP-ID-042`.

## 2. Flux nominal

1. L'utilisateur déclenche « mot de passe oublié » sur le **client public OIDC** (frontend) —
   jamais via Identity.
2. Keycloak exécute le flux `reset credentials` (`resetCredentialsFlow`) et envoie l'email
   d'action via son propre SMTP (`smtpServer` realm).
3. Le lien d'action est à usage unique, généré côté utilisateur
   (`actionTokenGeneratedByUserLifespan`).
4. Après définition du nouveau mot de passe, Keycloak émet `UPDATE_PASSWORD` (user event /
   admin event).
5. Identity consomme l'événement via le pipeline Inbox → `SessionEventType.CREDENTIAL_UPDATED`
   → **toutes** les sessions `ACTIVE` de l'utilisateur passent `REVOKED` (`ended_at =
   occurredAt`) — politique `DEC-IMPL-45` : rotation du secret ⇒ ré-authentification complète,
   y compris la session à l'origine du changement.
6. La session de reset elle-même n'est pas une session applicative ASPEN ; l'utilisateur se
   reconnecte avec ses nouveaux credentials.

## 3. Configuration realm de référence (`realm-referentiel.md` v1.1)

| Paramètre realm | Valeur constatée (`realm_full.json`) | Exigence couverte |
|---|---|---|
| `resetPasswordAllowed` | `true` | `INC-14-001` |
| `resetCredentialsFlow` | `reset credentials` | `INC-14-001` |
| `actionTokenGeneratedByUserLifespan` | `300` s (5 min) — **plus strict** que les 15 min exigées | `INC-14-002` (à confirmer en recette : divergence documentée, jamais assouplie sans décision) |
| `accessCodeLifespanUserAction` | `300` s | `INC-14-002` |
| `bruteForceProtected` / `failureFactor` | `true` / `5` | `INC-14-003/004` |
| `smtpServer` | configuré (Mailpit en dev ; relais à définir par env) | `INC-14-016/019` |
| `passwordPolicy` | `length(12)` + complexité + `passwordHistory(5)` | politique realm (hors ex. numérotées) |
| `otpPolicyType` | `totp` — credential MFA distinct du password | `INC-14-005` |
| `eventsEnabled` / `adminEventsEnabled` | `true` / `true` | `INC-14-017` (émission `UPDATE_PASSWORD`) |

## 4. Garanties côté Identity

- **Aucun endpoint recovery** : pas de route `/api/v1/**` dédiée au mot de passe ;
  `EndpointSecurityCatalog` n'en référence aucune (vérifié par `FrontendCompatibilityGateTest`).
- **Révocation effective** : `UPDATE_PASSWORD`/`UPDATE_CREDENTIAL` → `CREDENTIAL_UPDATED`
  (`evenements-keycloak-v1.2`) → `revokeAllActiveSessions` dans
  `SessionSyncServiceProvider` ; watermark `last_event_at` anti-`STALE_EVENT` ; déduplication
  `external_event_id` inchangée ; rejeu Inbox (`retryInboxEvent`) couvert par le snapshot
  `payload` (version majeure `v1` compatible).
- **Pas de secret manipulé** : Identity ne voit ni ne stocke le mot de passe ni le token
  d'action (`RG-ID-INC-14-015`).

## 5. Points ouverts

| Point | Référence | Traitement |
|---|---|---|
| Validation live du flux complet (email réel, expiration, anti-énumération, MFA) | `POC-AD-ADV-01..12` | Recette sur realm réel — comportement Keycloak natif, non testable par mocks |
| Notification métier Identity (hors email Keycloak) | `OPEN-DEC-10` | Inchangé — pas de contrat d'envoi Notification |
| Moyens alternatifs de récupération préenregistrés | `OPEN-DEC-11` | Aucun moyen enrôlé aujourd'hui ; à arbitrer avant `WP-ID-041` |
| Divergence `actionTokenGeneratedByUserLifespan` (300 s vs 15 min exigées) | §3 | Documentée ; valeur realm plus restrictive — validation métier en recette |

## 6. Traçabilité

- Code : `KeycloakEventCatalogue` (`evenements-keycloak-v1.2`), `KeycloakEventNormalizer`,
  `SessionSyncServiceProvider.revokeAllActiveSessions`, `SessionEventType.CREDENTIAL_UPDATED`.
- Tests : `KeycloakEventNormalizerTest.shouldMapCredentialEventsToCredentialUpdated`,
  `SessionSyncServiceProviderTest.shouldRevokeAllActiveSessionsOnCredentialUpdate`,
  `SessionSyncServiceProviderTest.shouldNotRevokeNewerSessionOnStaleCredentialUpdate`.
- Décision : `DEC-IMPL-45` (`docs/DECISIONS.md`).
- Registres : `REQUIREMENTS_REGISTER.json` (`ASP-ID-INC-14-*`), `ACCEPTANCE_CRITERIA_REGISTER.json`,
  `TRACEABILITY_MATRIX.csv`, `TEST_MATRIX.csv`.

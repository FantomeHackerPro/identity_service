# Catalogue des actions auditables — `audit_entry`

Référentiel : `ASP-ID-INC-19-032/034/036/037/041/042` (`WP-ID-068`).
Toute nouvelle action `AuditRecordCommand` **doit** être enregistrée ici (gate test
`AuditIntegrityGateTest` vérifie la présence du document et des invariants).

## 1. Actions enregistrées

| Action | targetType | Sensibilité | Données autorisées (extrait `afterData`/`beforeData`) |
|---|---|---|---|
| `IDENTITY_CREATE` | `USER_IDENTITY` | Élevée (cycle de vie) | `status`, `accountType`, `emailVerified` |
| `PROFILE_UPDATE` | `USER_IDENTITY` | Moyenne | champs profil whitelistés |
| `EMAIL_CHANGE_INITIATE` / `EMAIL_CHANGE_CONFIRM` | `USER_IDENTITY` | Élevée (identifiant) | `pendingEmail`, `emailVerified`, `operationType` |
| `EMAIL_VERIFICATION_CONFIRM` | `USER_IDENTITY` | Moyenne | `emailVerified`, `status` |
| `ACTIVATION_RESEND` | `USER_IDENTITY` | Moyenne | `status`, `attemptCount` |
| `OPERATION_RETRY` | `ACCOUNT_OPERATION` | Élevée (admin) | `operationType`, `targetStatus`, `errorCode` |
| `ADMIN_SESSION_REVOKE` / `ADMIN_SESSION_REVOKE_ALL` | `USER_SESSION`/`USER_IDENTITY` | Élevée (admin) | `sessionId`, `revokedCount`, `scope` |
| `ADMIN_SESSION_READ` / `ADMIN_SESSION_HISTORY_READ` / `ADMIN_SESSIONS` | `USER_IDENTITY`/`USER_SESSION` | Lecture admin | `resultCount`, `sessionId` |
| `SESSION_REVOKE_OWN` / `SESSION_REVOKE_OWN_OTHERS` | `USER_SESSION`/`USER_IDENTITY` | Self-service | `sessionId`, `scope` |
| `PREFERENCES_UPDATED` / `VISIBILITY_FIELD_UPDATED` / `VISIBILITY_RULES_REPLACED` | `USER_PREFERENCES`/`USER_FIELD_VISIBILITY` | Faible | `fieldKey`, `visibility`, `updatedFields` |
| `FILE_UPLOAD_INITIATED` / `FILE_UPLOAD_COMPLETED` | `PROFILE_FILE` | Moyenne | `fileId`, `fileCategory`, `contentType`, `sizeBytes`, `checksum` |
| `DIRECTORY_SEARCH_EXECUTED` / `DIRECTORY_PROFILE_VIEWED` | `DIRECTORY`/`USER_IDENTITY` | Lecture directory | `directoryScope`, `organizationId`, `projectId`, `resultCount`, `emailFilterUsed`, `includeInactive` |
| `INBOX_EVENT_RETRY` | `INBOX_EVENT` | Admin technique | `eventType`, `attemptCount`, `errorCode` |
| `RECONCILIATION_RUN` | `RECONCILIATION_RUN` | Système | `runType`, `identitiesScanned`, `remoteOnlyUsers` |
| `RECONCILIATION_DIVERGENCE_RESOLVE` | `RECONCILIATION_DIVERGENCE` | Admin | `resolution`, `attribute` |
| `AUDIT_RETENTION_PURGE` | `AUDIT_ENTRY` | Système (auto) | `deletedCount`, `cutoff` |

Actions variables non listées : `FILE_DELETE`, `RECONCILIATION_DIVERGENCE`, lectures admin
historiques — même règle : whitelist `AuditDataSanitizer.ALLOWED_FIELDS` uniquement.

## 2. Données autorisées par catégorie (`INC-19-037`)

`AuditDataSanitizer` applique une **liste blanche stricte** (`ALLOWED_FIELDS`, ~50 clés)
+ liste noire (`password`, `token`, `secret`, `authorization`, `credential`, `apikey`,
`api_key`, `refresh`, `cookie`, `private_key`, `passphrase`, `otp`) + masquage
`Bearer`/JWT dans les textes. **Jamais** de secret, token, mot de passe ou donnée
biométrique dans `before_data`/`after_data`/`reason` — même chiffré.

## 3. Intégrité append-only (`INC-19-033`)

- Entité : tous les champs `updatable = false`.
- **Base (V21)** : trigger `trg_audit_entry_append_only` — `UPDATE` toujours rejeté ;
  `DELETE` rejeté sauf GUC transactionnel `aspen.audit_purge = 'on'` posé uniquement par
  `AuditServiceProvider.purgeExpiredEntries`. Prouvé par
  `AuditServiceIntegrationTest.auditEntryShouldRejectUpdateAndUnflaggedDelete`.

## 4. Conservation & purge contrôlée (`INC-19-039/040/042`)

- Rétention `aspen.audit.retention` (défaut `P1095D` = 3 ans), purge cron `0 45 3 * * *`,
  verrou advisory `700_006`, lot borné 500.
- Chaque purge > 0 ligne écrit `AUDIT_RETENTION_PURGE` (auto-audit, `19-042`).
- Index `idx_audit_entry_created_at` (V20) pour la purge sans seq-scan.

## 5. Accès (`INC-19-041`)

`audit_entry` n'a **aucun endpoint REST** (module `audit` sans controller — vérifié par gate
test). Lecture réservée DBA/lecture-seule ; rétention et accès effectif relevant de
l'infrastructure (cf. `docs/BACKUP_RESTORE.md`, `docs/OPERATIONS.md`).

## 6. Corrélation (`INC-19-036`)

`correlation_id` (≤100) relie l'entrée aux opérations métier (`AccountOperation`,
`AccountLifecycleHistory`) ; les traces techniques sont dans les logs structurés
(`traceId` SLF4J/MDC) et `/actuator/prometheus`. La corrélation inter-services
Identity↔Security↔Keycloak est portée par les identifiants propagés
(`aspenIdentityId`, `keycloakUserId`, `sessionId`) — pas de trace distribuée
déployée (`INC-19-051/052`, `DEV-AI-07`).

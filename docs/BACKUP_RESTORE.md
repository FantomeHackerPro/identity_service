# Sauvegardes, PITR & Reprise — ASPEN Identity Service

Référentiel : `ASP-ID-INC-20-049..054` (`WP-ID-079`). Scripts : `scripts/backup.sh`,
`scripts/restore.sh`. Exploitation générale : `docs/OPERATIONS.md`.

## 1. Objectifs RPO / RTO par composant (`INC-20-049`)

| Composant | RPO | RTO | Mécanisme de reprise |
|---|---|---|---|
| PostgreSQL `identity_db` (identités, compte_ops, audit, sessions, inbox, outbox, réconciliation) | **≤ 15 min** (PITR) ; ≤ 1 h (dump logique) | **≤ 4 h** | PITR (§3) ou restauration dump (§4) |
| Realm Keycloak `aspen` (comptes, credentials) | **24 h** (export realm) | **≤ 8 h** | Export JSON realm + rejeu événements (§5) |
| Configuration service (variables, secrets) | **0** (versionnée / coffre) | **≤ 1 h** | `ENVIRONMENT_VARIABLES.md`, `SECRETS_MANAGEMENT.md` |
| Artefact applicatif (image/JAR) | **0** (registry immuable) | **≤ 30 min** | `DEPLOYMENT.md` rollback N/N-1 |
| Données objets (I10 storage) | selon contrat Object Storage | selon contrat | hors périmètre Identity (DEV-AI-10) |

RPO/RTO sont des **cibles** ; chaque exercice de restauration (§6) les mesure et consigne le
résultat réel dans `VALIDATION_REPORT.md`.

## 2. Sauvegardes automatisées (`INC-20-050`)

- **Dump logique** : `scripts/backup.sh` → `pg_dump -Fc --compress=6`, répertoire
  `BACKUP_DIR` (défaut `./backups`, `chmod 700`), rétention glissante `BACKUP_RETENTION`
  (défaut **14** dumps).
- **Planification** : cron/systemd timer sur l'hôte DB ou sidecar dédié, ex.
  `15 * * * * /opt/aspen/scripts/backup.sh` (horaire) + dump quotidien conservé plus longtemps
  via `BACKUP_RETENTION` distinct. Le script est idempotent et sans état.
- **Manifeste** `<label>.manifest` : date, base, hôte, taille, **SHA-256**, chiffrement, outil —
  vérifié avant toute restauration.
- **Vérification d'intégrité** : `pg_restore --list <dump>` doit lister le TOC sans erreur.

## 3. PITR — restauration à un instant (`INC-20-051`)

Le dump logique seul ne couvre pas le PITR. Configuration requise côté PostgreSQL :

```ini
wal_level = replica
archive_mode = on
archive_command = 'pgbackrest --stanza=aspen archive-push %p'   # ou wal-g / archive_command custom
```

- Outil recommandé : **pgBackRest** (ou WAL-G) avec dépôt chiffré et rétention WAL calée sur le
  RPO 15 min. `pgbackrest --stanza=aspen expire` gère la rétention.
- PITR : `pgbackrest --stanza=aspen --type=time "--target=2026-01-15 10:30:00+00" restore`
  puis rejeu WAL automatique jusqu'à la cible.
- **Attention migrations** : une restauration PITR avant une migration `V<n>` rend la base
  incohérente avec le code courant → restaurer l'image/JAR **alignée sur la version Flyway** de
  la cible, ou rejouer les migrations EXPAND_CONTRACT manquantes après coup.

## 4. Restauration (`INC-20-051/053`)

`scripts/restore.sh <dump> [--confirm]` :

- déchiffre `.gpg` via `BACKUP_GPG_KEYRING` si nécessaire ;
- **garde-fous** : `--confirm`/`RESTORE_CONFIRM=I_UNDERSTAND` obligatoire, refus en profil `prod`
  sans `DEPLOY_CONFIRM=I_UNDERSTAND` ;
- `pg_restore --clean --if-exists --exit-on-error`.

Post-restauration : vérifier `flyway_schema_history`, `/actuator/health/readiness`,
`scripts/smoke-test.sh`, puis rejeu Outbox/Inbox (`account_operation` `PENDING` repris par le
worker ; `inbox_event` `RECEIVED`/`FAILED` rejoués par `processDueInboxEvents`).

## 5. Anti-résurrection (`INC-20-054`)

Contrôles en place :

- **Révocation de sessions** : `DISABLE_KEYCLOAK`/suspension → opération `REVOKE_SESSIONS` +
  `session_event` ; compte non `ACTIVE` bloqué sur endpoints protégés.
- **Détection remote-only** : chaque run de réconciliation `FULL` compare
  `GET /admin/realms/{realm}/users/count` au nombre d'identités locales liées
  (`keycloakUserId != null`). Écart > 0 → jauge `aspen.reconciliation.remote_only_users`,
  `WARN` log, métadonnée `remoteOnlyUsers` dans l'audit `RECONCILIATION_RUN` → **revue humaine**
  (jamais d'action automatique sur Keycloak — DEV-AI-10/11). Compteur KC indisponible → check
  ignoré, run non en échec.
- **Restauration partielle** : après PITR/restauration, lancer un run `FULL` — les comptes
  supprimés après le point de restauration mais présents dans Keycloak ressortent en
  `remote_only_users` ; les accès révoqués dont la session Keycloak persiste sont couverts par
  `revokeSessions` au prochain événement de cycle de vie.
- Runbook opérationnel : `docs/observabilite/runbook-identity-service.md` (§ réconciliation).

## 6. Exercices de restauration (`INC-20-053`)

Procédure semestrielle (ou après chaque changement de schéma majeur) :

1. Restaurer le dernier dump sur une base **jetable** (`identity_restore_test`).
2. `pg_restore --list` + `flyway_schema_history` : toutes les migrations `success=true`,
   version = code déployé.
3. Démarrer le service contre la base restaurée (profil `test`/`staging`), smoke test.
4. Mesurer RPO effectif (perte max observée) et RTO (durée restore→healthy) → consigner dans
   `VALIDATION_REPORT.md`.
5. Tester un PITR sur cible horaire si pgBackRest est déployé.

Fréquence et résultats = engagement ops ; en l'absence d'infrastructure, le drill reste
`NOT_ASSESSED` (honnêteté de traçabilité — voir `CA-20-053`).

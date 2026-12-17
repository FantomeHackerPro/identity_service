# Exploitation — ASPEN Identity Service

Référentiel : `ASP-ID-INC-20-055..058` (`WP-ID-079`/`WP-ID-080`). Installation/déploiement :
`docs/DEPLOYMENT.md` ; configuration : `docs/ENVIRONMENT_VARIABLES.md` ; secrets :
`docs/SECRETS_MANAGEMENT.md` ; supervision : `docs/observabilite/` ; sauvegardes :
`docs/BACKUP_RESTORE.md`.

## 1. Installation & exploitation courante (`INC-20-055`)

- **Installation** : `Dockerfile` multi-stage (non-root uid 10001) + `docker-compose.yml` ;
  migrations Flyway automatiques au démarrage (`ddl-auto=validate`).
- **Démarrage** : `docker compose --profile app up -d` ; santé :
  `/actuator/health/liveness|readiness` ; smoke : `scripts/smoke-test.sh`.
- **Exploitation** : profils `local`/`test`/`staging`/`prod` (HTTPS + secrets obligatoires hors
  `local`/`test`) ; workers planifiés (Outbox, Inbox, réconciliation, purges) avec verrous
  advisory — multi-instance sûr ; monitoring Prometheus `/actuator/prometheus` +
  `alertes-prometheus.yml` + dashboard Grafana.
- **Runbooks** : `docs/observabilite/runbook-identity-service.md` (8 procédures diagnostics),
  `docs/RUNBOOK_LOCAL.md` (dev local).

## 2. Gestion des incidents (`INC-20-056`)

| Sévérité | Critère | Première action |
|---|---|---|
| **SEV-1** | service down, auth impossible, fuite suspectée | page astreinte ; `readiness`/`liveness` ; rollback image N-1 (`DEPLOYMENT.md`) ; si compromission : rotation secrets (`SECRETS_MANAGEMENT.md` §5) + audit `audit_entry` |
| **SEV-2** | backlog Outbox/Inbox croissant, réconciliation en échec, timeout Security | runbook observabilité §backlog ; vérifier Keycloak/Security joignables ; rejouer Inbox (`10-016`) si besoin |
| **SEV-3** | divergence `remote_only_users` > 0, purge, alerte warning | revue manuelle runbook réconciliation ; décision `APPLY_REMOTE`/`KEEP_LOCAL`/`ESCALATE` |

Traçabilité incident : chaque traitement significatif → `audit_entry` (acteur `SYSTEM`/`USER`)
+ entrée `VALIDATION_REPORT.md` si correctif livre. Post-incident : mettre à jour
`RISK_REGISTER.md` si un risque nouveau apparaît.

## 3. Mises à jour des dépendances (`INC-20-057`)

- **Continu** : Dependabot (`.github/dependabot.yml`) — PR hebdo `maven` + `github-actions`.
- **Scan** : `./mvnw -Psupply-chain verify` (OWASP dependency-check, seuil CVSS 7) avant
  release ; exceptions dans `dependency-check-suppressions.xml` + `VULNERABILITY_EXCEPTIONS.md`
  (justification, expiry trimestrielle).
- **Image** : Trivy en CI (`image-scan`, `.trivyignore` gouverné).
- **Rythme** : revue des PR Dependabot sous 30 j ; upgrades majeurs Spring Boot = WP dédié
  (`REUSE_FIRST`, non-régression `mvnw verify` obligatoire).
- **Cadence de release** : tag `git describe` immuable → image → `deploy.sh` (§DEPLOYMENT).

## 4. Reprise après sinistre (`INC-20-058`)

Scénarios et ordre de restauration :

1. **Perte base PostgreSQL** → PITR (§3 `BACKUP_RESTORE.md`) ou `restore.sh` ; vérifier
   `flyway_schema_history` + smoke ; rejeu Outbox/Inbox automatique.
2. **Perte realm Keycloak** → restaurer export realm JSON ; les identités locales conservent
   `keycloakUserId` → run `FULL` de réconciliation réaligne (attributs, statuts) ; les comptes
   `remote_only_users` (restauration partielle) sont signalés pour revue.
3. **Perte hôte applicatif** → redeployer image taguée (`deploy.sh`) ; aucun état local
   (stateless, pas de session serveur — sessions externalisées Keycloak + `user_session` DB).
4. **Perte totale site** → provisionner infra (compose/k8s hors scope), restaurer DB (§1/2),
   redeployer service (§3), smoke + vérification alertes.
5. **Perte coffre secrets** → rotation complète `SECRETS_MANAGEMENT.md` §4.

Les exercices de restauration (§6 `BACKUP_RESTORE.md`) valident ces scénarios et mesurent
RPO/RTO réels.

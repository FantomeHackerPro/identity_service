# Gestion des secrets — ASPEN Identity Service (`WP-ID-073`, `INC-20-007..012`)

> Secrets au sens large : mots de passe datasource, `client_secret` Keycloak (admin + service-auth),
> jetons techniques, clés JWKS compromises. **Jamais** de secret dans Git, les logs, `audit_entry`
> ou les contrats (`DEV-AI-09`).

## 1. Inventaire des secrets gérés

| Secret | Variable d'environnement | Usage | Isolation par env |
|---|---|---|---|
| Mot de passe PostgreSQL | `DB_PASSWORD` | datasource Hikari | credentials distincts par environnement (`local`/`test`/`staging`/`prod`) — bases et rôles séparés |
| Secret client admin Keycloak | `KEYCLOAK_ADMIN_CLIENT_SECRET` | `KeycloakAdminService` (provisionnement, sessions, users) | client `aspen-identity-admin` dédié par realm/environnement |
| Secret client technique | `SERVICE_AUTH_CLIENT_SECRET` | mode `TECHNICAL` (`client_credentials`) vers Security/Project/Notification/ObjectStorage | client dédié `aspen-identity-service` — **distinct** du client admin (contrôle `StartupConfigurationValidator`) et **jamais** autorisé sur `/api/v1/internal/**` |
| `kid` de signature compromis | `KEYCLOAK_BLOCKED_KEY_IDS` | liste blanche d'algorithmes + `kid` bloqués (`JwtHeaderValidator`) | par environnement |

Le mode par défaut `SERVICE_AUTH_MODE=USER_BEARER` propage le jeton utilisateur ; `TECHNICAL`
exige `client-id`/`client-secret`/`audience`/`scopes` configurés — échec au démarrage sinon
(fail closed).

## 2. Interdiction dans le code et les contrats (`20-007`)

- Tous les secrets passent par `${VAR}` dans `application*.yaml` — aucun littéral.
- **Détection automatique** (`20-011`) : `KeycloakGovernanceGateTest.noLiteralSecretMayBeCommittedInGovernedFiles`
  scanne `.env.example` + les 4 `application*.yaml` à chaque `mvnw verify` : toute assignation
  `secret|password = valeur` non `${...}` et hors liste blanche (`change-me-local-only`,
  `test-admin-secret`, `changeme`, `change-me`) **fait échouer le build**.
- `AuditDataSanitizer` masque secrets/jetons dans les snapshots d'audit ; les logs n'incluent
  jamais `Authorization` ni de credential.

## 3. Isolation par environnement (`20-008`)

- Profils Spring `local`/`test`/`staging`/`prod` — `application-staging.yaml` créé (`WP-ID-073`),
  `prod`/`staging` partagent `validateStrictEnvironment` (HTTPS, pas de placeholder, swagger off).
- Secrets injectés par variables d'environnement / gestionnaire de secrets de la plateforme —
  **jamais** de valeur par défaut dangereuse en prod (valeurs par défaut = `localhost`/vides,
  rejetées par le validateur hors `local`/`test`).

## 4. Rotation des secrets techniques (`20-010`)

Procédure (à exécuter par l'exploitation, fenêtre de maintenance si requis) :

1. **Générer** le nouveau secret côté fournisseur (Keycloak : *Clients → Credentials → Regenerate* ;
   PostgreSQL : `ALTER ROLE … PASSWORD`).
2. **Injecter** la nouvelle valeur (`KEYCLOAK_ADMIN_CLIENT_SECRET` / `SERVICE_AUTH_CLIENT_SECRET` /
   `DB_PASSWORD`) dans le gestionnaire de secrets de l'environnement — ne pas éditer Git.
3. **Redémarrer** les instances Identity Service (rolling si multi-instance — voir §6).
4. **Vérifier** : `mvnw verify` non concerné ; health check + smoke test d'une opération
   Keycloak (`POST /api/v1/identities` ou appel admin) ; métriques `aspen.keycloak.calls`
   sans hausse de `outcome="failure"`.
5. **Révoquer** l'ancien secret côté fournisseur une fois le nouveau confirmé (chevauchement
   possible selon le fournisseur : deux credentials actifs temporaires).
6. **Consigner** la rotation dans le registre des incidents/exploitation (date, secret, env).

Fréquence recommandée : à chaque suspicion de compromission, départ d'un opérateur ayant eu
accès, ou trimestriellement pour les secrets techniques.

## 5. Révocation d'un secret compromis (`20-012`)

1. **Immédiat** : révoquer le secret côté fournisseur (Keycloak *Credentials → Delete* ;
   PostgreSQL rotation du rôle).
2. **Circonscrire** : si `SERVICE_AUTH_CLIENT_SECRET` compromis → les appels interservices
   `TECHNICAL` échoueront (fail closed) : rétablir avec nouveau secret (§4) ; si
   `KEYCLOAK_ADMIN_CLIENT_SECRET` compromis → opérations admin Keycloak indisponibles
   jusqu'à rotation (les parcours métier `USER_BEARER` restent fonctionnels).
3. **Auditer** : `audit_entry` + logs Keycloak pour détecter des usages anormaux pendant la
   fenêtre de compromission ; évaluer l'impact (opérations `account_operation` `FAILED`).
4. **Post-incident** : mettre à jour `RISK_REGISTER.md`, vérifier qu'aucun secret n'a été
   commité (`git log -p --all -S '<fragment>'` + gate test), et si un secret a été versionné :
   le considérer compromis **définitivement** — rotation obligatoire même après suppression
   du commit (l'historique Git conserve la valeur).

## 6. Compatibilité multi-instance

Les secrets étant injectés par environnement (pas de fichier local), plusieurs instances
partagent la même configuration sans état local — redémarrage rolling possible pendant une
rotation (§4 étape 3).

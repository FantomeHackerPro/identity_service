# INCRÉMENT I2 — Intégration Keycloak
Relis AGENTS.md, docs/INDEX.md et docs/DECISIONS.md. I0 et I1 sont validés. Respecte la convention d'architecture (module `keycloak` : interface `KeycloakAdminService` + `services/providers/KeycloakAdminServiceProvider`, DTO dans `dtos/`) et les arbitrages déjà actés.
Exigences visées : IDM-FR-002, 005, 006, 007 et le socle technique de IDM-FR-024 (la révocation de sessions est exposée ici, les transitions d'état arrivent en I4).

## 1. Client Keycloak Admin API
Interface `KeycloakAdminService`, opérations minimales : créer un utilisateur (sans mot de passe), retrouver par attribut `aspenIdentityId` ou par email exact, lire `emailVerified`, déclencher l'email de vérification (action requise VERIFY_EMAIL), désactiver/réactiver un utilisateur, révoquer toutes ses sessions.
- Compte technique : client credentials, service account avec les seuls rôles realm-management nécessaires ; secret via configuration externalisée (propriétés typées `@ConfigurationProperties` dans `configs`), jamais dans Git.
- `RestClient` avec timeouts connexion/lecture explicites, cache du token technique jusqu'à expiration, un seul rafraîchissement concurrent.
- Mapper les erreurs Keycloak vers des exceptions applicatives typées : transitoire (timeout, 5xx, 429) vs définitive (4xx, conflit). Seules les erreurs transitoires sont rejouables.
- Ne jamais logger Authorization, tokens, secrets ni corps de requête contenant des données de vérification.

## 2. Workflow de création (POST /api/v1/identities) — aucun appel réseau dans une transaction SQL
1. Transaction courte : contrôle d'unicité de l'email normalisé, génération de l'UUID ASPEN, insertion de `user_identity` en PENDING_VERIFICATION (`keycloak_user_id` encore NULL), insertion de `account_operation` CREATE_IDENTITY en PENDING avec `idempotency_key`, entrée d'historique de cycle de vie.
2. Hors transaction : passer l'opération en PROCESSING, créer l'utilisateur Keycloak avec l'attribut `aspenIdentityId` = UUID ASPEN, email non vérifié, action requise VERIFY_EMAIL.
3. Transaction courte : enregistrer `keycloak_user_id`, opération COMPLETED, audit de création.
   Réponse : `identityId`, `status=PENDING_VERIFICATION`, `operationId`. Aucun secret.
   Si `keycloak_user_id` est NOT NULL dans le dictionnaire du PRD, adapte la migration : NULL autorisé tant que non lié, UNIQUE partiel ; consigne la décision dans DECISIONS.md.

## 3. Pannes et réconciliation (cas à implémenter ET tester)
- Keycloak indisponible ou erreur transitoire : opération FAILED, `attempt_count` incrémenté, `next_retry_at` calculé (backoff borné), `last_error_code/message` expurgés ; réponse 503 DEPENDENCY_UNAVAILABLE ; l'identité locale reste PENDING_VERIFICATION et l'opération est rejouable.
- Keycloak créé mais écriture locale échouée : l'opération reste rejouable ; au rejeu, rechercher d'abord l'utilisateur par `aspenIdentityId` et relier au lieu de recréer (aucun doublon).
- Conflit côté Keycloak (email déjà présent) : relier seulement si `aspenIdentityId` correspond, sinon 409 EMAIL_ALREADY_EXISTS.
- Rejeu avec la même `idempotency_key` : même résultat, aucun second effet.
  Prévois la méthode de reprise utilisée plus tard par `POST /admin/account-operations/{id}/retry` (I5), sans exposer l'endpoint maintenant.

## 4. Confirmation de vérification email (décision ouverte du PRD §36)
Implémente derrière une interface `EmailVerificationConfirmationService`. Propose l'option « vérification contrôlée » (lecture de `emailVerified` côté Keycloak, déclenchée à la demande, sans plugin ni webhook) comme défaut, avec ses compromis face à l'option événement/webhook. Marque-la « proposition » dans DECISIONS.md et attends ma confirmation avant de coder l'activation. Passage à ACTIVE uniquement après confirmation, avec historique et audit.

## 5. Blocage des comptes non actifs
Un compte non ACTIVE (statut local) doit être refusé sur les endpoints protégés applicatifs, hors `/me` en lecture si le PRD le permet : à vérifier dans le PRD §10 et consigner. Le contrôle repose sur le `sub` du JWT résolu vers `keycloak_user_id`.

## 6. Tests
- WireMock : parcours nominal, timeout, 5xx, 409, token technique expiré, rejeu idempotent, relink après échec local.
- Testcontainers PostgreSQL : unicité email normalisé, `keycloak_user_id` unique, contraintes de `account_operation`.
- Sécurité : création sans USER_CREATE → 403 ; JWT invalide → 401.
- Vérifier par assertion qu'aucun log ni audit ne contient de token ou de secret.
  `mvn verify` doit passer. Termine par le récapitulatif habituel (fait / écarts / points ouverts) puis stop.
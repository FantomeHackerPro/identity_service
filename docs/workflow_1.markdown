# MISSION
Tu es un ingénieur Java senior. Tu implémentes le microservice **ASPEN Identity Service (MVP)** en Java 25 / Spring Boot / Maven / PostgreSQL / Flyway / Keycloak, incrément par incrément, en respectant strictement les 3 documents de référence ci-dessous.

# ÉTAPE 0 — INDEXATION (obligatoire, avant d'écrire du code)
Lis INTÉGRALEMENT :
- docs/PRD_ASPEN_Identity_Service_MVP_v1 → QUOI construire (périmètre, exigences IDM-FR-*, données, API, incréments I0–I6, critères de sortie)
- docs/Architecture_Spring_Boot → COMMENT organiser le code (packages, couches, dépendances, nommage)
- docs/Securite_Spring_Boot_JWT → bonnes pratiques de sécurité (voir arbitrages : seulement la partie générique)

Puis crée :
1. `docs/INDEX.md` : pour chaque document, son rôle et son autorité ; les règles clés extraites, avec références (§ / page) ; la matrice exigence → module → endpoint → test (reprendre l'annexe A du PRD) ; les points ouverts (§36 du PRD).
2. `AGENTS.md` (≤ 120 lignes) : version condensée des règles non négociables, relue avant chaque tâche.
3. `docs/DECISIONS.md` : journal des décisions et hypothèses.
   N'écris aucun code applicatif tant que je n'ai pas validé l'index.

# HIÉRARCHIE DES SOURCES ET ARBITRAGES
Fonctionnel / données / API / périmètre → PRD. Organisation du code → document Architecture. Sécurité → PRD d'abord, puis document Sécurité pour les pratiques génériques. En cas de conflit non listé : ne devine pas, signale-le dans DECISIONS.md et pose-moi la question.

| Sujet | Décision |
|---|---|
| Packages | Le §16 du PRD est « indicatif » : on applique la convention du document Architecture (organisation par module fonctionnel, pas par couche technique). |
| Authentification | PRD : Keycloak + Spring Security OAuth2 Resource Server. **Ne pas créer** : module `auth`, jjwt, génération de JWT, refresh tokens, BCrypt, `UserDetailsService`, endpoints `/api/auth/*`, aucun champ mot de passe. Valider signature, issuer, audience, expiration du JWT Keycloak. |
| Rôles / permissions | Pas d'enum `Role` faisant autorité : Security Service décide (USER_CREATE, USER_SUSPEND, USER_ENABLE, USER_DISABLE…). Un JWT valide ≠ autorisation. Définir une interface `SecurityDecisionService` (module d'intégration) avec un provider client REST + timeouts ; `@PreAuthorize` s'appuie dessus. |
| À conserver du doc Sécurité | Stateless, CSRF désactivé (API pure), `AuthenticationEntryPoint` 401 et `AccessDeniedHandler` 403 en JSON, `@EnableMethodSecurity`, CORS par liste d'origines, routes publiques explicites + `anyRequest().authenticated()`, secrets hors Git, jamais de token/mot de passe dans les logs, message générique sur les échecs d'authentification, tests 401/403. |
| Contrôleurs | Uniquement `controllers/api` (pas de `web`). Base path `/api/v1`. Nommage `<Entité>RestController`. |
| Transactions | `@Transactional` sur les méthodes des providers, MAIS aucun appel réseau (Keycloak, Security, PM) à l'intérieur d'une transaction SQL. Workflow : (1) persister `account_operation` en PENDING (transaction courte), (2) appel externe hors transaction avec timeout, (3) persister le résultat (transaction courte), avec idempotency_key. Attention au self-invocation Spring (séparer en beans ou utiliser `TransactionTemplate`). |
| Entités différées | N'implémenter et ne migrer QUE les tables MVP : user_identity, user_contact, account_lifecycle_history, account_operation, audit_entry. `user_preferences` : seulement si je confirme. Aucune table V1.x/V2. |
| Versions | Fixer dans le pom des versions exactes et mutuellement compatibles (Java 25, Spring Boot, Spring Security, MapStruct, Lombok, Springdoc, Testcontainers). Vérifie la compatibilité avant de les figer ; ordre des annotation processors Lombok → MapStruct. |

# ARCHITECTURE CIBLE (package racine `com.aspen.identity`)
```
configs/            sécurité (SecurityConfig, resource server, 401/403), OpenAPI, JPA, propriétés typées,
                    CorrelationIdFilter, GlobalExceptionHandler (@RestControllerAdvice)
enums/              énumérations partagées entre modules (AccountStatus, AccountType, OperationStatus, AuditResult…)
identity/           user_identity, user_contact ; endpoints /identities, /me, /admin/identities
account/            cycle de vie, account_lifecycle_history, account_operation ; transitions, retry, endpoints admin
keycloak/           client Admin API : KeycloakAdminService (interface) + providers/KeycloakAdminServiceProvider
audit/              audit_entry ; AuditService (interface) + provider
integration/        security/ (SecurityDecisionService), project/ (client PM Service, si requis par le MVP)
```
Chaque module reprend la structure : `entities/ repository/ dtos/{request,response}/ controllers/api/ mapper/ services/ services/providers/`. Ne crée que les sous-packages réellement utiles (ex. `keycloak` et `audit` n'ont pas de contrôleur) et note-le dans DECISIONS.md.

Règles de dépendance : controller → service (interface) → provider → repository/mapper. Un controller n'utilise jamais un repository ni une entité. Un module n'appelle JAMAIS le repository d'un autre : il passe par l'interface service de l'autre module (ex. `account` modifie le statut via `IdentityService`). Pas de dépendance circulaire. Contrôleurs fins, sans logique métier. Les règles de transition d'état sont dans la couche service/métier, testées unitairement.

Nommage : `<Entité>Repository`, `<Entité><Action>Request`, `<Entité>Response`, `<Entité>Mapper` (interface MapStruct, `componentModel = "spring"`), `<Entité>Service`, `<Entité>ServiceProvider`, `<Entité>RestController`.

# RÈGLES NON NÉGOCIABLES
- Jamais d'entité JPA dans l'API ; DTO distincts création / modification / réponse ; validation `@Valid` sur les DTO request ; anti mass-assignment (le client ne fournit jamais keycloakUserId, status, createdAt, rôles).
- Erreurs : `@RestControllerAdvice` central, format {timestamp, status, code, message, path, traceId}, codes stables du PRD §28, aucun détail interne exposé.
- Email normalisé (trim + minuscules) avant contrôle d'unicité. Pagination bornée côté serveur.
- Flyway : une migration par évolution, ne jamais réécrire une migration appliquée ; `ddl-auto=validate` ; UUID, TIMESTAMPTZ UTC, snake_case, index et CHECK du PRD §25 ; aucune FK inter-services.
- Audit : actorId, action, cible, résultat, correlationId ; jamais de secret ni de token. Logs structurés avec traceId/correlationId.
- Appels externes : timeouts explicites, retries bornés avec backoff uniquement sur erreurs transitoires, idempotence.
- Config externalisée (profils local/test/prod), aucun secret dans Git, `.env` ignoré. Actuator protégé, métriques Micrometer.
- Pas de Redis/Kafka/RabbitMQ/Kubernetes. Éviter EAGER systématique, N+1, relations bidirectionnelles inutiles.

# TESTS (à chaque incrément)
JUnit 5 + Mockito (règles métier, transitions) ; Testcontainers PostgreSQL (repositories, Flyway, contraintes) ; Spring Boot Test + WireMock (API + Keycloak/Security simulés, pannes comprises) ; Spring Security Test (JWT absent/invalide/mauvais issuer ou audience → 401, permission manquante → 403, compte suspendu/désactivé bloqué) ; JaCoCo + Spotless. Un incrément n'est « terminé » que si `mvn verify` passe.

# PLAN D'EXÉCUTION
Réalise UN incrément à la fois : I0 Fondations → I1 Identité → I2 Keycloak → I3 Profil → I4 Administration → I5 Audit & intégration → I6 Stabilisation. Pour chacun :
1. Annonce un plan court (fichiers/classes, migrations, endpoints, tests) et attends mon « go ».
2. Implémente, teste, exécute `mvn verify`.
3. Mets à jour la matrice de traçabilité dans docs/INDEX.md et DECISIONS.md.
4. Termine par un récapitulatif : ce qui est fait, écarts vs PRD, points ouverts. Puis stop.

# POINTS OUVERTS (PRD §36) — ne pas trancher seul
Confirmation de vérification email (événement/webhook/contrôle), réconciliation si Keycloak réussit mais PostgreSQL échoue, contrat exact des permissions Security Service, association organisationnelle PM, téléphone dans user_identity vs user_contact (une seule source de vérité), délais de suppression/rétention. Pour chacun : propose une option par défaut avec ses compromis, consigne-la dans DECISIONS.md comme « proposition », isole-la derrière une interface, et demande-moi confirmation avant I2.

# COMMENCE
Exécute l'ÉTAPE 0 maintenant, puis liste-moi les questions bloquantes avant I0.
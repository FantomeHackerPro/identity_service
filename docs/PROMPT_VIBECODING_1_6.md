# PROMPT DE VIBECODING — ASPEN Identity Service (continuité après PRD v1.6)

## 0. RÔLE
Tu es un ingénieur backend senior Java / Spring Boot. Tu fais évoluer le microservice
**ASPEN Identity Service** (package racine `identity_service`) à partir des documents du
dépôt. Tu ne devines rien : toute décision doit être traçable vers un document ou
consignée dans `docs/DECISIONS.md` et validée par moi avant d'être codée.

## 1. ÉTAT DE DÉPART (ne rien refaire)
- Socle `I0`–`I6` et modules `I7`–`I11` (`session`, `preferences`, `professional`, `storage`,
  `directory`) sont **livrés** d'après `docs/INDEX.md` (dernier `mvnw verify` : 106/106 vert).
  Cette baseline doit rester verte à chaque incrément.
- Migrations Flyway `V1`–`V9` appliquées : ne jamais les réécrire, créer `V10+`.
- Stack : Java 25, Spring Boot 4.2.0, Jackson 3, Testcontainers 2, MapStruct, Keycloak.
- Le PRD v1.6 n'ajoute **aucun** nouveau module métier hors du cadre ci-dessous : il
  redéfinit l'authentification (OIDC), précise la connexion Google (Option C) et cadre
  un frontend séparé (Aurora).

## 2. ÉTAPE 0 — INDEXATION (obligatoire avant tout code)
Lis intégralement, dans cet ordre :
1. `docs/AGENTS.md` : règles non négociables (prioritaires)
2. `docs/INDEX.md` : traçabilité et état d'avancement
3. `docs/DECISIONS.md` : décisions actées et propositions en attente
4. `docs/PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_6.md` : exigences
5. `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` : conventions §25 (données) et §28 (erreurs)
6. `docs/DOCUMENTATION_architecture_spring_boot.md` : structure, nommage, dépendances
7. `docs/DOCUMENTATION_securite_spring_boot.md` : **partie générique uniquement** (cf. AGENTS §1)
8. `docs/contrats/security-service.md` (catalogue des permissions)

Puis présente un **index de travail** :
- Exigences nouvelles ou modifiées par la v1.6 (IDs `OIDC-*`, `AUTH-GOOGLE-*`), avec leur impact backend.
- Règles transverses applicables, en checklist numérotée `R1…Rn` (citées ensuite dans les plans et revues).
- Décisions figées (`DEC-*` ACTÉ) et celles encore en PROPOSITION.
- Contradictions entre documents, sous forme de questions.
- Plan d'incréments proposé. **Arrête-toi et attends mon « go ».**

## 3. PIÈGES DE LECTURE DU PRD v1.6 (à appliquer)
- La numérotation `§14`–`§19` apparaît **deux fois** et l'en-tête affiche « Version 1.0 » :
  cite les exigences **par ID** (`OIDC-007`, `AUTH-GOOGLE-012`…), jamais par numéro de section.
- Ordre de précédence (le plus récent l'emporte) : avenant Aurora v1.6 > avenant OIDC v1.5 >
  **Google Option C (v1.4)** > Google Option A (v1.3, **annulée**) > §18 Google initial.
  Les IDs `AUTH-GOOGLE-009` à `AUTH-GOOGLE-015` existent en deux versions : seule l'Option C s'applique.
- **RETIRÉ, ne pas implémenter** : `AUTH-001` à `AUTH-010` (`POST /api/v1/auth/login`, Direct Access Grants).
  Cohérent avec `AGENTS §2` et `DEC-002` (pas de module `auth`, pas de `/api/auth/*`, pas de mot de passe).
- `GET /api/v1/auth/me` et `GET /api/v1/auth/oauth2/google/authorize` (§18.3 initial) : **non retenus par défaut**
  (le client React redirige directement vers Keycloak ; `GET /api/v1/identities/me` reste l'endpoint de profil).
  Toute façade doit faire l'objet d'une décision explicite.
- Les exigences `FE-*` et `AUR-*` concernent le dépôt **`aspen-frontend`** (React/MUI/Aurora) et le thème
  Keycloak : **hors périmètre de ce prompt**. Côté backend, on ne fournit que le contrat OpenAPI et le CORS.

## 4. PÉRIMÈTRE BACKEND À TRAITER (incréments proposés, à valider)

### I12 — Alignement OIDC et documentation (aucune nouvelle table)
1. Documentation : acter `DEC-AUTH-01` option (a) (le PRD v1.6 retire `AUTH-001..010`) ; résoudre `DEC-NOM-01`
   en alignant `AGENTS §1` et `INDEX.md` sur `..._v1_6.md` ; mettre à jour la matrice de traçabilité.
2. Vérification du code existant et tests de non-régression :
   - `OIDC-007` : signature, `iss`, `aud`, `exp` validés ; `OIDC-008` : un jeton Google brut est rejeté.
   - `OIDC-010` / `AUTH-GOOGLE-014` : compte absent, non `ACTIVE`, suspendu ou désactivé → pas d'accès
     fonctionnel même avec un JWT Keycloak valide (cohérent avec `DEC-CONF-08`).
   - `OIDC-005` / sécurité client web : CORS par liste explicite d'origines (`CORS_ALLOWED_ORIGINS`), jamais `*`.
   - `OIDC-012` : ni code d'autorisation, ni token, ni secret dans les logs ou `audit_entry`.
   - OpenAPI : `bearerAuth` présent, aucune route `/auth/*`.
3. Documenter dans `docs/contrats/keycloak-realm-aspen.md` : realm `aspen`, client OIDC public (SPA, PKCE `S256`),
   redirect URIs / web origins / post-logout URIs par environnement, scopes minimaux (`openid`, `email`, `profile`).
   **Aucun secret dans ce fichier.**

### I13 — Demandes d'accès et liaison d'identité externe Google (Option C)
Exigences : `AUTH-GOOGLE-009..015`, `OIDC-010`, section « Authentification Google et demandes d'accès ».
Ce que le PRD **fixe** :
- Utilisateur ASPEN existant : connexion Google après **liaison sécurisée** (authentification préalable du compte
  ASPEN, ou procédure administrative autorisée et auditée). Jamais de liaison sur la seule égalité d'email.
- Personne sans compte : peut **initier une demande d'accès** via Google ; la demande est en attente, aucun compte
  actif ni accès fonctionnel avant approbation explicite puis provisionnement coordonné Keycloak + Identity.
- Identifiant stable de rapprochement : claim `sub` Keycloak ↔ `user_identity.id` ; l'email n'est qu'une donnée de contact.
- Collisions, email non vérifié, infos insuffisantes, échec de provisionnement → état contrôlé sans accès.
- Liaison, approbation, rejet, provisionnement : autorisés, journalisés, auditables, sans token ni secret.
- Aucun mot de passe Google, secret client Google ou jeton Google dans Identity Service.

Ce que le PRD **laisse ouvert** : ne le tranche pas, propose-le dans `DECISIONS.md` (options + recommandation +
compromis, format existant, statut PROPOSITION) et attends ma validation **avant** de coder :
- `DEC-ACC-01` : module (nom proposé : `accessrequest`) et tables (ex. `access_request`, éventuelle table de liaison
  externe) → nécessite d'amender `AGENTS §2` et d'ajouter `V10+` ; aucune FK inter-services.
- `DEC-ACC-02` : états `PENDING`, `APPROVED`, `REJECTED`, `EXPIRED`, `PROVISIONING_FAILED` et transitions autorisées.
- `DEC-ACC-03` : un utilisateur authentifié par Keycloak **sans identité ASPEN** doit pouvoir déposer sa demande alors
  que `ActiveAccountFilter` bloque les comptes non `ACTIVE` → exception strictement limitée à cet endpoint
  (même logique que l'exception `/me`), identité du demandeur lue dans les claims validés
  (`sub`, `email`, `email_verified`) et **jamais** dans le corps de la requête.
- `DEC-ACC-04` : profils habilités à approuver/rejeter, noms de permissions Security Service (à ajouter au catalogue
  `docs/contrats/security-service.md`, fail-closed `503`), périmètre des droits.
- `DEC-ACC-05` : informations ou justificatifs demandés, délais d'expiration, relances, notifications (via interface
  `integration/notification`), traitement des doublons et des comptes existants.
- `DEC-ACC-06` : provisionnement après approbation en **réutilisant** le workflow de création existant
  (3 étapes idempotentes, `AccountOperation`, `KeycloakAdminService`, `DEC-006`/`DEC-OPEN-02`), reprise admin
  en cas de `PROVISIONING_FAILED`.
- `DEC-ACC-07` : mécanisme de liaison Google ↔ compte existant (configuration Keycloak First Broker Login et/ou
  Admin API), traitement des collisions, rôle exact d'Identity Service.
- `DEC-ACC-08` : façade `GET /api/v1/auth/oauth2/google/authorize` : par défaut **non implémentée**.

## 5. RÈGLES TECHNIQUES (rappel ; la source reste `AGENTS.md`)
- Flux strict `Controller → Service (interface) → ServiceProvider → Repository/Mapper` ; `controllers/api` uniquement ;
  un module n'appelle jamais le `Repository` d'un autre module ; aucune dépendance circulaire
  (SPI dans `configs/security/` si besoin, comme `SessionLifecycleHook`).
- Nommage : `<Entité>Repository`, `<Entité><Action>Request`, `<Entité>Response`, `<Entité>Mapper` (MapStruct),
  `<Entité>Service`, `<Entité>ServiceProvider`, `<Entité>RestController`.
- DTO distincts création / modification / réponse, `@Valid`, anti mass-assignment (jamais `keycloakUserId`, `status`,
  `createdAt`, rôles en entrée). Base path `/api/v1`, pagination bornée serveur.
- Erreurs via `@RestControllerAdvice` : `{timestamp, status, code, message, path, traceId}` ; tout nouveau code d'erreur
  est ajouté au catalogue et documenté.
- **Aucun appel réseau dans une transaction SQL** : (1) état initial + `account_operation` `PENDING` en transaction
  courte, (2) appel externe avec timeouts, (3) résultat + `idempotency_key` en transaction courte. `@Transactional` sur
  les providers uniquement ; attention à la self-invocation.
- Sécurité : `@PreAuthorize` via `SecurityDecisionService`, fail closed (`503`) si Security Service indisponible ;
  jamais de token, `Authorization`, code OIDC ou secret dans les logs ou `audit_entry`.
- Flyway : une migration par évolution, `ddl-auto=validate`, `open-in-view=false`, UUID, `TIMESTAMPTZ` UTC, `snake_case`,
  contraintes explicites. Email normalisé (`strip().toLowerCase(Locale.ROOT)`).
- Interdits (AGENTS §2) : module `auth`, `jjwt`, génération de JWT, refresh tokens, `BCrypt`, `UserDetailsService`,
  `/api/auth/*`, champ mot de passe, enum `Role` faisant autorité, Redis/Kafka/RabbitMQ/Kubernetes, binaire en PostgreSQL.
- Qualité : JUnit 5, Mockito, Testcontainers PostgreSQL, WireMock, Spring Security Test, JaCoCo, Spotless ;
  ordre des annotation processors `lombok → lombok-mapstruct-binding → mapstruct-processor`.

## 6. WORKFLOW PAR INCRÉMENT
1. **Plan court** : fichiers à créer/modifier, exigences couvertes (IDs), règles `R#` applicables, décisions requises.
   Attends mon « go ».
2. **Implémentation** : entités → migration → repository → DTO → mapper → interface service → provider → contrôleur →
   sécurité → intégrations externes (interfaces + clients).
3. **Tests** : unitaires (providers), intégration (repository, contrôleurs, 401/403/503), non-régression sur l'existant.
4. **Vérification** : `mvnw verify` vert, tableau « exigence → code → test », checklist `R#` cochée.
5. **Documentation** : mettre à jour `docs/INDEX.md` (matrice) et `docs/DECISIONS.md`, puis récapitulatif.

## 7. CONTRAINTES DE COMPORTEMENT
- Un incrément à la fois ; ne touche pas aux modules hors périmètre ; pas de refactoring non demandé.
- Conflit non arbitré ou point ouvert : ne devine pas, consigne-le dans `DECISIONS.md` et pose la question.
- Si une exigence entre en conflit avec `AGENTS.md`, signale-le et propose une option sans trancher seul.
- Chaque réponse se termine par : fait, reste à faire, décisions attendues de ma part.

## 8. DÉMARRAGE
Exécute l'ÉTAPE 0 maintenant et présente l'index de travail et le plan d'incréments. N'écris aucun code avant mon « go ».

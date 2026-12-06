# CONTEXTE

Tu reprends le dépôt ASPEN Identity Service (package racine `identity_service`, Java 25, Spring Boot 4.2.0, Maven). Les incréments I0 à I6 (socle MVP : identity, account, keycloak, audit, integration/{security,project}) sont TERMINÉS et validés (`mvn verify` 72/72 vert).

Mission : intégrer les 5 nouveaux modules du PRD incrémental (Session, Preferences, Professional, Storage, Directory) sans redévelopper ni casser le socle.

# DOCUMENTS À INDEXER (lecture intégrale obligatoire)

1. `AGENTS.md` : règles non négociables, à relire avant chaque tâche
2. `docs/DECISIONS.md` : décisions ACTÉES (DEC-001…008, DEC-CONF-*, DEC-OPEN-*, DEC-IMPL-*)
3. `docs/INDEX.md` : cartographie, matrice de traçabilité, état des incréments
4. `docs/PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md` : QUOI construire pour les nouveaux modules
5. `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` : PRD historique (codes d'erreur §28, conventions de données §25)
6. `docs/DOCUMENTATION_architecture_spring_boot.md`
7. `docs/DOCUMENTATION_securite_spring_boot.md` : partie générique uniquement
8. `docs/workflow_1.markdown` (et `workflow_keycloak.markdown` s'il existe)

Hiérarchie :

- Fonctionnel / API / données des nouveaux modules : PRD Nouvelles Fonctionnalités.
- Structure du code et nommage : Architecture + AGENTS.md.
- Sécurité : PRD et arbitrages d'abord, doc Sécurité pour le générique seulement.
- Une décision ACTÉE n'est modifiable que par une nouvelle entrée DEC explicite, validée par moi. Jamais implicitement.
- Conflit non arbitré : ne devine pas, consigne dans DECISIONS.md et demande.

# ORDRE D'IMPLÉMENTATION VALIDÉ

L'ordre du PRD (Session → Directory → Storage → Professional → Preferences) est remplacé par l'ordre suivant, validé par moi :

| Incrément | Module | Raison |
|---|---|---|
| I7 | `session` | Indépendant des autres nouveaux modules ; ne dépend que de `keycloak`, `audit`, `integration/security` |
| I8 | `preferences` | Pose le référentiel de visibilité (PRIVATE / ORGANIZATION / PROJECT, valeurs par défaut restrictives) dont dépendent Professional et Directory |
| I9 | `professional` | Consomme le référentiel de visibilité de Preferences |
| I10 | `storage` | Photo de profil et justificatifs ; l'association d'un justificatif à un élément professionnel se fait ici (Storage → Professional via interface Service, sens unique) |
| I11 | `directory` | Compose Identity, Professional et Preferences ; arrive en dernier pour éviter des bouchons à jeter |

Points d'attention liés à cet ordre :

- En I8, définis un référentiel de `fieldKey` extensible (par exemple un enum ou un registre dans `enums/`), afin que Professional puisse y ajouter ses champs en I9 sans casser les migrations déjà appliquées.
- Chaque incrément doit laisser le graphe de dépendances acyclique ; vérifie-le dans le plan avant le « go ».
- Si tu constates une contradiction avec cet ordre en cours de route, signale-la et attends ma décision, sans réordonner seul.

# PHASE 0 : INDEXATION ET CADRAGE (aucun code)

Parcours aussi le code existant, puis produis :

1. **Index des règles** applicables aux nouveaux modules (AGENTS + DECISIONS), avec la source de chaque règle.
2. **Inventaire du socle réutilisable**, avec chemins exacts : `SecurityDecisionService`, `AuditService`, `AuditDataSanitizer`, `KeycloakAdminService`, `RestClientSupport`, `PageResponse`, `GlobalExceptionHandler`, `CorrelationIdFilter`, `ActiveAccountFilter`, `ProjectMembershipService`, `AccountOperation`.
3. **Matrice de traçabilité** des nouvelles exigences (SES-001…020, DIR-001…015, STO-001…015, PRO-001…017, PRE-001…014) → module → endpoint → entité → permission → tests → incrément (I7 à I11).
4. **Amendements proposés** à `AGENTS.md` (§1 autorité documentaire, §2 périmètre et tables, §3 liste des modules) et nouvelles entrées pour `DECISIONS.md`, sous forme de diff. N'applique rien avant mon « go ».
5. **Registre des conflits** ci-dessous : options, compromis, recommandation.
6. **Plan détaillé des incréments I7 à I11** selon l'ordre validé : graphe de dépendances entre modules (acyclique), critères de sortie, risques.

Arrête-toi et attends mon « go ».

# CONFLITS CONNUS À INSTRUIRE (ne tranche pas seul)

- **C1 Tables** : DEC-007 et AGENTS §2 interdisent toute table hors MVP, et DEC-OPEN-09 a reporté `user_preferences`. Le nouveau PRD les rend nécessaires. Propose une nouvelle décision qui amende DEC-007, DEC-OPEN-09 et AGENTS §2, avec la liste exacte des tables autorisées par module.
- **C2 Fichiers** : DEC-CONF-04(4) a désactivé `spring.servlet.multipart` et délégué les fichiers à un microservice dédié. Le module Storage garde les métadonnées dans identity_db et délègue le binaire à un Object Storage externe. L'URL pré-signée est compatible, le proxy ne l'est pas sans nouvelle décision (DEC-STO-01). Aucun binaire en PostgreSQL.
- **C3 Directory** : la recherche multicritères (nom, compétences, langues, certifications, disponibilité, visibilité) porte sur 3 modules, mais un module n'appelle jamais le repository d'un autre. Présente 2 ou 3 options (interfaces Service renvoyant des ensembles d'ids / projection de recherche propre à Directory avec stratégie de cohérence / autre), avec les risques N+1, de pagination déterministe et de performance (DEC-DIR-01). Cette décision doit être prise avant I11, et les interfaces Service de Preferences (I8) et Professional (I9) doivent déjà être conçues pour la supporter.
- **C4 Session ↔ Keycloak** : DEC-OPEN-01 exclut SPI/webhook, et AGENTS §2 exclut les brokers. La collecte des événements passe donc par l'Admin API (polling), via une interface du module `keycloak`. Vérifie la version Keycloak, le mapping `sid` et la révocation individuelle (DEC-SES-01/02). Toute extension du module `keycloak` reste minimale et additive, avec tests de non-régression. Pour la réconciliation de 60 min et le risque multi-instance, verrouille comme DEC-IMPL-08 (`FOR UPDATE SKIP LOCKED`), sans nouvelle dépendance non justifiée.
- **C5 Chevauchement avec l'existant** : la révocation des sessions existe déjà dans le cycle de vie (DEC-IMPL-07, `REVOKE_SESSIONS`). La suppression logique est en SAFE DELETE (DEC-OPEN-06), alors que le PRD parle de suppression/anonymisation. Ne duplique rien. Définis les points d'appel account → nouveaux modules en gardant le graphe acyclique (voir DEC-IMPL-03).
- **C6 Permissions et intégrations** : le catalogue actuel est USER_* et ACCOUNT_OPERATION_*. Les nouvelles permissions du PRD sont des propositions (DEC-CROSS-01) : centralise-les à un seul endroit et étends `docs/contrats/security-service.md`. Notification Service et Object Storage : crée seulement des interfaces sous `integration/` (WireMock pour les tests), sans appel bloquant tant que le contrat n'est pas validé.

Les autres décisions ouvertes du PRD (DEC-SES-*, DEC-STO-02, DEC-PRO-01, DEC-PRE-01) vont aussi dans le registre, chacune avec ta recommandation et l'incrément avant lequel elle doit être tranchée.

# RÈGLES D'IMPLÉMENTATION (rappel de AGENTS.md et DECISIONS.md)

## Architecture

- Modules `session`, `preferences`, `professional`, `storage`, `directory` sous `identity_service`, avec uniquement les sous-packages utiles : `entities/`, `repository/`, `dtos/{request,response}/`, `controllers/api/` (jamais `web`), `mapper/`, `services/`, `services/providers/`. Les enums vont dans `enums/`.
- Flux strict : `Controller` → `Service` (interface) → `ServiceProvider` → `Repository` / `Mapper`. Contrôleur fin, sans `@Entity` ni `Repository`. Jamais le repository d'un autre module. Aucune dépendance circulaire.
- Nommage : `<Entité>Repository`, `<Entité><Action>Request`, `<Entité>Response`, `<Entité>Mapper` (MapStruct `componentModel = "spring"`), `<Entité>Service`, `<Entité>ServiceProvider`, `<Entité>RestController`. Ordre des annotation processors : lombok → lombok-mapstruct-binding → mapstruct-processor.

## API

- Base `/api/v1`, dates ISO-8601 UTC, pagination bornée côté serveur.
- DTO distincts création / modification / réponse, `@Valid`, anti mass-assignment.
- Erreurs via `@RestControllerAdvice` `{timestamp, status, code, message, path, traceId}` avec les codes stables existants. Tout nouveau code est proposé puis consigné.
- OpenAPI complet (`@ApiResponses`).

## Sécurité

- JWT valide ≠ autorisation : `@PreAuthorize` via `SecurityDecisionService`. Fail closed : indisponibilité → 503 `DEPENDENCY_UNAVAILABLE`, refus → 403 `PERMISSION_DENIED`.
- Comptes non ACTIVE bloqués (`ActiveAccountFilter`).
- Jamais de token, `Authorization`, mot de passe ou secret dans les logs ni dans `audit_entry`. IP et user-agent sont des données personnelles à accès restreint, hors logs.
- Opérations sensibles tracées via `AuditService` (SES-016, DIR-014, STO-011, PRE-014). Ajoute les nouvelles actions et clés de métadonnées à la liste blanche de `AuditDataSanitizer`.

## Persistance et transactions

- Flyway à partir de V6, une migration par évolution, jamais de réécriture de V1–V5. `ddl-auto=validate`, `open-in-view=false`.
- UUID en PK, `TIMESTAMPTZ` UTC, `snake_case`, contraintes `NOT NULL` / `UNIQUE` / `CHECK`, index justifiés, aucune FK inter-services. Pas d'EAGER systématique ni de N+1.
- `@Transactional` sur les providers uniquement. Aucun appel réseau (Keycloak, Security, PM, Notification, Object Storage) dans une transaction SQL : (1) persistance courte de l'état `PENDING`, (2) appel externe hors transaction avec timeouts, (3) persistance courte du résultat avec clé d'idempotence. Évite la self-invocation Spring. Retries bornés avec backoff, uniquement sur erreurs transitoires.
- Réutilise `RestClientSupport` (HTTP/1.1) et les conventions Jackson 3 (`tools.jackson.databind.ObjectMapper`, `Boolean` pour les booléens optionnels des réponses externes) et Testcontainers 2.

## Qualité

- Configuration externalisée (local/test/prod), par exemple `aspen.session.history-retention: P90D` sur le modèle de `aspen.audit.retention`. Secrets hors Git, pas de `.env` versionné, `.gitignore` non modifié (DEC-CONF-03).
- Métriques Micrometer `aspen.*` à faible cardinalité.
- Tests : JUnit 5 / Mockito, Testcontainers PostgreSQL, WireMock, Spring Security Test (401/403/503), JaCoCo, Spotless. Les 72 tests existants doivent rester verts.
- Interdits : module `auth`, `jjwt`, `BCrypt`, enum `Role`, Redis/Kafka/RabbitMQ/Kubernetes.

# PROCESSUS PAR INCRÉMENT (un seul à la fois, dans l'ordre I7 → I11)

1. **Plan court** : entités, endpoints, migration, services, dépendances, décisions touchées. Pour chaque choix non trivial, explique le pourquoi et les compromis avant d'écrire du code. Attends mon « go ».
2. **Implémenter et tester.**
3. **`mvn verify` vert obligatoire**, Spotless inclus.
4. **Mettre à jour** `docs/INDEX.md` (matrice, statuts) et `docs/DECISIONS.md` (DEC-IMPL-10+, statuts), puis donner un récapitulatif : fait, écarts, points ouverts, tests ajoutés et total.

# GESTION DES POINTS OUVERTS ET CONDUITE

- N'invente jamais une décision marquée « ouverte ». Isole l'hypothèse derrière une interface remplaçable et consigne-la en PROPOSITION dans DECISIONS.md.
- Les noms d'API, d'entités et de permissions du PRD sont des propositions à valider, pas des éléments existants.
- Pas de refactoring du socle hors périmètre, pas de nouvelle dépendance sans justification, une question ciblée si une information manque, des petits incréments compilables.

Commence par la PHASE 0.

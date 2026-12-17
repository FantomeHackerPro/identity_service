# AGENTS.md — Règles non négociables (ASPEN Identity Service)

À relire avant chaque tâche et chaque incrément.

## 1. Autorité documentaire
- **Fonctionnel / données / API / périmètre (socle I0–I6)** : `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` (sauf §16 remplacé par Architecture).
- **Fonctionnel / données / API / périmètre (nouveaux modules I7–I11)** : `docs/PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md` + ordre validé (`session` → `preferences` → `professional` → `storage` → `directory`).
- **Structure code / packages / nommage** : `docs/DOCUMENTATION_architecture_spring_boot.md`.
- **Sécurité** : PRD + arbitrages d'abord ; `docs/DOCUMENTATION_securite_spring_boot.md` uniquement pour les pratiques génériques (stateless, CSRF off, 401/403 JSON, `@EnableMethodSecurity`, CORS strict, secrets hors Git, zéro secret dans les logs, tests 401/403).
- **Conflit non arbitré ou point ouvert non validé** : ne pas deviner ; consigner dans `docs/DECISIONS.md` et demander validation.

## 2. Périmètre strict des données & interdictions
- **Tables socle (I0–I6, V1–V5)** : `user_identity`, `user_contact`, `account_lifecycle_history`, `account_operation`, `audit_entry`.
- **Tables nouveaux modules (créées uniquement dans leur incrément validé, à partir de V6)** :
  - I7 `session` : `user_session`, `session_event`
  - I8 `preferences` : `user_preferences`, `user_field_visibility`
  - I9 `professional` : `user_professional_profile`, `skill`, `user_skill`, `user_professional_experience`, `certification`, `user_education`, `language`, `user_language`, `user_availability_history`, `user_professional_link`
  - I10 `storage` : `profile_file` (réutilisation de `account_operation` sauf besoin démontré)
  - I11 `directory` : aucune table par défaut (composition via services ; projection uniquement après validation `DEC-DIR-01`)
- **Interdit** : module `auth`, `jjwt`, génération de JWT, refresh tokens, `BCrypt`, `UserDetailsService`, `/api/auth/*`, champ mot de passe, enum `Role` faisant autorité, Redis/Kafka/RabbitMQ/Kubernetes, stockage binaire en PostgreSQL.

## 3. Architecture & Dépendances (`identity_service`)
- Modules : `configs/`, `enums/`, `identity/`, `account/`, `keycloak/`, `audit/`, `session/`, `preferences/`, `professional/`, `storage/`, `directory/`, `integration/{security,project,notification,objectstorage}/`.
- Sous-packages par module (créer uniquement les utiles) : `entities/`, `repository/`, `dtos/{request,response}/`, `controllers/api/` (jamais `web`), `mapper/`, `services/`, `services/providers/`.
- Flux strict : `Controller` → `Service` (interface) → `ServiceProvider` → `Repository` / `Mapper`.
- Un contrôleur est fin et ne manipule jamais de `@Entity` ni de `Repository`.
- Un module n'appelle **jamais** le `Repository` d'un autre module : passer par son interface `Service`. Aucune dépendance circulaire.
- Nommage : `<Entité>Repository`, `<Entité><Action>Request`, `<Entité>Response`, `<Entité>Mapper` (MapStruct `componentModel = "spring"`), `<Entité>Service`, `<Entité>ServiceProvider`, `<Entité>RestController`.

## 4. API, DTO & Sécurité
- Base path `/api/v1` ; dates ISO-8601 UTC ; pagination bornée côté serveur.
- DTO distincts création / modification / réponse ; `@Valid` sur chaque request ; anti mass-assignment (jamais `keycloakUserId`, `status`, `createdAt`, rôles en entrée).
- Erreurs via `@RestControllerAdvice` : `{timestamp, status, code, message, path, traceId}` avec codes PRD §28 ; aucun détail interne exposé.
- Validation JWT Keycloak : signature, `iss`, `aud`, `exp`. JWT valide ≠ autorisation : `@PreAuthorize` via `SecurityDecisionService`. Fail closed si Security Service indisponible (`503`).
- Comptes non `ACTIVE` bloqués sur endpoints protégés (sauf règle explicitement validée pour `/me`).
- Jamais de token, `Authorization`, mot de passe ou secret dans les logs ou `audit_entry`.

## 5. Persistance, Transactions & Résilience
- Email normalisé (`trim` + minuscules) avant contrôle d'unicité.
- Flyway : une migration par évolution ; ne **jamais** réécrire une migration appliquée ; `ddl-auto=validate` ; `open-in-view=false`.
- UUID PK, `TIMESTAMPTZ` UTC, `snake_case`, contraintes `NOT NULL`/`UNIQUE`/`CHECK` (PRD §25). Aucune FK inter-services.
- `@Transactional` sur les providers uniquement. **Aucun appel réseau** (Keycloak, Security, PM) dans une transaction SQL :
  1. Persister l'état initial / `account_operation` (`PENDING`) en transaction courte ;
  2. Exécuter l'appel externe hors transaction avec timeouts explicites ;
  3. Persister le résultat en transaction courte (`idempotency_key`). Éviter la self-invocation Spring.
- Retries bornés avec backoff uniquement sur erreurs transitoires. Éviter `EAGER` systématique, N+1 et relations bidirectionnelles inutiles.

## 6. Qualité, Git & Processus par incrément
- Config externalisée (`local`/`test`/`prod`), secrets hors Git, `.env` non versionné. Actuator protégé + Micrometer.
- Ordre des annotation processors : `lombok` → `lombok-mapstruct-binding` → `mapstruct-processor`.
- Un incrément à la fois (`I0` → `I6` livrés ; `I7` → `I11` dans l'ordre validé) : (1) plan court + attendre « go », (2) implémenter + tester (JUnit 5/Mockito, Testcontainers PostgreSQL, WireMock, Spring Security Test, JaCoCo, Spotless), (3) `mvn verify` vert obligatoire, (4) maj `docs/INDEX.md` et `docs/DECISIONS.md` + récapitulatif.

## 7. Référentiel persistant incrémental (`docs/implementation/`) & Reprise de session
- **Sources incrémentales actives** : `docs/ASPEN_Identity_PRD.pdf` (`DRAFT_FOR_REVIEW`), `docs/Referentiel.xlsx` (`488` exigences, `470` règles, `468` critères, `80` WP), et les `19` fichiers de suivi dans `docs/implementation/`.
- **Protocole obligatoire à chaque nouvelle session** :
  1. Lire `AGENTS.md`.
  2. Lire `docs/implementation/CURRENT_CONTEXT.md`.
  3. Consulter `docs/implementation/IMPLEMENTATION_STATUS.json` et `docs/implementation/OPEN_DECISIONS.md`.
  4. Vérifier les empreintes dans `docs/implementation/SOURCE_MANIFEST.json` et réindexer uniquement les éléments nouveaux ou modifiés.
  5. Charger uniquement le contexte de l'unité de travail (`WP-ID-*`) ciblée sans recharger l'intégralité du PRD PDF.
- **Clôture d'une unité de travail (`WP-ID-*`)** : mettre à jour `TRACEABILITY_MATRIX.csv`, `REQUIREMENTS_REGISTER.json`, `TEST_MATRIX.csv`, `VALIDATION_REPORT.md`, `IMPLEMENTATION_STATUS.json`, `DEVELOPMENT_LOG.md` et `CURRENT_CONTEXT.md`. Ne déclarer `DONE` qu'avec preuves d'exécution réelles.

## 8. Gouvernance IA (`DEV-AI-01..20`) & Préservation du patrimoine (`PRESERVE_VERIFY`)
- **Politique d'évolution** : `PRESERVE_EXTEND` · refactorisation ciblée uniquement (`TARGETED`) · migrations `EXPAND_CONTRACT` à partir de `V10__...` (jamais modifier `V1`–`V9`) · `REUSE_FIRST` · `FAIL_CLOSED`.
- **Règles impératives (`DEV-AI`)** :
  - Inspecter le code existant avant toute implémentation (`DEV-AI-01`) ; réutiliser classes, services, repositories et migrations compatibles sans recréer l'existant (`DEV-AI-02`, `DEV-AI-03`) ; respecter les modules actuels (`DEV-AI-04`).
  - Ne pas modifier `V1`–`V9` (`DEV-AI-05`), ne pas supprimer un endpoint sans stratégie de compatibilité (`DEV-AI-06`), ne pas ajouter de dépendance technique sans justification (`DEV-AI-07`).
  - Ne jamais contourner les contrôles de sécurité pour faire passer un test (`DEV-AI-08`), ne jamais stocker de secrets dans le code/configs (`DEV-AI-09`), ne jamais accéder aux bases d'autres microservices ni inventer leurs contrats (`DEV-AI-10`, `DEV-AI-11`), ne pas concurrencer Keycloak sur les credentials (`DEV-AI-12`).
  - Traiter les paramètres `TBD` et contradictions documentaires comme points ouverts dans `docs/implementation/OPEN_DECISIONS.md` (`DEV-AI-13`, `DEV-AI-14`, `DEV-AI-18`).
  - Tout incrément inclut ses tests unitaires/intégration/non-régression, la mise à jour OpenAPI et la preuve de validation (`DEV-AI-15`, `DEV-AI-16`, `DEV-AI-17`, `DEV-AI-19`, `DEV-AI-20`).

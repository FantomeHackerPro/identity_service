# AGENTS.md — Règles non négociables (ASPEN Identity Service MVP)

À relire avant chaque tâche et chaque incrément.

## 1. Autorité documentaire
- **Fonctionnel / données / API / périmètre** : `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` (sauf §16 remplacé par Architecture).
- **Structure code / packages / nommage** : `docs/DOCUMENTATION_architecture_spring_boot.md`.
- **Sécurité** : PRD + arbitrages d'abord ; `docs/DOCUMENTATION_securite_spring_boot.md` uniquement pour les pratiques génériques (stateless, CSRF off, 401/403 JSON, `@EnableMethodSecurity`, CORS strict, secrets hors Git, zéro secret dans les logs, tests 401/403).
- **Conflit non arbitré ou point §36 non validé** : ne pas deviner ; consigner dans `docs/DECISIONS.md` et demander validation.

## 2. Périmètre strict MVP
- Tables autorisées : `user_identity`, `user_contact`, `account_lifecycle_history`, `account_operation`, `audit_entry` (`user_preferences` uniquement si validé). Aucune table V1.x/V2+.
- **Interdit** : module `auth`, `jjwt`, génération de JWT, refresh tokens, `BCrypt`, `UserDetailsService`, `/api/auth/*`, champ mot de passe, enum `Role` faisant autorité, Redis/Kafka/RabbitMQ/Kubernetes.

## 3. Architecture & Dépendances (`fr.ece.security_service`)
- Modules : `configs/`, `enums/`, `identity/`, `account/`, `keycloak/`, `audit/`, `integration/{security,project}/`.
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
- Un incrément à la fois (`I0` → `I6`) : (1) plan court + attendre « go », (2) implémenter + tester (JUnit 5/Mockito, Testcontainers PostgreSQL, WireMock, Spring Security Test, JaCoCo, Spotless), (3) `mvn verify` vert obligatoire, (4) maj `docs/INDEX.md` et `docs/DECISIONS.md` + récapitulatif.

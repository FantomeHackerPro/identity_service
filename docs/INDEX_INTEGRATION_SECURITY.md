# INDEX D'INTÉGRATION — ASPEN Security Service (Identity Service)

> Livrable de **Phase 0** du prompt `docs/PROMPT_integration_security_service.md`.
> `SERVICE_CIBLE = aspen-identity-service` (dépôt courant).
> Statut : **validé** (2026-12-12) — conflit §4.1 arbitré en **Option A** (`DEC-INT-SEC-01`). **Incréments 1 (socle), 2 (validation JWT locale + `ActorIdResolver`), 3 (décision stricte fail closed + `AuthorizationRequestFactory`/`AuthorizationService`), 4 (observabilité + hygiène des secrets), 5 (points de contrôle métier Identity + matrice self-service) et 6 (tests de contrat/sécurité complets + vérification DoD) livrés** ; voir compte rendu dans le suivi du prompt.
> Indexation réalisée le 2026-12-12.

---

## 0. Sources de vérité et fichiers manquants

| # | Fichier attendu (prompt §1) | Présent | Chemin réel dans le dépôt | Priorité |
|---|---|---|---|---|
| 1 | PRD d'intégration Security | Oui | [PRD_ASPEN_Integration_Security_Service_Identity_Project_Management_v1.0.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/PRD_ASPEN_Integration_Security_Service_Identity_Project_Management_v1.0.md) | 1 — fait foi sur le « quoi » |
| 2 | Architecture Spring Boot | Oui | [DOCUMENTATION_architecture_spring_boot.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/DOCUMENTATION_architecture_spring_boot.md) | 2 — structure du code |
| 3 | Sécurité Spring Boot | Oui | [DOCUMENTATION_securite_spring_boot.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/DOCUMENTATION_securite_spring_boot.md) | 2 — sécurité |
| 4 | Bonnes pratiques | Oui | [Best practices developpment.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/Best%20practices%20developpment.md) | 3 — le « comment » |
| 5 | `AGENTS.md`, `INDEX.md`, `DECISIONS.md` | Oui | [AGENTS.md](file:///d:/ECE/FGP/Aspen/identity-service/AGENTS.md), [INDEX.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/INDEX.md), [DECISIONS.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/DECISIONS.md) | 0 — décisions actées non remises en cause |
| 6 | Contrat OpenAPI `docs.json` du Security Service | **Oui** | [docs/contrats/security-service-openapi.json](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/security-service-openapi.json) | Contrat réel (OpenAPI 3.1.0 « ASPEN Security Service API » v1) |

> **Mise à jour (Incrément 6)** : le contrat OpenAPI réel du Security Service a été fourni (`D:\ECE\FGP\Aspen\security-docs.json`, 81 239 octets) et **versionné** dans `docs/contrats/security-service-openapi.json`. L'exigence `SEC-INT-F-012` (test de contrat) et l'hypothèse `OPEN-10` sont désormais **satisfaites** par `SecurityContractOpenApiTest` (7 tests). Aucune route ni aucun schéma n'a été inventé au-delà du contrat réel.

### Documents complémentaires déjà présents (contexte dépôt)
- [docs/contrats/security-service.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/security-service.md) — contrat client **ACTÉ** (`DEC-OPEN-03`, `DEC-CONF-09`, `DEC-CROSS-01`).
- [docs/contrats/jwt-validation-contract.md](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/jwt-validation-contract.md) — contrat de validation JWT commun aux 3 services.

---

## 1. Carte des exigences → implémentation → test

> Colonne « Implémentation » : fichiers **existants** (à étendre) ou **cibles** (à créer).
> Colonne « État » : `OK` (déjà couvert), `PARTIEL` (à adapter), `À FAIRE` (nouveau), `BLOQUÉ` (dépend d'un arbitrage).
> Le préfixe de package racine est `fr.ece.identity_service` (omis dans les tableaux).

### 1.1 Exigences fonctionnelles (PRD §7)

| ID | Exigence | Implémentation existante | Implémentation cible | Test(s) | État |
|---|---|---|---|---|---|
| **SEC-INT-F-001** | Client REST dédié vers Security, configuré par URL externe | [SecurityDecisionService.java](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/integration/security/services/SecurityDecisionService.java) + [SecurityDecisionServiceProvider.java](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/integration/security/services/providers/SecurityDecisionServiceProvider.java) ; URL `aspen.integrations.security-service.base-url` | Idem (conserver l'interface mockable) | `SecurityDecisionServiceProviderTest` | OK |
| **SEC-INT-F-002** | Transmettre le JWT utilisateur entrant dans `Authorization: Bearer`, sans le modifier ni le journaliser | ❌ **Non transmis** : le provider n'envoie que `subject/permission/resourceId` | `BearerTokenPropagationInterceptor` (`configs/web`) : recopie le bearer courant tel quel, ne le journalise jamais | `IT-013`, `SecurityObservabilityIntegrationTest` (§6 « header `Authorization` transmis à l'identique ») | OK |
| **SEC-INT-F-003** | Validation locale du JWT avant tout appel | [SecurityConfig.java](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/configs/security/SecurityConfig.java) (`NimbusJwtDecoder` + `JwtValidators.createDefaultWithIssuer`) | Idem | `AudienceJwtValidatorTest`, `SecurityFoundationTest` | OK |
| **SEC-INT-F-004** | `actorId` issu d'un claim validé ou d'une correspondance documentée, jamais du frontend | Provider utilise `authentication.getName()` (= `sub`) | `ActorIdResolver` (`integration/security/services`) — défaut `sub`, extension Identity (OPEN-01) | `SubClaimActorIdResolverTest`, `SecurityDecisionServiceProviderTest` | OK (hypothèse `sub`, OPEN-01) |
| **SEC-INT-F-005** | `resourceType/resourceId/scopeType/scopeId` construits depuis les données du service métier | Appelants passent `resourceId` ; portée absente | `AuthorizationRequestFactory` (`integration/security/services`) | `AuthorizationRequestFactoryProviderTest` | OK (portée `PLATFORM` ; `ORGANIZATION`/`PROJECT` non transmis — cf. IT-009) |
| **SEC-INT-F-006** | Seul `200` + `decision == "ALLOW"` (littéral) autorise | Provider teste `Boolean.TRUE` (`allowed`) | Interprétation stricte du littéral `ALLOW` centralisée dans `AuthorizationService` | `AuthorizationServiceProviderTest` | OK |
| **SEC-INT-F-007** | `DENY` → arrêt + `403` (ou `404` si confidentialité) | `ApiException(PERMISSION_DENIED)` via appelants | `AuthorizationService.requirePermission(...)` → `AccessDeniedException` (403 via `GlobalExceptionHandler`) | `AuthorizationServiceProviderTest` | OK (centralisé) |
| **SEC-INT-F-008** | Fail closed : timeout / indispo / réseau / 5xx / vide / invalide | Provider → `ApiException(DEPENDENCY_UNAVAILABLE)` (503) | Idem + JSON invalide / schéma inattendu (`SecurityServiceClient` + `AuthorizationService`) | `AuthorizationServiceProviderTest` | OK |
| **SEC-INT-F-009** | `decisionId` + `correlationId` propagés dans les logs | `correlationId` au niveau HTTP (`X-Correlation-Id`) ; `decisionId` absent du DTO actuel | Log structuré `security.decision` (`decision`, `decisionId`, `reasonCode`, action/ressource/portée, `correlationId`, `actorId` pseudonymisé) dans `AuthorizationServiceProvider` | `SecurityObservabilityIntegrationTest` (`IT-012`, `IT-013`) | OK |
| **SEC-INT-F-010** | `context` minimal, sans donnée sensible superflue | N/A (pas de `context`) | Champ `context` (Map<String,String>) propagé par `AuthorizationRequestFactory` ; aucun appelant n'en transmet à ce stade (minimisation respectée par défaut) | revue + `AuthorizationRequestFactoryProviderTest` | OK |
| **SEC-INT-F-011** | Aucun accès à `security_db` | Aucune datasource Security dans `application*.yaml` | Idem | revue config | OK |
| **SEC-INT-F-012** | Contrat OpenAPI versionné + tests de contrat | Contrat réel versionné : [docs/contrats/security-service-openapi.json](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/security-service-openapi.json) (+ contrat client `docs/contrats/security-service.md`) | Idem | `SecurityContractOpenApiTest` (7 tests) | OK (OPEN-10 levé) |

### 1.2 Exigences non fonctionnelles (PRD §13)

| ID | Exigence | Implémentation existante | Cible | Test(s) | État |
|---|---|---|---|---|---|
| **SEC-INT-NF-001** | Aucun fallback permissif si Security indisponible | Provider fail-closed (503) | Idem (jamais de cache permissif) | `IT-005`, `IT-006`, `IT-011` | OK |
| **SEC-INT-NF-002** | Mesurer p50/p95/p99 des appels | `aspen.security.authorization.checks` (timer avec tags `permission`,`outcome`) | Percentiles `0.5/0.95/0.99` configurés (`management.metrics.distribution.percentiles`) + compteur `aspen.security.authorization.timeouts` | `ObservabilityAndOpenApiIntegrationTest`, `AuthorizationServiceProviderTest` | OK |
| **SEC-INT-NF-003** | Timeouts explicites configurables par environnement | `aspen.integrations.security-service.{connection-timeout,read-timeout}` | Idem + timeouts documentés | `IT-006` | OK |
| **SEC-INT-NF-004** | Aucun token/secret dans code source ou logs | Aucun secret en dur ; `AuditDataSanitizer` masque les tokens | Vérifié sur le chemin Security (refus + erreur technique) : aucun bearer/`Authorization` dans les logs applicatifs | `SecurityObservabilityIntegrationTest` (`IT-013`) | OK |
| **SEC-INT-NF-005** | Client REST encapsulé derrière un service applicatif commun | `SecurityDecisionService` + `SecurityDecisionServiceProvider` | `AuthorizationService` (+ `SecurityServiceClient`), aucun appel HTTP dans un contrôleur | revue + `AuthorizationServiceProviderTest` | OK |
| **SEC-INT-NF-006** | Client mockable + tests d'intégration vs Security réel | Interface mockable ; lot WireMock complet (`IT-001..IT-014`) | Lot contre un Security Service **réel** (profil dédié) — **bloqué** faute d'instance (`DEC-INT-SEC-10`) | `IT-001..IT-014` (WireMock) | PARTIEL |
| **SEC-INT-NF-007** | Contrat OpenAPI versionné, rétrocompatibilité | `docs/contrats/security-service-openapi.json` (contrat réel) + `docs/contrats/security-service.md` versionnés (Git) | Idem | `SecurityContractOpenApiTest` | OK (OPEN-10 levé) |
| **SEC-INT-NF-008** | Logs structurés, `correlationId`, métriques, sans bearer | `CorrelationIdFilter` (MDC `traceId`), logs JSON en `prod` | Ligne structurée `security.decision` (`decisionId`/`reasonCode`/`correlationId`) + métriques sans bearer | `SecurityObservabilityIntegrationTest` (`IT-012`, `IT-013`) | OK |

### 1.3 Tests obligatoires IT-001 → IT-014 (PRD §16)

| ID | Scénario | Attendu | Test cible | État |
|---|---|---|---|---|
| **IT-001** | JWT valide, ALLOW | opération exécutée | `SecurityDecisionFailClosedIntegrationTest` (ALLOW → `200` + en-tête `Authorization` transmis à l'identique) ; `AdminLifecycleAndQueryIntegrationTest` (ALLOW lecture/suspension) | OK |
| **IT-002** | JWT valide, DENY | aucune mutation ; 403 | `SecurityDecisionFailClosedIntegrationTest` (DENY → `403 PERMISSION_DENIED`, statut inchangé, aucun `account_operation`/historique, aucun appel Keycloak) ; `AdminLifecycleAndQueryIntegrationTest` | OK |
| **IT-003** | JWT absent/expiré | 401 ; aucun droit | `SecurityDecisionFailClosedIntegrationTest` (token absent → 401) ; `SecurityFoundationTest` | OK |
| **IT-004** | Audience absente | token rejeté | `AudienceJwtValidatorTest` + cas `aud` manquante ; `SecurityDecisionFailClosedIntegrationTest` (audience erronée → 401) | OK |
| **IT-005** | Security indisponible | fail closed | `SecurityDecisionFailClosedIntegrationTest` (500/503/429 → 503) ; `AuthorizationServiceProviderTest` (client indispo) | OK |
| **IT-006** | Timeout Security | fail closed ; erreur contrôlée | `SecurityServiceClientProvider` (read-timeout) + `AuthorizationServiceProviderTest` | OK |
| **IT-007** | `actorId` incohérent avec le sujet validé | rejet/DENY, jamais ALLOW | `ActorIdResolver` + `SecurityDecisionServiceProviderTest` (fail closed si `sub` absent) | OK (hypothèse `sub`) |
| **IT-008** | `scopeType=PROJECT` + `scopeId` incohérent | DENY / validation rejetée | `AuthorizationRequestFactoryProviderTest` (cohérence de portée) | OK |
| **IT-009** | Accès inter-organisation / inter-projet | refus, aucune fuite | N/A pour Identity : portée `PLATFORM` uniquement (aucune portée ORGANIZATION/PROJECT transmise à Security) ; le filtrage par organisation/projet de l'annuaire est un contrôle métier local (`ProjectMembershipService`) | N/A |
| **IT-010** | Révocation d'un rôle | décision suivante conforme | `AuthorizationServiceProviderTest` (aucun cache : deux appels successifs revérifiés) | OK |
| **IT-011** | Réponse JSON invalide | fail closed | `SecurityDecisionFailClosedIntegrationTest` (JSON invalide, réponse vide, `decision` inconnue → `503 DEPENDENCY_UNAVAILABLE`) | OK |
| **IT-012** | Correlation ID présent | même corrélation dans les deux services | `SecurityObservabilityIntegrationTest` (assertion en-tête sortant `X-Correlation-Id` + `MDC traceId` dans le log `security.decision`) | OK |
| **IT-013** | Logs applicatifs | aucun bearer token ni secret | `SecurityObservabilityIntegrationTest` (chemins `DENY`→403 et `500`→503 ; absence de bearer/`Authorization`/token dans les logs applicatifs) | OK |
| **IT-014** | Opération self-service Identity | conforme à la matrice validée | `SelfServiceMatrixIntegrationTest` (self-service `/me*` sans appel Security ; opération tierce → décision centrale) — OPEN-09 traité (`DEC-INT-SEC-09`) | OK |

Compléments exigés (PRD §16), couverts par `SecurityDecisionFailClosedIntegrationTest` : 400, 401, 403, 404, 429, 5xx, réponse vide, `decision` inconnue, header `Authorization` transmis à l'identique, `DENY` sans mutation (ni statut, ni `account_operation`, ni historique, ni appel Keycloak).

### 1.4 Definition of Done (PRD §16)

| Critère | État actuel | Point de contrôle |
|---|---|---|
| Validation locale du JWT avant tout appel | Oui | `SecurityConfig` (resource server) + `ActorIdResolver` ; vérifié par les IT Security |
| Client HTTP transmet le JWT utilisateur sans le modifier | Oui | `BearerTokenPropagationInterceptor` (`SEC-INT-F-002`) ; vérifié `IT-013` |
| Appels centralisés dans un composant dédié configurable | Oui | `SecurityDecisionService`/Provider + `AuthorizationService`/`SecurityServiceClient` |
| Codes de permission validés au catalogue | Partiel | Centralisés dans `PermissionCode` (`DEC-INT-SEC-02` ACTÉ) ; catalogue réel à confirmer (OPEN-05) |
| DENY + erreurs techniques empêchent l'opération | Oui (fail closed) | Provider + `@PreAuthorize` |
| Tests ALLOW/DENY/400/401/403/404/429/timeout/5xx/audience/portée/JSON invalide | Oui | §1.3 ; `SecurityDecisionFailClosedIntegrationTest`, `SecurityObservabilityIntegrationTest`, `AdminLifecycleAndQueryIntegrationTest` |
| Traces corrélées sans token | Oui | §1.2 NF-008 ; `SecurityObservabilityIntegrationTest` (`IT-012`, `IT-013`) |
| Contrat OpenAPI versionné + vérifié par tests | Oui | `docs/contrats/security-service-openapi.json` versionné + `SecurityContractOpenApiTest` (OPEN-10 levé) |
| Lot de tests contre un Security Service réel (profil dédié) | Bloqué | §6 ; `DEC-INT-SEC-10` — aucune instance/URL fournie |
| Checklist R-ARCH/R-SEC/R-BP cochée ; `INDEX.md`/`DECISIONS.md` à jour | À faire à chaque incrément | §2 |

---

## 2. Checklist des bonnes pratiques extraites (revérifiée à chaque incrément)

### 2.1 Architecture (`DOCUMENTATION_architecture_spring_boot.md`)
- **R-ARCH-01** — Un module = un package autonome (§1) ; transverses dans `configs`/`enums` (§3). → conserver `integration/security`, `enums`, `configs`.
- **R-ARCH-02** — Structure interne standard `entities/repository/dtos{request,response}/controllers/api/mapper/services/services/providers` (§4, §9).
- **R-ARCH-03** — Flux strict `Controller → Service (interface) → ServiceProvider (@Transactional) → Mapper/Repository` (§5, §6) ; le contrôleur ne touche ni `@Entity` ni `Repository` (§10).
- **R-ARCH-04** — Un module n'appelle jamais le `Repository` d'un autre module (§6) ; pas de dépendance circulaire (§10).
- **R-ARCH-05** — Nommage `<Entité>Service`, `<Entité>ServiceProvider`, `<Entité>RestController`, `<Entité>Repository` (§7).
- **R-ARCH-06** — `@Transactional` sur les providers, pas sur les contrôleurs (§6, §10) ; erreurs via `@RestControllerAdvice` dans `configs` (§10).
- **R-ARCH-07** — Ne jamais renvoyer une entité JPA depuis un contrôleur ; valider les DTO request avec `@Valid` (§10).

### 2.2 Sécurité (`DOCUMENTATION_securite_spring_boot.md` — **partie générique uniquement** ; sections `jjwt`/`auth`/`BCrypt`/`UserDetailsService`/`Role` exclues par `AGENTS.md §2` et `DEC-002`)
- **R-SEC-01** — API `STATELESS`, CSRF désactivé (§7.4).
- **R-SEC-02** — `@EnableWebSecurity` + `@EnableMethodSecurity` avec `@PreAuthorize` (§7.4, §8) ; contrôle d'accès **côté serveur**.
- **R-SEC-03** — Réponses JSON normalisées `401` (`AuthenticationEntryPoint`) / `403` (`AccessDeniedHandler`) (§9).
- **R-SEC-04** — Routes publiques listées explicitement + `anyRequest().authenticated()` ; jamais de `permitAll()` global (§7.4, §14).
- **R-SEC-05** — CORS par liste explicite d'origines, jamais `*` avec credentials (§11).
- **R-SEC-06** — Secrets hors Git, externalisés par variable d'environnement, rotatifs (§5, §11).
- **R-SEC-07** — Ne rien de sensible dans un JWT (payload lisible) ; vérifier toujours signature, expiration, émetteur (§2, §11).
- **R-SEC-08** — Journaliser sans jamais écrire les jetons dans les logs (§11).
- **R-SEC-09** — Valider toutes les entrées `@Valid`, ne jamais exposer les entités (§11).
- **R-SEC-10** — Tests d'intégration `401`/`403` obligatoires (§12).

### 2.3 Bonnes pratiques de développement (`Best practices developpment.md`)
- **R-BP-01** — Séparation des responsabilités et organisation par module ; programmation contre interfaces (§1).
- **R-BP-02** — API REST : ressources au pluriel, verbes HTTP corrects, codes cohérents (400/401/403/404/409/422/500), pagination bornée, format d'erreur uniforme, idempotence (§2).
- **R-BP-03** — Validation en bordure + gestion centralisée des exceptions ; **jamais** de détails internes dans les réponses (§3) ; échouer vite.
- **R-BP-04** — Sécurité : standards éprouvés ; moindre privilège vérifié serveur ; JWT courte durée ; secrets hors code ; HTTPS ; OWASP Top 10 ; rate limiting (§4).
- **R-BP-05** — Persistance : migrations versionnées jamais réécrites, transactions courtes au niveau service, pas de N+1, index, contraintes en base (§5).
- **R-BP-06** — Qualité : nommage clair, SOLID/DRY/KISS, injection par constructeur, immutabilité (records), pas de logique métier dans contrôleurs/entités, analyse statique (Spotless), `Optional`, `null` gérés (§6).
- **R-BP-07** — Tests : pyramide, JUnit 5 + Mockito, Testcontainers, tests de contrat, déterministes, un test par bug corrigé (§7).
- **R-BP-08** — Performance/résilience : **timeouts, retries avec backoff et circuit breakers** sur tous les appels externes ; mesure avant optimisation ; stateless (§8).
- **R-BP-09** — Observabilité : logs structurés JSON + corrélation, jamais de donnée sensible, métriques Micrometer (latence, débit, erreurs), Actuator, probes (§9).
- **R-BP-10** — Configuration : externalisée (12 facteurs), profils `local`/`test`/`prod` avec parité, valeurs par défaut sûres, **validation au démarrage (échec rapide)** (§10).
- **R-BP-11** — CI/CD : build, tests, analyse statique, scan ; artefact immuable ; Conventional Commits (§11).
- **R-BP-12** — Documentation : README, ADR (`DECISIONS.md`), OpenAPI à jour, commentaires « pourquoi », runbooks (§12).
- **R-BP-13** — Checklist pré-production : entrées validées, authz par endpoint, aucun secret en Git, timeouts dépendances, logs/métriques/health (§13).

### 2.4 Règles non négociables du prompt (§2) — rappel condensé
- **R-INT-01** — Validation JWT locale **avant** tout appel Security.
- **R-INT-02** — Transmettre le **même** access token utilisateur, tel quel, jamais ID/refresh token.
- **R-INT-03** — Endpoint unique `POST /api/v1/authorization/decisions` (⚠ conflit, §4.1).
- **R-INT-04** — `actorId`/`resourceType`/`resourceId`/`scopeType`/`scopeId` construits côté serveur, jamais depuis le frontend.
- **R-INT-05** — `scopeType ∈ {PLATFORM, ORGANIZATION, PROJECT}` ; `scopeId` obligatoire pour ORGANIZATION/PROJECT, interdit pour PLATFORM ; longueurs max (actorId 128, action 128, resourceType 64, resourceId 128, scopeId 128).
- **R-INT-06** — Ne jamais inventer de champ `clientService` dans le corps (OPEN-02).
- **R-INT-07** — Fail closed strict : seul `200 + ALLOW` (littéral) autorise.
- **R-INT-08** — Aucun token/secret dans logs, traces, exceptions, métriques, audit.
- **R-INT-09** — TLS obligatoire hors local.
- **R-INT-10** — Retries bornés, jamais sur opération non idempotente, jamais pour transformer une indisponibilité en autorisation.

---

## 3. Registre des points ouverts (PRD §17) — hypothèses `[HYPOTHÈSE OPEN-xx]`

> Chaque hypothèse est isolée derrière une propriété de configuration ou une interface. Aucune valeur n'est figée en dur.

| ID | Hypothèse de travail retenue | Isolation (propriété / interface) | À changer quand l'utilisateur tranche |
|---|---|---|---|
| **OPEN-01** | `actorId` = claim `sub` Keycloak par défaut | Interface `ActorIdResolver` (`integration/security/services`) ; point d'extension pour la correspondance Identity (`sub` → `user_identity.id`) | Basculer vers l'identifiant ASPEN (UUID) si la correspondance Identity est retenue |
| **OPEN-02** | Rien dans le corps identifiant l'appelant ; le service appelant est déduit côté Security du JWT (`azp`/audience à confirmer) | Aucun champ `clientService` | Adapter si Security exige un en-tête/claim technique (hors option B) |
| **OPEN-03 / OPEN-04** | Audience attendue dans une propriété dédiée ; test échouant explicitement si l'audience est absente | `aspen.security.jwt.audience` (existant, `KEYCLOAK_AUDIENCE`) — à confronter à l'audience `securityservice` du PRD §10 | Aligner `KEYCLOAK_AUDIENCE` / mapper realm ; préciser si un échange de token est requis |
| **OPEN-05** | Codes de permission centralisés dans **un seul** fichier, marqués « à confirmer avec le catalogue réel » | Classe de constantes `integration/security` + `docs/contrats/security-service.md` | Remplacer par les codes réels du catalogue Security |
| **OPEN-06** | Ne pas implémenter de route Identity↔Security non décrite ; traiter `reasonCode=ACCOUNT_STATUS_UNAVAILABLE` comme un DENY | Traitement dans `AuthorizationService` | Implémenter la route de vérification de statut si elle est spécifiée |
| **OPEN-07** | Timeouts connexion/réponse configurables par environnement ; retries bornés (défaut 0 ou 1, GET-like uniquement) ; **aucun cache des décisions** | `aspen.integrations.security-service.*` + `aspen.operations.retry.*` | Ajuster politique retry/cache après arbitrage performance vs révocation |
| **OPEN-08** | En-tête de corrélation configurable, défaut `X-Correlation-Id` | `CorrelationIdFilter.CORRELATION_ID_HEADER` | Passer à `traceparent` ou autre si standardisé |
| **OPEN-09** | Matrice « self-service vs permission centrale » sous forme de configuration/liste explicite ; par défaut toute opération non exemptée passe par Security | Liste `configs` (à créer) | Figer la liste d'exemptions après validation |
| **OPEN-10** | Test de contrat comparant le client au `docs.json` versionné | `docs/contrats/security-service-openapi.json` (versionné) + `SecurityContractOpenApiTest` (`src/test`) | ✅ **Résolu (Incrément 6)** — contrat réel fourni/versionné, contrat vérifié par tests ; reste à confirmer que le spec versionné correspond au build déployé (remarque PRD). |

---

## 4. Cartographie des conflits et ambiguïtés

### 4.1 ⚠ CONFLIT MAJEUR — Contrat HTTP du Security Service (bloquant Phase 1)

| Élément | PRD d'intégration v1.0 (§6) — priorité 1 « quoi » | Dépôt **ACTÉ** (`DEC-OPEN-03`, `DEC-CONF-09`, `DEC-CROSS-01`) — priorité 0 | Implémentation actuelle |
|---|---|---|---|
| Endpoint | `POST /api/v1/authorization/decisions` | `POST /api/v1/authorize` | `AUTHORIZE_PATH = "/api/v1/authorize"` ([SecurityDecisionServiceProvider.java](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/integration/security/services/providers/SecurityDecisionServiceProvider.java#L30)) |
| Corps requête | `{actorId, action, resourceType, resourceId, scopeType, scopeId, context}` | `{subject, permission, resourceId}` ([AuthorizationDecisionRequest.java](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/integration/security/dtos/request/AuthorizationDecisionRequest.java)) | idem |
| Corps réponse | `{decision:"ALLOW"/"DENY", decisionId, reasonCode, policyVersion, evaluatedAt, correlationId}` | `{allowed:boolean, reason}` ([AuthorizationDecisionResponse.java](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/integration/security/dtos/response/AuthorizationDecisionResponse.java)) | idem |
| Vocabulaire permissions | `identity.profile.update`, `organization.create`… (exemples, PRD §8.1/§9.1) | `USER_CREATE`, `USER_READ`, `SESSION_*`, `PREFERENCES_*`, `DIRECTORY_*`… | codes `UPPER_SNAKE` centralisés dans `PermissionCode` |

**Arbitrage (2026-12-12) — `DEC-INT-SEC-01` ACTÉ en Option A** : le client Identity Service est aligné sur le PRD d'intégration v1.0 §6. Décisions appliquées :
- Endpoint migré vers `POST /api/v1/authorization/decisions`.
- DTO migrés : requête `{actorId, action, resourceType, resourceId, scopeType, scopeId, context}` ; réponse `{decision, decisionId, reasonCode, policyVersion, evaluatedAt, correlationId}`.
- Interprétation stricte : seul le littéral `ALLOW` autorise.
- `DEC-OPEN-03`/`DEC-CONF-09`/`DEC-CROSS-01` amendés via `docs/contrats/security-service.md`.
- Le vocabulaire des codes de permission reste `UPPER_SNAKE` (transmis comme `action`) ; `DEC-INT-SEC-02` reste ouvert (alignement catalogue réel).

### 4.2 Conflit — Emplacement du module (mineur)

| Source | Proposition |
|---|---|
| Prompt §3 | module `security` = package `<racine>.security` |
| `AGENTS.md §3` (priorité 0) + architecture (§1–3) | modules `integration/{security,project,notification,objectstorage}` |

**Décision retenue** : conserver **`integration/security`** (conforme à `AGENTS.md`/architecture, priorité supérieure au prompt).

### 4.3 Ambiguïté — Audience attendue

Le PRD §10 évoque une audience `securityservice` ; `DEC-KCB-01` / `jwt-validation-contract.md` fixent `aspen-security-api`. La propriété existante `aspen.security.jwt.audience` valide l'audience **de l'API Identity** (`aspen-identity-service` en test). À clarifier : l'audience est un paramètre de validation entrante, pas un champ du corps. Voir OPEN-03/04.

### 4.4 Ambiguïté — Format d'erreur API métier

PRD §11 : `DENY` ⇒ `403` (ou `404`). Dépôt : `ErrorCode.PERMISSION_DENIED` (403) déjà en place, `ErrorCode.DEPENDENCY_UNAVAILABLE` (503). **Cohérent** — aucune action. La règle `404` de confidentialité reste optionnelle (à n'activer que si une règle métier l'impose).

### 4.5 Contrainte documentaire — `docs.json` (contrat OpenAPI réel)

**Résolu (Incrément 6)** : le contrat réel a été fourni et versionné dans `docs/contrats/security-service-openapi.json`. `SEC-INT-F-012` et `OPEN-10` sont désormais réalisés par `SecurityContractOpenApiTest`. Aucune route hors contrat réel/PRD §6 n'a été implémentée.

---

## 5. Application proposée (structure cible, sous réserve d'arbitrage §4.1)

| Élément (prompt §3 / PRD §14) | Emplacement retenu (conforme `AGENTS.md`/architecture) |
|---|---|
| Consommation de Security Service | package `integration/security` (**pas** `<racine>.security`) |
| `SecurityServiceClient` (HTTP, `RestClient`) | `integration/security/services` + `services/providers` (`SecurityServiceClientProvider`) |
| `AuthorizationRequestFactory` | `integration/security/services` + `providers` (`AuthorizationRequestFactoryProvider`) |
| `AuthorizationService` (`requirePermission(...)`) | `integration/security/services` + `providers` (centralise ALLOW/DENY + erreurs) |
| DTO `AuthorizationDecisionRequest` / `Response` | `integration/security/dtos/request` et `dtos/response` (alignés sur le PRD §6) |
| Exceptions + mapping (`DENY` → `AccessDeniedException` ; indispo → `ApiException(503)`) | `configs/exception` (`ApiException`/`ErrorCode` + `GlobalExceptionHandler` existants) |
| `SecurityClientConfiguration` (URL, timeouts, TLS, sérialisation, propagation `correlationId`) | `configs` (propriétés existantes `AspenIntegrationsProperties.securityService`) |
| `ActorIdResolver` (OPEN-01) | `integration/security/services` |
| Enums `Decision`, `ScopeType`, `ReasonCode` | package `enums` |
| Constantes de codes de permission | `integration/security/PermissionCode` (**un seul endroit**) + `docs/contrats/security-service.md` |

---

## 6. Prochaine étape

Un incrément à la fois, dans l'ordre du prompt §5 :
1. **Incrément 1 — Socle** ✅ **LIVRÉ** (enums, DTO request/response avec validation, `SecurityClientConfiguration`, `SecurityServiceClient` + provider, propagation JWT utilisateur et `correlationId`).
2. **Incrément 2 — Validation JWT locale** ✅ **LIVRÉ** (resource server : signature, issuer, `exp`/`nbf`, audience ; rejet des tokens expirés/mal signés/mauvais issuer/mauvaise audience/audience absente ; `ActorIdResolver`).
3. **Incrément 3 — Décision stricte fail closed** ✅ **LIVRÉ** (`AuthorizationRequestFactory`, `AuthorizationService.requirePermission(...)`, interprétation stricte `ALLOW`, mapping des erreurs §11 via `ApiException`/`GlobalExceptionHandler` existants, `DENY` → 403).
4. **Incrément 4 — Observabilité + hygiène des secrets** ✅ **LIVRÉ** (log structuré `security.decision` avec `decisionId`/`reasonCode`/`correlationId` et `actorId` pseudonymisé SHA-256, percentiles p50/p95/p99 sur `aspen.security.authorization.checks`, compteur `aspen.security.authorization.timeouts`, vérification IT d'absence de fuite de bearer).
5. **Incrément 5 — Points de contrôle métier Identity (PRD §8)** ✅ **LIVRÉ** (centralisation des 71 codes de permission dans `PermissionCode` + SpEL `T(...).CODE` sur tous les `@PreAuthorize` et usages Java ; registre `SelfServiceEndpoints` + `IT-014` `SelfServiceMatrixIntegrationTest` ; `IT-010` non-cache ; `DEC-INT-SEC-02` ACTÉ, `DEC-INT-SEC-09` ACTÉ).
6. **Incrément 6 — Tests de contrat et de sécurité complets + vérification DoD** ✅ **LIVRÉ** (`SecurityDecisionFailClosedIntegrationTest` : matrice fail-closed endpoint-level — ALLOW, DENY sans mutation, JSON invalide/réponse vide/décision inconnue, 400/401/403/404, 429/5xx, token absent/audience erronée ; `IT-010` non-cache ; `SecurityContractOpenApiTest` : 7 tests de contrat DTO/enums ↔ `docs/contrats/security-service-openapi.json` ; vérification finale de la DoD §7).

> **Incréments 1–6 validés** (`mvn verify` vert, **147 tests**). Intégration Security Service terminée. `OPEN-10` levé (contrat OpenAPI réel versionné + test de contrat). Points bloqués restants (à lever en recette) : `DEC-INT-SEC-04` (valeur littérale de l'audience), `DEC-INT-SEC-10` (lot contre un Security Service réel), `OPEN-05` (catalogue réel des codes de permission non énuméré dans le contrat).

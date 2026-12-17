# Décisions Ouvertes & Contradictions Documentaires — ASPEN Identity Service

> Conformément au Master Development Prompt (§4, §19) et `AGENTS.md §1`, aucune contradiction entre sources normatives ou proposition `DRAFT_FOR_REVIEW` bloquante n'est tranchée arbitrairement.

---

## 1. Contradictions entre référentiel incrémental (`DRAFT_FOR_REVIEW`) et décisions/contrats existants (`ACTÉ`)

| ID | Sujet | Source A (Dépôt actuel / Acté) | Source B (`ASPEN_Identity_PRD.pdf` — `DRAFT_FOR_REVIEW`) | Impact | Arbitrage demandé |
|---|---|---|---|---|---|
| `OPEN-DEC-01` | **Code HTTP si clé inconnue et JWKS indisponible** | [`jwt-validation-contract.md` §6](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/jwt-validation-contract.md#L65), `KCB-012`, [`SecurityConfig.java#L136`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/configs/security/SecurityConfig.java#L136) : **HTTP `401`** (`BadJwtException`) | `ASP-ID-INC-03-007` & `CA-ID-INC-03-009` : **HTTP `503`** (« Clé inconnue et JWKS indispensable indisponible \| HTTP 503 ») | `INC-01` (`WP-ID-004`) | Confirmer si JWKS indisponible doit renvoyer `503 DEPENDENCY_UNAVAILABLE` (modifiant `jwt-validation-contract.md` + `SecurityFoundationTest`) ou rester `401`. |
| `OPEN-DEC-02` | **Claim `permissions` dans les JWT Keycloak** | [`DECISIONS.md` `DEC-KCB-08`](file:///d:/ECE/FGP/Aspen/identity-service/docs/DECISIONS.md#L180) (`ACTÉ` 2026-12-12) + [`InternalPermissionsRestController.java`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/account/controllers/api/InternalPermissionsRestController.java) : Identity publie `permissions` comme attribut Keycloak → claim JWT pour Security Service | `ASP-ID-INC-03-011` / `RG-ID-INC-03-011` / `CA-ID-INC-03-012` : « Supprimer progressivement la dépendance aux permissions métier dynamiques contenues dans les jetons » | `INC-01` (`WP-ID-005`) | Clarifier si `POST /api/v1/internal/permissions` est maintenu pour Security Service pendant la transition ou planifié pour dépréciation (`EXPAND_CONTRACT`). |
| `OPEN-DEC-03` | **Format d'erreur JSON (`ApiErrorResponse` vs RFC 9457)** | `AGENTS.md §4` & `PRD_MVP §28` & [`GlobalExceptionHandler.java`](file:///d:/ECE/FGP/Aspen/identity-service/src/main/java/fr/ece/identity_service/configs/exception/GlobalExceptionHandler.java) : `{timestamp, status, code, message, path, traceId}` | `ASPEN_Identity_PRD.pdf` §11 (p. 35–36) & `ASP-ID-INC-18-019` : évolution progressive vers RFC 9457 (`type, title, status, detail, instance, code, traceId`) | `INC-06` (`WP-ID-060`) | Valider l'ajout de champs RFC 9457 tout en conservant `timestamp`, `code`, `message`, `path`, `traceId` pour compatibilité ascendante. |
| `OPEN-DEC-04` | **Statut des fichiers `docs/` modifiés/supprimés localement** | `git status` : `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` contient désormais le Master Prompt ; 8 anciens PRD/prompts sont marqués `deleted` ; `docs/prd/` est absent | Prompt §3 cite `docs/prd/` (`01_PRD/`, ..., `08_Governance/`) | Gouvernance documentaire | Confirmer que `ASPEN_Identity_PRD.pdf` + `Referentiel.xlsx` remplacent les anciens PRD supprimés dans `docs/` et décider si ces suppressions doivent être commitées. |

---

## 2. Points ouverts déjà consignés dans `docs/DECISIONS.md` à solder

| Référence `DECISIONS.md` | Sujet | Bloque quel incrément |
|---|---|---|
| `DEC-INT-SEC-04` / `DEC-KCB-01` | Valeur littérale finale de `KEYCLOAK_AUDIENCE` par environnement (`aspen-identity-api` vs `aspen-identity-service`) | `INC-01` (`WP-ID-005`), Recette |
| `DEC-INT-SEC-02` / `OPEN-05` | Alignement final des 31 codes `PermissionCode` (`UPPER_SNAKE`) sur le catalogue réel du Security Service | `INC-01` (`WP-ID-007`), Recette |
| `DEC-INT-SEC-10` | Exécution du lot de tests contre une instance **Security Service réelle** (aucune URL/instance fournie) | `INC-01` / `INC-07` (`WP-ID-067`) |
| `DEC-KCB-03` / `KCB-007` | Configuration effective du realm Keycloak (`aspen-identity-admin` avec `manage-users` seul, PKCE S256, `access-token-lifespan`, rotation) | `INC-01` (`WP-ID-002`) |
| `POC-AD-ADV-01..12` | Validation expérimentale sur Keycloak réel (`auth_time`, `acr`, `amr`, Step-Up, Account Console, First Broker Login Flow Google, WebAuthn) | `INC-04` (`WP-ID-034..047`) |
| `ASP-ID-INC-01-001` | Suppression du profil par défaut `local` dans `application.yaml` (impact sur `mvnw spring-boot:run` local) | `INC-01` (`WP-ID-003`) |
| `INC-04` / `INC-05` Nouvelles tables | Validation des 4+1 tables candidates (`identity_account_recovery_requests`, `identity_account_recovery_reviews`, `identity_authentication_factors`, `identity_federated_identities`, `identity_sensitive_operations`) | `INC-04` / `INC-05` (avant création de `V10+`) |

---

## 3. Arbitrages tranchés par le commanditaire (`2026-12-16`)

| ID | Décision retenue | Justification | Impact |
|---|---|---|---|
| `OPEN-DEC-01` | **HTTP `401 AUTHENTICATION_REQUIRED`** lorsque la clé (`kid`) est inconnue et que le JWKS indispensable est indisponible. | Préservation du contrat `ACTÉ` [`jwt-validation-contract.md` §6](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/jwt-validation-contract.md#L65) + `KCB-012` face à une proposition `DRAFT_FOR_REVIEW`. Aucune régression. | `WP-ID-004` : conserver le comportement actuel ; `ASP-ID-INC-03-007` reste documenté comme **écart assumé** vs PRD. |
| `OPEN-DEC-02` | **Conserver (`PRESERVE`)** `POST /api/v1/internal/permissions` et le claim `permissions` (`DEC-KCB-08`). | Préserve `DEC-KCB-08` `ACTÉ` et le fonctionnement du Security Service ; `ASP-ID-INC-03-011` (dépréciation) n'est pas retenu à ce stade. | `WP-ID-005` : aucune dépréciation ; `ASP-ID-INC-03-011` reste **écart assumé**. |

---

## 4. Hypothèses `[À VALIDER]` consignées lors des implémentations

> Le PRD (`ASPEN_Identity_PRD.pdf`) ne fixe le `username` qu'au niveau fonctionnel (`ASP-ID-INC-07-003..006`, `RG-ID-INC-07-003..005`, `CA-ID-INC-07-002..005`) : il ne spécifie ni le jeu de caractères, ni la longueur, ni la liste des noms réservés. Les valeurs retenues sont **configurables** et à confirmer.

| ID | Sujet | Valeur retenue (hypothèse) | Emplacement configurable | Impact |
|---|---|---|---|---|
| `OPEN-DEC-05` | **Règles concrètes de `username`** | Format `^[a-z0-9][a-z0-9._-]{2,63}$` (minuscules, `[a-z0-9._-]`, longueur `3..64`, démarrage alphanumérique) ; liste de 24 noms réservés (`admin`, `root`, `system`, `support`, `aspen`, `keycloak`, ...) ; `maxCollisionAttempts = 5`. | `aspen.identity.username.{pattern,min-length,max-length,reserved,max-collision-attempts}` (`AspenUsernameProperties`, `application.yaml`) | `WP-ID-015` / `WP-ID-016` : format et liste réservés **à valider** par le commanditaire ; modification possible sans changement de code ni migration. |
| `OPEN-DEC-06` | **Portée de la validité `12h` du lien d'activation + statut HTTP de ré-invitation** | (a) `12h` appliqué via le paramètre `lifespan=43200s` de `PUT /admin/realms/{realm}/users/{id}/execute-actions-email` (par appel) plutôt que via `actionTokenGeneratedByUserLifespan` du realm Keycloak. (b) `POST /api/v1/identities` renvoie `201 Created` (avec `operationId`) sur le chemin de ré-invitation d'une identité `PENDING_VERIFICATION` (au lieu de `409 EMAIL_ALREADY_EXISTS`) ; le renvoi explicite disponible via `POST /api/v1/identities/{id}/activation/resend` renvoie `200 OK`. | `aspen.identity.account.activation-link-validity` (`AspenAccountProperties`) ; `AccountOperationServiceProvider.createIdentityAndLinkKeycloak` | `WP-ID-018` : confirmer (a) que la durée doit rester pilotée par appel côté Identity et non par le realm Keycloak, et (b) si le chemin de ré-invitation doit renvoyer `200`/`409` plutôt que `201` pour rester aligné sur le contrat REST (impact possible `PRD_MVP §28`). |
| `OPEN-DEC-07` | **Répercussion des révocations et restrictions de sécurité dans la décision (`ASP-ID-INC-04-008`)** | **Préparation design uniquement** (`WP-ID-006`) : le champ `AuthorizationDecisionRequest.context` peut transporter un futur signal de révocation, mais Identity ne dérive ni ne transmet aucun signal de révocation (aucune capacité de révocation fournie par le Security Service ; ne pas inventer son contrat — `DEV-AI-11`). | `AuthorizationDecisionRequest.context` (`DecisionContextFactory`) | `LOT-ID-04` : confirmer (a) si Identity doit dériver des indices de révocation (ex. `auth_time` ancien) et/ou (b) si le Security Service exposera un contrat de révocation dédié. Reste `PARTIALLY_IMPLEMENTED` (`ASP-ID-INC-04-008`). |
| `OPEN-DEC-08` | **Prise en charge des challenges de réauthentification et Step-Up (`ASP-ID-INC-04-009`)** | **Préparation design uniquement** (`WP-ID-006`) : la chaîne centralisée (`SecurityDecisionService` → `AuthorizationService` → `AuthorizationDecisionRequest.context`) est prête à transporter un contexte de challenge (`authTime`/`amr`), mais l'émission et la consommation des challenges Step-Up ne sont pas implémentées (relève de `INC-04`, `WP-ID-035..037`). | `AuthorizationDecisionRequest.context` (`DecisionContextFactory`) ; arbitrages `POC-AD-ADV-01..12` | `LOT-ID-04` : valider le format du challenge (claims attendus, `acr`/`amr`, durée) avant implémentation en `INC-04`. Reste `PARTIALLY_IMPLEMENTED` (`ASP-ID-INC-04-009`). |
| `OPEN-DEC-09` | **Escalade formelle des divergences de sécurité vers le Security Service (`ASP-ID-INC-11-009`, `CA-ID-INC-11-005`)** | **Statut local seulement** (`LOT-ID-11` phase 1/2) : une divergence de lien `keycloakUser` cassé est classée `ESCALATED` + politique `ESCALATE_SECURITY`, auditée (`RECONCILIATION_RUN`) et mesurée — mais **aucun appel sortant** vers le Security Service n'existe : le contrat d'escalade n'est pas défini côté Security et ne doit pas être inventé (`DEV-AI-11`). | `ReconciliationServiceProvider.linkDivergence` ; statut `ESCALATED` (`reconciliation-v1.0` §2) | `LOT-ID-11` phase 3 : confirmer si le Security Service expose (ou exposera) un endpoint/événement d'escalade (ex. alerte ops, restriction de compte) ; en attendant `CA-ID-INC-11-005` reste `PARTIALLY_IMPLEMENTED`. |

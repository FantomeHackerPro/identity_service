# Guide de Test Complet sur Swagger UI — ASPEN Identity Service

Ce guide décrit **le scénario de bout en bout** pour tester l'ensemble des **80 endpoints REST** (`/api/v1`, socle `I0–I6` + `I7 session` + `I8 preferences` + `I9 professional` + `I10 storage` + `I11 directory`) dans Swagger UI (`http://localhost:8080/swagger-ui.html`), avec les prérequis, payloads exacts et résultats attendus à chaque étape.

---

## 0. Préparation de l'environnement Swagger

### 0.1 Démarrer les services nécessaires
1. S'assurer que `.env` est configuré à partir de [`.env.example`](../.env.example) et démarrer PostgreSQL :
   ```powershell
   docker compose --env-file .env up -d postgres
   ```
2. Avoir un **Keycloak** joignable sur `KEYCLOAK_BASE_URL` (avec un client admin `client_credentials` et le realm configuré), un **Security Service** (ou mock HTTP sur `SECURITY_SERVICE_URL`) répondant à `POST /api/v1/authorize`, et un **PM Service** (ou mock HTTP sur `PROJECT_SERVICE_URL`) répondant à `POST /api/v1/memberships/verify` pour les filtres contextuels `I11`.
3. Démarrer Identity Service sous le profil `local` (Swagger UI public uniquement en `local`) :
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
4. Ouvrir Swagger UI : **`http://localhost:8080/swagger-ui.html`**.

### 0.2 Jeu de jetons JWT nécessaires
Préparer deux jetons RS256 émis par Keycloak (avec `iss = KEYCLOAK_ISSUER_URI` et `aud` incluant `KEYCLOAK_AUDIENCE` si renseigné ; pour les tests de session courante, inclure aussi le claim `sid`) :
- **Jeton A (`JWT_ADMIN`)** : jeton d'un administrateur autorisé par Security Service (`USER_CREATE`, `USER_READ`, `USER_LIST`, `USER_SUSPEND`, `USER_ENABLE`, `USER_DISABLE`, `USER_DELETE`, `ACCOUNT_OPERATION_READ`, `ACCOUNT_OPERATION_RETRY`, `SESSION_READ_USER`, `SESSION_HISTORY_READ_USER`, `SESSION_REVOKE_USER`, `SESSION_REVOKE_ALL_USER`, `PREFERENCES_READ_USER`, `CERTIFICATION_VERIFY`, `STORAGE_READ_USER`, `STORAGE_DELETE_USER`, `DIRECTORY_SEARCH`, `DIRECTORY_READ`, `DIRECTORY_SEARCH_BY_EMAIL`, `DIRECTORY_ADMIN_SEARCH`).
- **Jeton B (`JWT_USER`)** : jeton de l'utilisateur créé dans le scénario (obtenu auprès de Keycloak après création/activation ; son claim `sub` correspond au `keycloakUserId` du compte, et Security Service lui accorde `SESSION_READ_OWN`, `SESSION_HISTORY_READ_OWN`, `SESSION_REVOKE_OWN`, `PREFERENCES_READ_OWN`, `PREFERENCES_WRITE_OWN`, `PROFESSIONAL_READ_OWN`, `PROFESSIONAL_WRITE_OWN`, `STORAGE_READ_OWN`, `STORAGE_WRITE_OWN`, `STORAGE_DELETE_OWN`, `DIRECTORY_SEARCH`, `DIRECTORY_READ`).

> **Comment basculer de jeton dans Swagger UI** : cliquer sur le bouton **Authorize** (`bearerAuth`), coller le JWT brut *(sans le préfixe `Bearer `)* puis valider.

### 0.3 Rappel : comment obtenir un JWT auprès de Keycloak pour un utilisateur `ACTIVE`
Identity Service ne possède pas de route `/login` : l'utilisateur déjà enregistré doit d'abord obtenir son jeton auprès de Keycloak (OIDC), puis le présenter à Identity Service :

```bash
curl -X POST "${KEYCLOAK_BASE_URL}/realms/${KEYCLOAK_REALM}/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=<votre-client-oidc>" \
  -d "username=alice.martin@aspen.example" \
  -d "password=<mot-de-passe-keycloak>"
```

Le champ `access_token` retourné est validé à chaque requête par Identity Service (signature JWKS, `iss`, `aud`, `exp`), suivi de la vérification en base que l'identité associée au claim `sub` est bien en statut `ACTIVE` (`ActiveAccountFilter` / `UserIdentityServiceProvider`). Pour le détail complet du flux de sécurité, voir [DOCUMENTATION_MICROSERVICE.md §2.4](DOCUMENTATION_MICROSERVICE.md).

---

## Phase 1 — Santé, Sécurité de base & Création d'identité

### Scénario 1.0 — Vérification sans authentification (`401`)
- **Action** : S'assurer qu'aucun jeton n'est configuré dans **Authorize** et appeler `GET /api/v1/identities/me` (ou via curl `GET http://localhost:8080/actuator/metrics`).
- **Résultat attendu** :
  - **Code HTTP** : `401 Unauthorized`
  - **JSON** :
    ```json
    {
      "timestamp": "...",
      "status": 401,
      "code": "AUTHENTICATION_REQUIRED",
      "message": "Authentication is required",
      "path": "/api/v1/identities/me",
      "traceId": "..."
    }
    ```
- **Santé publique** : `GET /actuator/health` retourne `200 OK` avec `{"status":"UP"}` (sans détails `components`).

### Scénario 1.1 — Création nominale d'une identité (`POST /api/v1/identities`)
- **Authentification** : `JWT_ADMIN`
- **En-tête optionnel** : `Idempotency-Key: test-create-001`
- **Body** :
  ```json
  {
    "email": "  Alice.Martin@Aspen.Example  ",
    "firstName": "Alice",
    "lastName": "Martin",
    "phoneNumber": "+33 6 12 34 56 78",
    "accountType": "STANDARD"
  }
  ```
- **Résultat attendu** :
  - **Code HTTP** : `201 Created`
  - **JSON** :
    - `id` : UUID ASPEN généré *(noter cette valeur comme `{identityId}` pour les étapes suivantes)*
    - `email` : `"alice.martin@aspen.example"` *(normalisé en minuscules sans espaces)*
    - `emailVerified` : `false`
    - `status` : `"PENDING_VERIFICATION"`
    - `accountType` : `"STANDARD"`
    - `operationId` : UUID non nul de l'`AccountOperation`
    - **Sécurité** : aucun champ `keycloakUserId`, `deletedAt` ou mot de passe n'apparaît.
  - **Effet externe** : un compte Keycloak est créé avec l'attribut `aspenIdentityId = {identityId}` et l'action requise `VERIFY_EMAIL`.

### Scénario 1.2 — Rejeu idempotent (`POST /api/v1/identities`)
- **Action** : Relancer exactement la même requête avec `Idempotency-Key: test-create-001` et le **même body**.
- **Résultat attendu** :
  - **Code HTTP** : `201 Created`
  - **JSON** : exactement le **même `id`** et le **même `operationId`**, sans création de doublon en base ni dans Keycloak.

### Scénario 1.3 — Conflits d'idempotence, doublon email & validation (`409` / `400`)
1. **Même `Idempotency-Key: test-create-001` avec un email différent** → **`409 Conflict`**, `code: "INVALID_STATE_TRANSITION"`.
2. **Nouvelle `Idempotency-Key: test-create-002` avec le même email `alice.martin@aspen.example`** → **`409 Conflict`**, `code: "EMAIL_ALREADY_EXISTS"`.
3. **Email invalide (`"not-an-email"`) ou `firstName` vide (`""`)** → **`400 Bad Request`**, `code: "VALIDATION_ERROR"`.

### Scénario 1.4 — Blocage d'un compte non `ACTIVE` (`403`)
- **Authentification** : `JWT_USER` *(si l'utilisateur possède déjà un JWT Keycloak avant activation ASPEN)*
- **Action** : Appeler `GET /api/v1/identities/me`.
- **Résultat attendu** :
  - **Code HTTP** : `403 Forbidden`
  - **JSON** : `code: "PERMISSION_DENIED"` (`Account is not active`).

---

## Phase 2 — Vérification email & Activation du compte

### Scénario 2.1 — Email non vérifié dans Keycloak (`409`)
- **Authentification** : `JWT_ADMIN`
- **Action** : `POST /api/v1/identities/{identityId}/email-verification/confirmation` *(sans avoir validé l'email dans Keycloak)*.
- **Résultat attendu** :
  - **Code HTTP** : `409 Conflict`
  - **JSON** : `code: "INVALID_STATE_TRANSITION"`, `message: "Email is not verified in Keycloak yet"`.

### Scénario 2.2 — Confirmation après vérification Keycloak (`200`)
- **Prérequis** : Passer `emailVerified = true` sur l'utilisateur dans la console Keycloak (ou via le lien mail Keycloak).
- **Authentification** : `JWT_ADMIN`
- **Action** : `POST /api/v1/identities/{identityId}/email-verification/confirmation`
- **Résultat attendu** :
  - **Code HTTP** : `200 OK`
  - **JSON** : `status: "ACTIVE"`, `emailVerified: true`.
  - **Rejeu** : rappeler l'endpoint une seconde fois retourne `200 OK` de manière idempotente.

### Scénario 2.3 — Renvoi du lien d'activation (`POST /api/v1/identities/{identityId}/activation/resend`)
- **Prérequis** : identité encore `PENDING_VERIFICATION` et liée à Keycloak *(à exécuter avant le Scénario 2.2, ou sur une nouvelle identité)*.
- **Authentification** : `JWT_ADMIN`
- **Action** : `POST /api/v1/identities/{identityId}/activation/resend`
- **Résultat attendu** :
  - **Code HTTP** : `200 OK`
  - **JSON** : `status: "PENDING_VERIFICATION"` — Keycloak renvoie le lien d'activation combiné (`VERIFY_EMAIL` + `UPDATE_PASSWORD`, validité `12h`).
  - **Anti-abus** : un second appel immédiat (avant `aspen.account.activation-resend-cooldown`, défaut `5 min`) retourne `429 Too Many Requests` (`RATE_LIMIT_EXCEEDED`).
  - **État invalide** : appelé sur une identité non `PENDING_VERIFICATION` (ex. `ACTIVE`), retourne `409 Conflict` (`INVALID_STATE_TRANSITION`).

---

## Phase 3 — Consultation, modification `/me` & Coordonnées complémentaires

> **Basculer sur `JWT_USER`** dans Swagger UI (**Authorize**).

### Scénario 3.1 — Consulter son profil (`GET /api/v1/identities/me`)
- **Action** : `GET /api/v1/identities/me`
- **Résultat attendu** : **`200 OK`** avec le profil complet d'Alice (`status: "ACTIVE"`, `email: "alice.martin@aspen.example"`).

### Scénario 3.2 — Modifier son profil (`PATCH /api/v1/identities/me`)
- **Body** :
  ```json
  {
    "firstName": "Alice-Claire",
    "lastName": "Martin-Dupont",
    "phoneNumber": "+33 6 99 88 77 66"
  }
  ```
- **Résultat attendu** : **`200 OK`** avec `firstName: "Alice-Claire"`, `lastName: "Martin-Dupont"`, `phoneNumber: "+33 6 99 88 77 66"` (`updatedAt` actualisé).
- **Test négatif (anti mass-assignment / validation)** : envoyer `{"firstName": "   "}` retourne **`400 Bad Request`** (`VALIDATION_ERROR`). Envoyer un champ non autorisé comme `"status": "DISABLED"` est ignoré et ne modifie jamais le statut.

### Scénario 3.3 — Ajouter une coordonnée complémentaire (`POST /api/v1/identities/me/contacts`)
- **Body** :
  ```json
  {
    "contactType": "ALTERNATE_EMAIL",
    "contactValue": "Alice.Backup@Aspen.Example",
    "primary": true
  }
  ```
- **Résultat attendu** :
  - **Code HTTP** : **`201 Created`**
  - **JSON** : `id` (`{contactId}`), `contactType: "ALTERNATE_EMAIL"`, `contactValue: "alice.backup@aspen.example"` (normalisé), `primary: true`.
- **Tests négatifs** :
  - Relancer le même POST → **`409 Conflict`** (`INVALID_STATE_TRANSITION`, doublon).
  - Envoyer `contactType: "PHONE"` avec `contactValue: "abc"` → **`400 Bad Request`** (`VALIDATION_ERROR`).

### Scénario 3.4 — Lister ses coordonnées (`GET /api/v1/identities/me/contacts`)
- **Action** : `GET /api/v1/identities/me/contacts`
- **Résultat attendu** : **`200 OK`** contenant le tableau avec la coordonnée créée.

### Scénario 3.5 — Supprimer une coordonnée (`DELETE /api/v1/identities/me/contacts/{contactId}`)
- **Action** : `DELETE /api/v1/identities/me/contacts/{contactId}`
- **Résultat attendu** : **`204 No Content`** (corps vide).
- **Test négatif** : rappeler avec le même `{contactId}` → **`404 Not Found`** (`code: "RESOURCE_NOT_FOUND"`).

---

## Phase 4 — Changement d'email séparé (`/me/email`)

> **Rester connecté avec `JWT_USER`**.

### Scénario 4.1 — Initier le changement d'email (`PATCH /api/v1/identities/me/email`)
- **Body** :
  ```json
  {
    "newEmail": "alice.new@aspen.example"
  }
  ```
- **Résultat attendu** :
  - **Code HTTP** : **`200 OK`**
  - **JSON** : `email` **reste** `"alice.martin@aspen.example"`, `pendingEmail` devient `"alice.new@aspen.example"`, `operationId` non nul.
- **Test négatif** : envoyer l'email actif actuel `"alice.martin@aspen.example"` → **`409 Conflict`** (`INVALID_STATE_TRANSITION`).

### Scénario 4.2 — Confirmer avant vérification Keycloak (`409`)
- **Action** : `POST /api/v1/identities/me/email/confirmation` *(sans avoir vérifié la nouvelle adresse dans Keycloak)*.
- **Résultat attendu** : **`409 Conflict`** (`INVALID_STATE_TRANSITION`, `New email is not verified in Keycloak yet`).

### Scénario 4.3 — Confirmer après vérification Keycloak (`200`)
- **Prérequis** : Dans Keycloak, vérifier l'email mis à jour (`email = alice.new@aspen.example`, `emailVerified = true`).
- **Action** : `POST /api/v1/identities/me/email/confirmation`
- **Résultat attendu** : **`200 OK`** avec `email: "alice.new@aspen.example"`, `pendingEmail: null`, `emailVerified: true` et un `operationId`.

---

## Phase 5 — Consultation & Recherche administrative

> **Basculer sur `JWT_ADMIN`** dans Swagger UI (**Authorize**).

### Scénario 5.1 — Consulter une identité tierce (`GET /api/v1/identities/{id}`)
- **Action** : `GET /api/v1/identities/{identityId}`
- **Résultat attendu** : **`200 OK`** avec les données d'Alice.
- **Test négatif** : UUID aléatoire inexistant → **`404 Not Found`** (`IDENTITY_NOT_FOUND`).

### Scénario 5.2 — Lister et filtrer les identités (`GET /api/v1/admin/identities`)
- **Paramètres** : `status=ACTIVE`, `accountType=STANDARD`, `email=alice`, `page=0`, `size=20`, `sort=createdAt,desc`
- **Résultat attendu** :
  - **Code HTTP** : **`200 OK`**
  - **JSON** : enveloppe `PageResponse` (`content`, `page: 0`, `size: 20`, `totalElements >= 1`, `totalPages >= 1`).
- **Tests limites** :
  - `size=500` → la réponse est automatiquement bornée côté serveur à `size: 100`.
  - `sort=password,asc` → **`400 Bad Request`** (`VALIDATION_ERROR`, champ de tri non autorisé).

---

## Phase 6 — Administration du cycle de vie & SAFE DELETE

> **Rester connecté avec `JWT_ADMIN`**.

### Scénario 6.1 — Suspension avec motif (`POST /api/v1/admin/identities/{id}/suspension`)
1. **Sans motif (`{}` ou `{"reason": "   "}`)** → **`400 Bad Request`** (`VALIDATION_ERROR`).
2. **Avec motif** :
   ```json
   {
     "reason": "Suspicion d'accès non autorisé"
   }
   ```
   - **Résultat attendu** : **`200 OK`**, `status: "SUSPENDED"`, `operationId` présent ; Keycloak désactive le compte et révoque ses sessions.
   - **Vérification blocage** : en rebasculant sur `JWT_USER`, `GET /api/v1/identities/me` ou `GET /api/v1/identities/me/contacts` retourne **`403 Forbidden`** (`PERMISSION_DENIED`).

### Scénario 6.2 — Réactivation (`POST /api/v1/admin/identities/{id}/reactivation`)
- **Body** : `{"reason": "Vérification de sécurité validée"}` *(optionnel)*
- **Résultat attendu** : **`200 OK`**, `status: "ACTIVE"`, compte réactivé dans Keycloak (les anciennes sessions restent révoquées ; un nouveau login est requis).

### Scénario 6.3 — Désactivation administrative (`POST /api/v1/admin/identities/{id}/disable`)
- **Body** : `{"reason": "Fin de contrat"}` *(optionnel)*
- **Résultat attendu** : **`200 OK`**, `status: "DISABLED"`.
- **Transition interdite** : tenter ensuite `POST .../suspension` sur ce compte `DISABLED` → **`409 Conflict`** (`INVALID_STATE_TRANSITION`).

### Scénario 6.4 — Suppression logique SAFE DELETE (`DELETE /api/v1/admin/identities/{id}`)
- **Body** *(optionnel)* : `{"reason": "Demande de clôture du compte"}`
- **Résultat attendu** :
  - **Code HTTP** : **`200 OK`**
  - **JSON** : `status: "DELETED"`, `operationId` présent.
  - **Base de données** : la ligne `user_identity` **n'est pas supprimée physiquement** ; `deleted_at` est renseigné et l'audit `ACCOUNT_SOFT_DELETE` est enregistré.

### Scénario 6.5 — Restauration pendant la période de grâce (`POST /api/v1/admin/identities/{id}/reactivation`)
- **Action** : Appeler `POST /api/v1/admin/identities/{identityId}/reactivation` *(dans la fenêtre configurée `P30D`)*.
- **Résultat attendu** : **`200 OK`**, `status: "ACTIVE"`, `deleted_at` remis à `null`.

---

## Phase 7 — Consultation & Reprise d'opérations interservices

> **Rester connecté avec `JWT_ADMIN`**.

### Scénario 7.1 — Consulter l'historique des opérations (`GET /api/v1/admin/account-operations`)
- **Paramètres** : `page=0`, `size=20`, `sort=createdAt,desc` *(et filtres optionnels `status`, `operationType`, `from`, `to` ISO-8601 UTC)*.
- **Résultat attendu** : **`200 OK`** `PageResponse<AccountOperationResponse>` listant toutes les opérations (`CREATE_IDENTITY`, `VERIFY_EMAIL_SYNC`, `CHANGE_EMAIL`, `DISABLE_KEYCLOAK`, `ENABLE_KEYCLOAK`) en statut `COMPLETED`.

### Scénario 7.2 — Simuler une panne Keycloak puis relancer (`POST /api/v1/admin/account-operations/{id}/retry`)
1. **Provoquer un échec transitoire** : stopper temporairement Keycloak (ou couper son port), puis appeler `POST /api/v1/admin/identities/{identityId}/suspension` avec `{"reason": "Test panne Keycloak"}`.
   - **Résultat attendu** : **`503 Service Unavailable`** (`DEPENDENCY_UNAVAILABLE`). Le statut de l'identité reste `ACTIVE` en base.
2. **Identifier l'opération échouée** : appeler `GET /api/v1/admin/account-operations?status=FAILED`.
   - **Résultat attendu** : **`200 OK`** contenant une opération `DISABLE_KEYCLOAK` avec `status: "FAILED"`, `targetStatus: "SUSPENDED"`, `attemptCount: 1`, `nextRetryAt` non nul, `lastErrorCode` renseigné. *(Noter son `id` comme `{failedOpId}`.)*
3. **Redémarrer Keycloak puis relancer l'opération** : `POST /api/v1/admin/account-operations/{failedOpId}/retry`
   - **Résultat attendu** : **`200 OK`** avec `status: "COMPLETED"`, `attemptCount: 2`, `nextRetryAt: null`, `lastErrorCode: null`. L'identité est passée à `SUSPENDED` et l'audit `OPERATION_RETRY` est tracé.
4. **Test négatif de rejeu** : rappeler `retry` sur `{failedOpId}` déjà `COMPLETED` → **`409 Conflict`** (`INVALID_STATE_TRANSITION`).

---

## Phase 8 — Tests de sécurité fail-closed (`403` / `503`)

1. **Permission refusée par Security Service** : configurer Security Service pour répondre `{"allowed": false}` et appeler `GET /api/v1/admin/identities` avec `JWT_ADMIN` → **`403 Forbidden`** (`PERMISSION_DENIED`).
2. **Security Service indisponible** : arrêter Security Service et appeler `GET /api/v1/admin/identities` → **`503 Service Unavailable`** (`DEPENDENCY_UNAVAILABLE`, aucun contournement).

---

## Phase 9 — Gestion des sessions Keycloak (`I7`, `/api/v1/sessions`)

> Vérifier que le compte cible est à nouveau **`ACTIVE`** (sinon appeler la réactivation en Scénario 6.5) et utiliser **`JWT_USER`** (idéalement muni d'un claim `sid` correspondant à une session active Keycloak).

### Scénario 9.1 — Lister ses sessions actives & session courante
1. `GET /api/v1/sessions/me` *(permission `SESSION_READ_OWN`)* :
   - **Résultat attendu** : **`200 OK`**, `PageResponse<UserSessionResponse>` avec `userId` = UUID ASPEN *(jamais `keycloakUserId`)*, `status: "ACTIVE"`, et `current: true` sur la session correspondant au claim `sid`.
2. `GET /api/v1/sessions/me/current` :
   - **Résultat attendu** : **`200 OK`** avec la session portant le `sid` du JWT courant (`404 RESOURCE_NOT_FOUND` si le JWT n'a pas de claim `sid`).
   - **Résilience panne Keycloak** : si Keycloak devient indisponible, les sessions actives en base basculent à `status: "UNKNOWN"` *(jamais `EXPIRED` ni `REVOKED` à tort)*.

### Scénario 9.2 — Consulter son historique de sessions (`GET /api/v1/sessions/me/history`)
- **Action** : `GET /api/v1/sessions/me/history?page=0&size=20` *(filtres optionnels `from`, `to` ISO-8601 UTC, `eventType`)*.
- **Résultat attendu** : **`200 OK`** `PageResponse<SessionEventResponse>`.

### Scénario 9.3 — Révoquer une session ou les autres sessions (`/me/{sessionId}`, `/me/others`)
1. `DELETE /api/v1/sessions/me/others` *(permission `SESSION_REVOKE_OWN`)* :
   - **Résultat attendu** : **`200 OK`** `SessionRevocationResponse` révoquant les autres sessions tout en **préservant** la session courante (`sid`).
2. `DELETE /api/v1/sessions/me/{otherSessionId}` :
   - **Résultat attendu** : **`200 OK`** après confirmation Keycloak (`503 DEPENDENCY_UNAVAILABLE` si Keycloak échoue).
   - **Isolation tiers** : tenter de révoquer le `sessionId` d'un autre utilisateur → **`403`** / **`404`** sans révéler l'existence de la session cible.

### Scénario 9.4 — Administration & audit des sessions d'un tiers (`JWT_ADMIN`)
> **Basculer sur `JWT_ADMIN`**.
1. `GET /api/v1/sessions/users/{identityId}` (`SESSION_READ_USER`) et `GET /api/v1/sessions/users/{identityId}/history` (`SESSION_HISTORY_READ_USER`) → **`200 OK`** avec traces `ADMIN_SESSION_READ` / `ADMIN_SESSION_HISTORY_READ` dans `audit_entry`.
2. `DELETE /api/v1/sessions/users/{identityId}/{sessionId}` (`SESSION_REVOKE_USER`) ou `DELETE /api/v1/sessions/users/{identityId}` (`SESSION_REVOKE_ALL_USER`) → **`200 OK`**, révocation confirmée côté Keycloak et auditée.

---

## Phase 10 — Préférences & visibilité des champs (`I8`, `/api/v1/preferences`)

> **Basculer sur `JWT_USER`**.

### Scénario 10.1 — Valeurs par défaut restrictives & mise à jour (`/me`)
1. `GET /api/v1/preferences/me` *(permission `PREFERENCES_READ_OWN`)* :
   - **Résultat attendu** : **`200 OK`**, `preferredLocale: "fr"`, `SECURITY_ALERTS` activée (`true`), catégories optionnelles à `false`.
2. `PATCH /api/v1/preferences/me` *(permission `PREFERENCES_WRITE_OWN`)* :
   ```json
   {
     "preferredLocale": "EN",
     "notificationSettings": {
       "ACCOUNT_ACTIVITY": {
         "EMAIL": true
       }
     }
   }
   ```
   - **Résultat attendu** : **`200 OK`**, `preferredLocale: "en"`, `ACCOUNT_ACTIVITY.EMAIL: true`, `SECURITY_ALERTS` toujours `true`, audit `PREFERENCES_UPDATED`.
3. **Test négatif sécurité obligatoire** : envoyer `{"notificationSettings": {"SECURITY_ALERTS": {"EMAIL": false}}}` ou une locale inconnue `"es"` → **`400 Bad Request`** (`VALIDATION_ERROR`).

### Scénario 10.2 — Règles de visibilité (`GET/PUT/PATCH /me/visibility*`)
1. `GET /api/v1/preferences/me/visibility` → **`200 OK`**, `overallVisibility: "PRIVATE"` et toutes les clés à `"PRIVATE"` (`defaultApplied: true`).
2. `PUT /api/v1/preferences/me/visibility` :
   ```json
   {
     "rules": [
       {"fieldKey": "PROFILE_OVERALL", "visibility": "ORGANIZATION"},
       {"fieldKey": "SKILLS", "visibility": "PROJECT"}
     ]
   }
   ```
   - **Résultat attendu** : **`200 OK`**, règles remplacées et audit `VISIBILITY_RULES_REPLACED` ; les champs non fournis restent à `PRIVATE`.
3. `PATCH /api/v1/preferences/me/visibility/CERTIFICATIONS` avec `{"visibility": "ORGANIZATION"}` → **`200 OK`**, `defaultApplied: false`, audit `VISIBILITY_FIELD_UPDATED`.

### Scénario 10.3 — Consultation administrative (`GET /api/v1/preferences/users/{identityId}`)
> **Basculer sur `JWT_ADMIN`** *(permission `PREFERENCES_READ_USER`)*.
- **Résultat attendu** : **`200 OK`** retournant `preferences` + `visibility` de l'utilisateur cible, avec trace `ADMIN_PREFERENCES_READ` dans `audit_entry`.

---

## Phase 11 — Profil professionnel (`I9`, `/api/v1/professional`)

> **Basculer sur `JWT_USER`**.

### Scénario 11.1 — Informations générales & catalogues
1. `PUT /api/v1/professional/me` *(permission `PROFESSIONAL_WRITE_OWN`)* :
   ```json
   {
     "headline": "Principal Backend Architect",
     "summary": "Architecture distribuée & sécurité OIDC",
     "yearsOfExperience": 8,
     "city": "Paris",
     "country": "France"
   }
   ```
   - **Résultat attendu** : **`200 OK`**, `visibility: "PRIVATE"` par défaut.
2. `GET /api/v1/professional/catalog/skills` et `GET /api/v1/professional/catalog/languages` *(permission `PROFESSIONAL_READ_OWN`)* → **`200 OK`** retournant les référentiels seedés (`JAVA`, `SPRING_BOOT`, `fr`, `en`, ...).

### Scénario 11.2 — Compétences catalogue & personnalisées, archivage vs suppression logique
1. `POST /api/v1/professional/me/skills` :
   ```json
   {
     "skillCode": "JAVA",
     "level": "EXPERT",
     "yearsOfExperience": 7,
     "visibility": "ORGANIZATION"
   }
   ```
   → **`201 Created`** *(noter `{skillId}`)*.
2. Créer une compétence personnalisée avec `{"customSkillName": "Event Sourcing", "customSkillCategory": "ARCHITECTURE", "level": "ADVANCED"}` → **`201 Created`** (`skillCode: "EVENT_SOURCING"`, `customSkill: true`).
3. **Archivage** : `PATCH /api/v1/professional/me/skills/{skillId}` avec `{"archived": true}` → masqué sur `GET /me/skills`, visible sur `GET /me/skills?includeArchived=true`.
4. **Suppression logique** : `DELETE /api/v1/professional/me/skills/{skillId}` → **`204 No Content`** *(ligne conservée en base avec `deleted_at` renseigné, exclue de `includeArchived=true`)*.

### Scénario 11.3 — Expériences, formations, langues et liens externes
1. `POST /api/v1/professional/me/experiences` (`employer`, `jobTitle`, `startDate`, `currentRole: true`) → **`201 Created`** *(test négatif : `endDate < startDate` ou `currentRole: true` avec `endDate` → **`400 VALIDATION_ERROR`**)*.
2. `POST /api/v1/professional/me/educations` (`institution`, `degree`, `startDate`, `endDate`, `status: "COMPLETED"`) → **`201 Created`**.
3. `POST /api/v1/professional/me/languages` (`{"isoCode": "en", "proficiency": "C1", "visibility": "ORGANIZATION"}`) → **`201 Created`**.
4. `POST /api/v1/professional/me/links` (`{"linkType": "GITHUB", "label": "GitHub", "url": "https://github.com/alice-aspen"}`) → **`201 Created`** *(test négatif : URL `"javascript:alert(1)"` → **`400 VALIDATION_ERROR`**)*.

### Scénario 11.4 — Certifications & séparation déclaré / vérifié
1. **Déclaration (`JWT_USER`)** : `POST /api/v1/professional/me/certifications` :
   ```json
   {
     "name": "CKS",
     "issuingOrganization": "CNCF",
     "credentialReference": "LF-CKS-999",
     "obtainedAt": "2025-11-01",
     "expiresAt": "2027-11-01",
     "visibility": "ORGANIZATION"
   }
   ```
   - **Résultat attendu** : **`201 Created`**, `verificationStatus: "DECLARED"`, `verified: false` *(noter `{certificationId}`)*.
2. **Vérification administrative (`JWT_ADMIN`, permission `CERTIFICATION_VERIFY`)** :
   `POST /api/v1/professional/users/{identityId}/certifications/{certificationId}/verification` avec `{"verificationStatus": "VERIFIED", "comment": "Attestation validée"}` → **`200 OK`**, `verificationStatus: "VERIFIED"`, `verified: true`, `verifiedAt` non nul et audit `CERTIFICATION_VERIFICATION_UPDATED`.
3. **Invariant anti-usurpation (`JWT_USER`)** : modifier `credentialReference` via `PATCH /api/v1/professional/me/certifications/{certificationId}` → repasse automatiquement à `verificationStatus: "DECLARED"`, `verified: false`.

### Scénario 11.5 — Disponibilité & historique (`PUT /availability`, `GET /availability/history`)
1. **Avec `JWT_USER`**, envoyer deux mises à jour successives sur `PUT /api/v1/professional/me/availability` (ex. `BUSY` puis `PARTIALLY_AVAILABLE` à `allocationPercent: 50`).
2. `GET /api/v1/professional/me/availability` → retourne uniquement la période courante (`currentEntry: true`).
3. `GET /api/v1/professional/me/availability/history` → retourne l'historique des 2 périodes (la précédente clôturée `currentEntry: false`).

---

## Phase 12 — Stockage fichiers via URLs pré-signées (`I10`, `/api/v1/profile-files`)

> **Prérequis** : Object Storage (ou mock HTTP sur `OBJECT_STORAGE_URL`) joignable. Aucun flux multipart ne transite par Identity Service.

### Scénario 12.1 — Initialiser un upload pré-signé (`POST /api/v1/profile-files/uploads`)
- **Authentification** : `JWT_USER` *(permission `STORAGE_WRITE_OWN`)* + en-tête `Idempotency-Key: upload-001`
- **Body** :
  ```json
  {
    "category": "CERTIFICATION_PROOF",
    "fileName": "../../aws_saa.pdf",
    "contentType": "application/pdf",
    "sizeBytes": 2048,
    "visibility": "ORGANIZATION"
  }
  ```
- **Résultat attendu** : **`201 Created`**, `file.status: "INITIATED"`, `file.originalFileName: "aws_saa.pdf"` *(assaini)*, `uploadUrl` présente, **aucun champ `objectKey` exposé**.
- **Tests négatifs** :
  - `category: "AVATAR"` avec `contentType: "application/pdf"` ou `sizeBytes: 5000000` → **`400 VALIDATION_ERROR`**.
  - Même `Idempotency-Key` avec taille différente → **`409 INVALID_STATE_TRANSITION`**.

### Scénario 12.2 — Finaliser l'upload & rattacher à une certification
1. Effectuer le `PUT` binaire directement vers `uploadUrl` côté Object Storage, puis appeler `POST /api/v1/profile-files/{fileId}/complete` (`{"expectedChecksum": "sha256:..."}`) → **`200 OK`**, `status: "AVAILABLE"`.
2. Associer à `{certificationId}` (Scénario 11.4) : `POST /api/v1/profile-files/{fileId}/certifications/{certificationId}` → **`200 OK`**, `proofFileId: "{fileId}"`, `verificationStatus: "PENDING_VERIFICATION"`.

### Scénario 12.3 — Lister, télécharger temporairement & supprimer (`/me`, `/download`, `DELETE`)
1. `GET /api/v1/profile-files/me?page=0&size=20` → **`200 OK`** `PageResponse<ProfileFileResponse>`.
2. `GET /api/v1/profile-files/{fileId}/download` → **`200 OK`** retournant une `downloadUrl` temporaire (`PT5M`) + trace `FILE_DOWNLOAD_REQUESTED` dans `audit_entry`.
3. `DELETE /api/v1/profile-files/{fileId}` (`STORAGE_DELETE_OWN`) → **`204 No Content`** après confirmation Object Storage *(si Object Storage est indisponible → **`503 DEPENDENCY_UNAVAILABLE`** et les métadonnées locales restent `AVAILABLE`)*.
4. **Administration (`JWT_ADMIN`)** : `GET /api/v1/profile-files/users/{identityId}` (`STORAGE_READ_USER`), `GET .../download`, `DELETE .../{fileId}` (`STORAGE_DELETE_USER`).

---

## Phase 13 — Annuaire & recherche contextuelle (`I11`, `/api/v1/directory`)

> **Prérequis** : `JWT_USER` possède `DIRECTORY_SEARCH` et `DIRECTORY_READ`. PM Service (`PROJECT_SERVICE_URL`) répond à `POST /api/v1/memberships/verify` pour les requêtes avec `organizationId` / `projectId`.

### Scénario 13.1 — Recherche multi-critères bornée & contexte PM (`GET /api/v1/directory/users`)
1. **Recherche combinée (`JWT_USER`)** : appeler `GET /api/v1/directory/users?q=ali&skill=JAVA&language=en&organizationId=<orgUuid>&page=0&size=20` :
   - **Résultat attendu** : **`200 OK`** (`PageResponse<DirectoryUserSummaryResponse>`), tri déterministe (`lastName,asc` + `id,asc`), champs respectant `VisibilityLevel` (ex. `email: null` si `EMAIL = PRIVATE`, pas d'avatar si `AVATAR = PRIVATE`), et trace `DIRECTORY_SEARCH_EXECUTED` dans `audit_entry`.
2. **Non-inférence des données `PRIVATE`** : si une compétence `JAVA` d'un utilisateur est marquée `PRIVATE`, la recherche `?skill=JAVA` **ne doit pas** retourner cet utilisateur.
3. **Validation entrée (`q < 3` ou jokers `*`/`%`)** : `GET /api/v1/directory/users?q=al` ou `?q=al%` → **`400 VALIDATION_ERROR`**.
4. **Pagination bornée** : `?size=101` → **`400 VALIDATION_ERROR`**.
5. **Contexte PM refusé / indisponible** :
   - Si PM répond `{"member": false}` pour `organizationId` ou `projectId` → **`403 PERMISSION_DENIED`**.
   - Si PM est injoignable → **`503 DEPENDENCY_UNAVAILABLE`** (fail-closed).

### Scénario 13.2 — Consultation détaillée & profil pro filtré (`/users/{userId}`)
1. `GET /api/v1/directory/users/{identityId}?organizationId=<orgUuid>` → **`200 OK`** (`DirectoryUserProfileResponse`), trace `DIRECTORY_PROFILE_VIEWED` dans `audit_entry`, champs `PRIVATE` masqués.
2. `GET /api/v1/directory/users/{identityId}/professional-profile?organizationId=<orgUuid>` → **`200 OK`** (`DirectoryProfessionalProfileResponse`) filtré selon les visibilités globales (`Preferences`) et par élément (`Professional`), sans jamais exposer `objectKey` ni URLs signées.
3. Si `identityId` est en statut `SUSPENDED`/`DELETED` sans recherche admin → **`404 RESOURCE_NOT_FOUND`**.

### Scénario 13.3 — Permissions avancées (`DIRECTORY_SEARCH_BY_EMAIL` & `DIRECTORY_ADMIN_SEARCH`)
1. **Avec `JWT_USER` (sans `DIRECTORY_SEARCH_BY_EMAIL`)** : `GET /api/v1/directory/users?email=alice.martin@aspen.example` → **`403 PERMISSION_DENIED`**.
2. **Basculer sur `JWT_ADMIN` (`DIRECTORY_SEARCH_BY_EMAIL` + `DIRECTORY_ADMIN_SEARCH`)** :
   - `GET /api/v1/directory/users?email=alice.martin@aspen.example` → **`200 OK`**.
   - `GET /api/v1/directory/users?includeInactive=true` → **`200 OK`** incluant les comptes non `ACTIVE` selon la règle autorisée.

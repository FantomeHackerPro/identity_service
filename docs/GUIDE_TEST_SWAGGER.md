# Guide de Test Complet sur Swagger UI — ASPEN Identity Service (MVP)

Ce guide décrit **le scénario de bout en bout** pour tester l'ensemble des **17 endpoints REST** (`/api/v1`) dans Swagger UI (`http://localhost:8080/swagger-ui.html`), avec les prérequis, payloads exacts et résultats attendus à chaque étape.

---

## 0. Préparation de l'environnement Swagger

### 0.1 Démarrer les services nécessaires
1. S'assurer que `.env` est configuré à partir de [`.env.example`](../.env.example) et démarrer PostgreSQL :
   ```powershell
   docker compose --env-file .env up -d postgres
   ```
2. Avoir un **Keycloak** joignable sur `KEYCLOAK_BASE_URL` (avec un client admin `client_credentials` et le realm configuré) ainsi qu'un **Security Service** (ou mock HTTP sur `SECURITY_SERVICE_URL`) répondant à `POST /api/v1/authorize`.
3. Démarrer Identity Service sous le profil `local` (Swagger UI public uniquement en `local`) :
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
4. Ouvrir Swagger UI : **`http://localhost:8080/swagger-ui.html`**.

### 0.2 Jeu de jetons JWT nécessaires
Préparer deux jetons RS256 émis par Keycloak (avec `iss = KEYCLOAK_ISSUER_URI` et `aud` incluant `KEYCLOAK_AUDIENCE` si renseigné) :
- **Jeton A (`JWT_ADMIN`)** : jeton d'un administrateur autorisé par Security Service (`USER_CREATE`, `USER_READ`, `USER_LIST`, `USER_SUSPEND`, `USER_ENABLE`, `USER_DISABLE`, `USER_DELETE`, `ACCOUNT_OPERATION_READ`, `ACCOUNT_OPERATION_RETRY`).
- **Jeton B (`JWT_USER`)** : jeton de l'utilisateur créé dans le scénario (obtenu auprès de Keycloak après création/activation ; son claim `sub` correspond au `keycloakUserId` du compte).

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

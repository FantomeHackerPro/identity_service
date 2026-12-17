# Catalogue versionné des attributs utilisateur — `attributs-utilisateur-v1.4`

> **Version** : `attributs-utilisateur-v1.4` (`WP-ID-013`/`WP-ID-014`/`WP-ID-019`/`WP-ID-039`, `ID-S01`, `ASP-ID-INC-08-001..013`, `LOT-ID-08`, `INC-02`)
> **Portée** : attributs utilisateur persistés par le module `identity` (`user_identity`, `user_contact`). Les modules `professional`, `preferences`, `storage`, `session`, `audit` relèvent d'incréments dédiés et sont hors périmètre de ce catalogue.
> **Référentiel machine** : `configs/identity/UserAttributeCatalogue.java` (constantes synchronisées, gate test `UserAttributeCatalogueGateTest`).

## 1. Objet

Ce catalogue établit, pour chaque attribut utilisateur :

1. sa **source d'autorité unique** (`ASP-ID-INC-08-002`) — une réplique n'est jamais une source concurrente (`RG-ID-INC-08-002`) ;
2. sa **politique de réplication sélective** vers Keycloak (`ASP-ID-INC-08-003`) — seuls les attributs explicitement listés sont répliqués, selon le moment défini ;
3. ses **permissions de consultation et de modification** par attribut (`ASP-ID-INC-08-005/006`) et la distinction **visibilité ≠ autorisation de modification** (`ASP-ID-INC-08-007`, `RG-ID-INC-08-004`) ;
4. sa **sensibilité**, base des règles de visibilité (`user_field_visibility`, `WP-ID-019`).

Toute évolution du modèle `user_identity`/`user_contact` (migration `V12+`, `EXPAND_CONTRACT`) doit mettre à jour ce document **et** `UserAttributeCatalogue` dans le même incrément ; `UserAttributeCatalogueGateTest` fait échouer le build en cas de divergence.

## 2. Sources d'autorité (`ASP-ID-INC-08-002`)

| Autorité | Définition |
|---|---|
| `IDENTITY_DB` | Valeur de référence persistée dans PostgreSQL Identity (`user_identity`, `user_contact`). Seule source mutable. |
| `KEYCLOAK_EXTERNAL_ID` | Identifiant externe détenu par Keycloak (`keycloak_user_id`), répliqué en lecture seule vers Identity. Jamais généré ni modifié par Identity. |
| `SYSTEM` | Attribut technique : identifiants, horodatages, `version` optimiste. Non modifiable métier, non répliqué. |

Règles :

- `RG-ID-INC-08-002` : un attribut répliqué vers Keycloak ne devient jamais une source concurrente — en cas de divergence, la valeur `IDENTITY_DB` fait foi (réconciliation `INC-11` ultérieure).
- `RG-ID-INC-08-003` : la modification d'un attribut respecte son propriétaire — les attributs `KEYCLOAK_EXTERNAL_ID`/`SYSTEM` ne sont pas modifiables via les DTO métier.
- `RG-ID-INC-08-006` : aucun secret d'authentification n'est répliqué (pas de mot de passe, jeton, hash — `DEV-AI-12`).

## 3. Politiques de réplication sélective (`ASP-ID-INC-08-003`)

| Politique | Signification |
|---|---|
| `NOT_REPLICATED` | Jamais envoyé à Keycloak. |
| `REPLICATE_ON_PROVISIONING` | Copié une seule fois lors de la création du compte Keycloak (`KeycloakAdminServiceProvider.createUser`). |
| `REPLICATE_ON_WRITE` | Repoussé à chaque écriture validée (aujourd'hui : `firstName`/`lastName` via `PATCH /me` → `KeycloakAdminService.updateUserProfile`, attribut `permissions` via `PermissionsSyncServiceProvider`). |
| `KEYCLOAK_TO_IDENTITY_READ_ONLY` | Flux inverse en lecture seule (Keycloak → Identity). |

Attributs Keycloak écrits par Identity (répliques, jamais sources) :

| Attribut Keycloak | Contenu | Écrit par |
|---|---|---|
| `aspenIdentityId` | UUID de l'identité ASPEN (corrélation provisionnement) | `KeycloakAdminServiceProvider.createUser` |
| `permissions` | Codes de permission dynamiques publiés par Security | `PermissionsSyncServiceProvider` |

Note : `ASP-ID-INC-08-008` (`WP-ID-019`) est couvert — `firstName`/`lastName` sont désormais `REPLICATE_ON_WRITE` : `PATCH /api/v1/identities/me` réplique les noms vers Keycloak (`PUT /admin/realms/{realm}/users/{id}`) **hors transaction** selon le pattern 3 phases, avec état `keycloak_sync_status` (`SYNCED`/`PENDING`/`FAILED`) et `keycloak_profile_synced_at` consultables dans `UserIdentityResponse` (`ASP-ID-INC-08-013`). Un échec Keycloak ne fait pas échouer la modification locale (`IDENTITY_DB` fait foi) : statut `FAILED` + métrique `aspen.identity.profile.syncs`, reprise par la réconciliation `INC-11`.

## 4. Permissions par attribut (`ASP-ID-INC-08-005/006/007`)

### 4.1 Droits de consultation (`readAccess`)

| Valeur | Signification |
|---|---|
| `SELF_OR_PERMISSION` | Titulaire via self-service (`/me`) **ou** tiers détenant `USER_READ` (Security). |
| `SELF_ONLY` | Titulaire uniquement (coordonnées complémentaires — aucun endpoint tiers). |
| `NONE` | Jamais exposé dans les DTO métier. |

### 4.2 Droits de modification (`writeAccess`)

| Valeur | Signification |
|---|---|
| `SELF_SERVICE` | Titulaire uniquement, via endpoint self-service et DTO whitelisté (anti mass-assignment). |
| `NONE` | Jamais modifiable via l'API (attributs `SYSTEM`, `KEYCLOAK_EXTERNAL_ID`, `email`, `username`, `status`, `accountType`, etc.). |

### 4.3 Distinction visibilité / modification (`08-007`, `RG-004`)

La visibilité (`readAccess`, puis affinement par `user_field_visibility` pour les tiers) **ne confère jamais** le droit de modification (`writeAccess`). Un attribut lisible par `USER_READ` (ex. `email`, `status`) reste `writeAccess=NONE` : seuls `firstName`, `lastName`, `phoneNumber`, `displayName` (PATCH `/me`) et `pendingEmail` (workflow dédié changement d'email) sont auto-modifiables. `CA-ID-INC-08-006` (modification directe d'un attribut protégé refusée) est garanti par l'anti mass-assignment des DTO + ce catalogue.

## 5. Catalogue — `user_identity`

| Attribut | Colonne | Autorité | Réplication | Lecture | Écriture | Sensibilité |
|---|---|---|---|---|---|---|
| `id` | `id` | `SYSTEM` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `keycloakUserId` | `keycloak_user_id` | `KEYCLOAK_EXTERNAL_ID` | `KEYCLOAK_TO_IDENTITY_READ_ONLY` | `NONE` | `NONE` | `SENSITIVE` |
| `email` | `email` | `IDENTITY_DB` | `REPLICATE_ON_PROVISIONING` | `SELF_OR_PERMISSION` | `NONE` | `PERSONAL` |
| `username` | `username` | `IDENTITY_DB` | `REPLICATE_ON_PROVISIONING` | `SELF_OR_PERMISSION` | `NONE` | `PERSONAL` |
| `pendingEmail` | `pending_email` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `SELF_SERVICE` | `PERSONAL` |
| `pendingEmailExpiresAt` | `pending_email_expires_at` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |
| `emailVerified` | `email_verified` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `PERSONAL` |
| `firstName` | `first_name` | `IDENTITY_DB` | `REPLICATE_ON_WRITE` | `SELF_OR_PERMISSION` | `SELF_SERVICE` | `PERSONAL` |
| `lastName` | `last_name` | `IDENTITY_DB` | `REPLICATE_ON_WRITE` | `SELF_OR_PERMISSION` | `SELF_SERVICE` | `PERSONAL` |
| `phoneNumber` | `phone_number` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `SELF_SERVICE` | `PERSONAL` |
| `displayName` | `display_name` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `SELF_SERVICE` | `PERSONAL` |
| `status` | `status` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `accountType` | `account_type` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `createdAt` | `created_at` | `SYSTEM` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `updatedAt` | `updated_at` | `SYSTEM` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `deletedAt` | `deleted_at` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |
| `anonymizedAt` | `anonymized_at` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |
| `activationLastSentAt` | `activation_last_sent_at` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |
| `keycloakSyncStatus` | `keycloak_sync_status` | `SYSTEM` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `keycloakProfileSyncedAt` | `keycloak_profile_synced_at` | `SYSTEM` | `NOT_REPLICATED` | `SELF_OR_PERMISSION` | `NONE` | `SENSITIVE` |
| `version` | `version` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |

## 6. Catalogue — `user_contact`

| Attribut | Colonne | Autorité | Réplication | Lecture | Écriture | Sensibilité |
|---|---|---|---|---|---|---|
| `id` | `id` | `SYSTEM` | `NOT_REPLICATED` | `SELF_ONLY` | `NONE` | `SENSITIVE` |
| `userId` | `user_id` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |
| `contactType` | `contact_type` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_ONLY` | `SELF_SERVICE` | `PERSONAL` |
| `contactValue` | `contact_value` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_ONLY` | `SELF_SERVICE` | `PERSONAL` |
| `primary` | `is_primary` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_ONLY` | `SELF_SERVICE` | `PERSONAL` |
| `verifiedAt` | `verified_at` | `IDENTITY_DB` | `NOT_REPLICATED` | `SELF_ONLY` | `NONE` | `PERSONAL` |
| `createdAt` | `created_at` | `SYSTEM` | `NOT_REPLICATED` | `SELF_ONLY` | `NONE` | `SENSITIVE` |
| `updatedAt` | `updated_at` | `SYSTEM` | `NOT_REPLICATED` | `SELF_ONLY` | `NONE` | `SENSITIVE` |
| `version` | `version` | `SYSTEM` | `NOT_REPLICATED` | `NONE` | `NONE` | `SENSITIVE` |

## 7. Compléments `WP-ID-019` (`08-004`, `08-008..013`)

### 7.1 Harmonisation des validations (`08-004`)

| Couche | Mécanisme |
|---|---|
| DTO (bean validation) | `@NotBlank`/`@Size`/`@Pattern`/`@Email` sur les requests |
| Identity (normalisation) | `configs/identity/ContactNormalizer` — source unique : email `trim`+minuscules, téléphone `+` initial + chiffres `^\+?[0-9]{6,15}$`, noms `trim`+espaces consolidés |
| Keycloak | réplique `firstName`/`lastName` via `updateUserProfile` ; `username`/`email` au provisionnement |
| PostgreSQL | CHECK `chk_user_identity_email_normalized`, `chk_user_identity_names_normalized`, `chk_user_identity_phone_normalized`, `chk_user_contact_value_normalized` (migration `V16`) |

### 7.2 Normalisation et distinction vérifié/déclaratif (`08-009`/`08-011`)

- `ContactNormalizer` est la source unique des règles de normalisation, partagée par `UserIdentityServiceProvider` et `UserContactServiceProvider`.
- `user_contact.verified_at` et `user_identity.email_verified` distinguent coordonnées **vérifiées** (`verifiedAt`/`emailVerified` non nuls, posés uniquement par un workflow de vérification) des coordonnées **déclaratives** (`verifiedAt`/`pendingEmail` non vérifié). `writeAccess=NONE` sur `verifiedAt` : aucune auto-déclaration de vérification via l'API.

### 7.3 Concurrence et état de synchronisation (`08-012`/`08-013`)

- `user_identity.version` et `user_contact.version` (`V16`) : verrouillage optimiste `@Version` ; `OptimisticLockingFailureException` → `409 CONCURRENT_MODIFICATION`.
- `user_identity.keycloak_sync_status` ∈ `SYNCED`/`PENDING`/`FAILED` + `keycloak_profile_synced_at` : état de réplication des noms consultable dans `UserIdentityResponse` (`SELF_OR_PERMISSION`).

## 8. Traçabilité des changements

| Version | Date | WP | Changements |
|---|---|---|---|
| `attributs-utilisateur-v1.0` | 2026-12-16 | `WP-ID-013` | Création initiale : `user_identity` (17 attributs) + `user_contact` (8 attributs), autorités et politiques de réplication. |
| `attributs-utilisateur-v1.1` | 2026-12-16 | `WP-ID-014` | Ajout des droits `readAccess`/`writeAccess` par attribut (`08-005..007`) ; whitelist self-service `{firstName, lastName, phoneNumber, pendingEmail}` ; matrice visibilité ≠ modification. |
| `attributs-utilisateur-v1.2` | 2026-12-16 | `WP-ID-019` | `firstName`/`lastName` → `REPLICATE_ON_WRITE` (`08-008`) ; attributs `keycloak_sync_status`/`keycloak_profile_synced_at`/`user_contact.version` ; §7 validation harmonisée, normalisation, vérifié/déclaratif, concurrence (`08-004`/`08-009`/`08-011`/`08-012`/`08-013`). |
| `attributs-utilisateur-v1.3` | 2026-12-17 | `WP-ID-039` | Attribut `pendingEmailExpiresAt` (`pending_email_expires_at`, `V22`) — horodatage d'expiration de la demande de changement d'email (`INC-13-014`), `SYSTEM`/`NONE`/`NONE`/`SENSITIVE`. |
| `attributs-utilisateur-v1.4` | 2026-12-18 | `ID-S01` | Attribut `displayName` (`display_name`, `V23`, `EXPAND_CONTRACT`) — nom d'affichage local auto-modifiable (`PATCH /me`), `IDENTITY_DB`/`NOT_REPLICATED`/`SELF_OR_PERMISSION`/`SELF_SERVICE`/`PERSONAL`. Jamais répliqué vers Keycloak. |

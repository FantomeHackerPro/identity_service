# Contrat de compatibilité Frontend — ASPEN Identity Service

> **Version** : `frontend-contract-v1.0` (`WP-ID-063`, `ASP-ID-INC-18-051..056`, `CA-ID-INC-18-051..056`)
> **Objet** : inventaire figé des routes Identity consommées par `aspen-frontend`
> (`src/services/identity/client.ts`), contrat d'erreurs, suivi des opérations
> asynchrones et points d'attention versionnement. Toute route consommée par le
> frontend DOIT figurer ici et dans `EndpointSecurityCatalog` — le gate
> `FrontendCompatibilityGateTest` le vérifie à chaque build.

## 1. Routes consommées (inventaire contractuel)

Chemins canoniques backend (templates `{param}` = variables frontend `${var}`).

### Identités & compte (`account`/`identity`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/identities/me` | Identité du titulaire actif |
| GET | `/api/v1/identities/{id}` | Lecture admin d'une identité |
| POST | `/api/v1/identities` | Création d'identité (201, `Idempotency-Key` optionnel) |
| PATCH | `/api/v1/identities/me` | Mise à jour du profil de base |
| PATCH | `/api/v1/identities/me/email` | Initie un changement d'email |
| POST | `/api/v1/identities/me/email/confirmation` | Confirme le changement d'email |
| POST | `/api/v1/identities/{id}/email-verification/confirmation` | Confirme la vérification email (admin) |
| GET | `/api/v1/identities/me/contacts` | Liste des coordonnées |
| POST | `/api/v1/identities/me/contacts` | Ajoute une coordonnée (201) |
| DELETE | `/api/v1/identities/me/contacts/{contactId}` | Supprime une coordonnée (204) |

### Préférences (`preferences`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/preferences/me` | Préférences du titulaire |
| PATCH | `/api/v1/preferences/me` | Mise à jour des préférences |
| GET | `/api/v1/preferences/me/visibility` | Carte de visibilité des champs |
| PUT | `/api/v1/preferences/me/visibility` | Remplacement complet des règles |
| PATCH | `/api/v1/preferences/me/visibility/{fieldKey}` | Règle de visibilité unitaire |
| GET | `/api/v1/preferences/users/{userId}` | Préférences + visibilité (admin) |

### Sessions (`session`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/sessions/me` | Sessions de l'utilisateur courant (paginé) |
| GET | `/api/v1/sessions/me/current` | Session courante |
| GET | `/api/v1/sessions/me/history` | Historique des événements (paginé) |
| DELETE | `/api/v1/sessions/me/{sessionId}` | Révoque une session (200) |
| DELETE | `/api/v1/sessions/me/others` | Révoque les autres sessions |
| GET | `/api/v1/sessions/users/{userId}` | Sessions d'un utilisateur (admin, paginé) |
| DELETE | `/api/v1/sessions/users/{userId}/{sessionId}` | Révocation admin unitaire |
| DELETE | `/api/v1/sessions/users/{userId}` | Révocation admin globale |
| GET | `/api/v1/sessions/users/{userId}/history` | Historique admin (paginé) |

### Profil professionnel (`professional`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/professional/me` | Profil professionnel complet |
| PATCH | `/api/v1/professional/me` | Mise à jour partielle |
| PUT | `/api/v1/professional/me` | Remplacement complet |
| GET | `/api/v1/professional/me/availability` | Disponibilités courantes |
| PUT | `/api/v1/professional/me/availability` | Remplacement des disponibilités |
| GET | `/api/v1/professional/me/availability/history` | Historique des disponibilités |
| GET | `/api/v1/professional/me/skills` | Compétences (`?includeArchived`) |
| POST | `/api/v1/professional/me/skills` | Ajoute une compétence |
| PATCH | `/api/v1/professional/me/skills/{skillId}` | Met à jour une compétence |
| DELETE | `/api/v1/professional/me/skills/{skillId}` | Archive une compétence |
| GET | `/api/v1/professional/catalog/skills` | Catalogue des compétences |
| GET | `/api/v1/professional/me/links` | Liens professionnels (`?includeArchived`) |
| POST | `/api/v1/professional/me/links` | Ajoute un lien |
| PATCH | `/api/v1/professional/me/links/{id}` | Met à jour un lien |
| DELETE | `/api/v1/professional/me/links/{id}` | Archive un lien |
| GET | `/api/v1/professional/me/languages` | Langues (`?includeArchived`) |
| POST | `/api/v1/professional/me/languages` | Ajoute une langue |
| PATCH | `/api/v1/professional/me/languages/{languageId}` | Met à jour une langue |
| DELETE | `/api/v1/professional/me/languages/{languageId}` | Archive une langue |
| GET | `/api/v1/professional/catalog/languages` | Catalogue des langues |
| GET | `/api/v1/professional/me/experiences` | Expériences (`?includeArchived`) |
| POST | `/api/v1/professional/me/experiences` | Ajoute une expérience |
| PATCH | `/api/v1/professional/me/experiences/{id}` | Met à jour une expérience |
| DELETE | `/api/v1/professional/me/experiences/{id}` | Archive une expérience |
| GET | `/api/v1/professional/me/educations` | Formations (`?includeArchived`) |
| POST | `/api/v1/professional/me/educations` | Ajoute une formation |
| PATCH | `/api/v1/professional/me/educations/{id}` | Met à jour une formation |
| DELETE | `/api/v1/professional/me/educations/{id}` | Archive une formation |
| GET | `/api/v1/professional/me/certifications` | Certifications (`?includeArchived`) |
| POST | `/api/v1/professional/me/certifications` | Ajoute une certification |
| PATCH | `/api/v1/professional/me/certifications/{id}` | Met à jour une certification |
| DELETE | `/api/v1/professional/me/certifications/{id}` | Archive une certification |
| POST | `/api/v1/professional/users/{userId}/certifications/{certificationId}/verification` | Vérification admin d'une certification |

### Fichiers (`storage`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/profile-files/me` | Fichiers du titulaire (paginé) |
| GET | `/api/v1/profile-files/{fileId}` | Métadonnées d'un fichier |
| GET | `/api/v1/profile-files/{fileId}/download` | URL de téléchargement présignée |
| DELETE | `/api/v1/profile-files/{fileId}` | Suppression (204) |
| POST | `/api/v1/profile-files/uploads` | Initie un upload présigné (201) |
| POST | `/api/v1/profile-files/{fileId}/complete` | Finalise l'upload |
| GET | `/api/v1/profile-files/users/{userId}` | Fichiers d'un utilisateur (admin, paginé) |
| DELETE | `/api/v1/profile-files/users/{userId}/{fileId}` | Suppression admin |

### Annuaire (`directory`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/directory/users` | Recherche multi-critères (paginé) |
| GET | `/api/v1/directory/users/{userId}` | Profil annuaire (visibilité appliquée) |
| GET | `/api/v1/directory/users/{userId}/professional-profile` | Profil pro exposé (visibilité appliquée) |

### Administration (`account`)

| Méthode | Chemin | Usage |
|---|---|---|
| GET | `/api/v1/admin/identities` | Liste des identités (paginé) |
| POST | `/api/v1/admin/identities/{id}/suspension` | Suspension |
| POST | `/api/v1/admin/identities/{id}/reactivation` | Réactivation |
| POST | `/api/v1/admin/identities/{id}/disable` | Désactivation |
| DELETE | `/api/v1/admin/identities/{id}` | Suppression sûre |
| GET | `/api/v1/admin/account-operations` | Suivi des opérations async (paginé) |
| POST | `/api/v1/admin/account-operations/{id}/retry` | Reprise contrôlée d'une opération |

## 2. Contrat d'erreurs (`CA-ID-INC-18-051`)

Le frontend doit traiter explicitement : `400` validation, `401` JWT absent/invalide/**session non active** (`GAP-SESS-01`), `403` permission refusée ou compte non `ACTIVE`, `404`, `409` conflit/idempotence, `429` anti-abus, `503` dépendance indisponible (fail-closed Security/Keycloak). Payload : `ApiErrorResponse` `{timestamp,status,code,message,path,traceId}` ; négociation `application/problem+json` disponible (`Accept`). Référence : `contrats/errors/catalogue-codes-erreur.md`.

## 3. Opérations asynchrones (`CA-ID-INC-18-056`)

Les flux longs (création d'identité, changements d'email, transitions de cycle de vie,
fichiers) persistentent une `account_operation` avant l'appel distant. Le frontend
ne pollue pas ces endpoints : il consomme le statut porté par la ressource
(`status`, `keycloakSyncStatus`) et, pour l'administration, `GET
/api/v1/admin/account-operations` + `POST .../{id}/retry`. Contrat détaillé :
`contrats/suivi-operations-async.md` (`async-ops-v1.0`).

## 4. Challenges & Step-Up (`CA-ID-INC-18-055`)

Aucun endpoint de challenge/step-up n'est encore exposé (`WP-ID-034..038`,
dépendance `POC-AD-ADV-01..12` Keycloak réel). Le frontend doit déjà traiter `403`
avec code métier et `401` comme refus sec — ne pas improviser de parcours de
réauthentification tant que le contrat n'est pas publié.

## 5. Versionnement (`CA-ID-INC-18-052`)

Préfixe URI `/api/v1` + `info.version` sémantique dans `/api-docs`. Règles de
compatibilité ascendante et dépréciation : `API_CONTRACTS.md` §3-4 et
`contrats/openapi-versioning.md` (`openapi-v1.0`). Le présent document est
versionné dans Git avec le code — tout ajout de route consommée met à jour
l'inventaire §1 **et** `EndpointSecurityCatalog` dans le même commit.

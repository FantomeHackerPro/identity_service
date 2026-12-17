# Graphe de Dépendances — ASPEN Identity Service

## 1. Dépendances internes entre modules Java (graphe acyclique vérifié)

```mermaid
flowchart TD
    CFG[configs & enums]
    INT_SEC[integration/security]
    INT_PM[integration/project]
    INT_NOTIF[integration/notification]
    INT_OBJ[integration/objectstorage]
    AUD[audit]
    KC[keycloak]
    ID[identity]
    ACC[account]
    SES[session]
    PREF[preferences]
    PRO[professional]
    STO[storage]
    DIR[directory]

    ID --> AUD
    ID --> CFG
    ACC --> ID
    ACC --> KC
    ACC --> AUD
    ACC --> INT_SEC
    SES --> ID
    SES --> KC
    SES --> CFG
    PREF --> ID
    PREF --> AUD
    PREF --> INT_NOTIF
    PRO --> ID
    PRO --> PREF
    PRO --> AUD
    STO --> ID
    STO --> ACC
    STO --> PRO
    STO --> AUD
    STO --> INT_OBJ
    DIR --> ID
    DIR --> PRO
    DIR --> PREF
    DIR --> STO
    DIR --> AUD
    DIR --> INT_PM
    DIR --> INT_SEC
```

> Règle invariante (`AGENTS.md §3`) : aucun module n'appelle le `Repository` d'un autre module ; communication exclusivement via les interfaces `Service` ou SPI dans `configs/` (`ActiveAccountChecker`, `SessionLifecycleHook`).

---

## 2. Dépendances entre incréments (`INC-00` → `INC-08`)

```mermaid
flowchart LR
    INC00["INC-00: Baseline technique"] --> INC01["INC-01: Sécurité (P0)"]
    INC01 --> INC02["INC-02: Identité & Profil (P0/P1)"]
    INC01 --> INC03["INC-03: Outbox / Inbox / Sessions / Réconciliation (P0/P1)"]
    INC02 --> INC03
    INC01 --> INC04["INC-04: Step-Up / Recovery / MFA / Fédération (P0/P1/P2)"]
    INC03 --> INC04
    INC01 --> INC05["INC-05: Cycle de vie 3 états & Saga (P0/P1)"]
    INC03 --> INC05
    INC04 --> INC05
    INC02 --> INC06["INC-06: Contrats & OpenAPI/RFC 9457 (P0/P1)"]
    INC05 --> INC06
    INC01 --> INC07["INC-07: Qualité, JaCoCo, Audit & Observabilité (P0/P1)"]
    INC06 --> INC08["INC-08: CI/CD, Docker, Prod & DR (P0/P1)"]
    INC07 --> INC08
```

---

## 3. Dépendances externes (frontières interservices)

| Système externe | Rôle exclusif | Interface côté Identity | Impact si absent / bloquant |
|---|---|---|---|
| **Keycloak** | Authentification, mots de passe, MFA, Identity Brokering Google, sessions natives, émission JWT | `KeycloakAdminService`, `SecurityConfig` (JWKS/Issuer) | Bloque les tests E2E OIDC, POCs `POC-AD-ADV-01..12`, SPI Event Listener |
| **Security Service** | Décisions d'accès (`POST /api/v1/authorization/decisions`), politiques Step-Up/restrictions | `SecurityServiceClient`, `AuthorizationService`, `SecurityDecisionService` | Fail-closed (`503`) en runtime ; contrat Step-Up/restrictions à valider avant `INC-04`/`INC-05` |
| **Project Management Service** | Appartenances org/projet (`POST /api/v1/memberships/verify`), transfert Owner | `ProjectMembershipService` (`integration/project`) | Requis pour gouvernance Owner avant suppression (`LOT-ID-17`) |
| **Notification Service** | Envoi effectif des notifications (inactivité, modifications sensibles, récupération) | `NotificationPreferenceService` (`integration/notification`) | `sync-enabled=false` par défaut ; contrat d'émission événements/notifications requis pour `INC-04`/`INC-05` |
| **Object Storage** | URLs pré-signées upload/download | `ObjectStorageService` (`integration/objectstorage`) | Déjà découplé ; aucune modification requise hors non-régression |
| **Docker Engine (local)** | Testcontainers PostgreSQL 16 pour les 25 classes IT | `AbstractPostgresIntegrationTest` | Bloqué à l'intérieur du sandbox (`AccessDeniedException` sur `\\.\pipe\docker_engine`) |

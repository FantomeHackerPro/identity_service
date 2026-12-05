ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

## **ASPEN** 

# **PRODUCT REQUIREMENTS DOCUMENT** 

## **ASPEN Identity Service — MVP et évolutions progressives** 

_Document autonome de référence pour le lancement du développement_ 

|**Champ**|**Valeur**|
|---|---|
|Produit|ASPEN — Identity Service|
|Type|PRD autonome orienté MVP|
|Version|1.0 — proposition à valider|
|Date|4 décembre 2026|
|Approche|Toutes les entités documentées ; tables créées progressivement|
|Stack|Java 25, Spring Boot, Maven, PostgreSQL, Keycloak|



Document de conception interne du projet ASPEN. 

ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

### **Contrôle du document** 

|**Version**|**Date**|**Description**|**Statut**|
|---|---|---|---|
|||PRD autonome recentré sur les||
|1.0|04/12/2026|fonctionnalités fondamentales du<br>microservice Identity.|À valider|



#### **Conventions** 

- MVP : fonctionnalité indispensable à la première livraison intégrable. 

- V1.x : évolution après stabilisation du MVP. 

- V2+ : fonctionnalité avancée différée. 

- Les attributs et types proposés dans le dictionnaire constituent une conception logique à valider, et non tous des éléments explicitement fixés par le PRD historique. 

### **Sommaire** 

Dans Word, générer la table des matières via Références > Table des matières. Les titres utilisent les styles Word. 

ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

### **PARTIE I — CONTEXTE ET OBJECTIFS** 

#### **1. Présentation du service** 

Identity Service est le microservice ASPEN responsable de l'identité applicative des personnes utilisant la plateforme. Il maintient l'identifiant ASPEN, les informations de profil, les coordonnées utiles, l'état applicatif du compte et les traces des opérations relevant de son périmètre. 

Keycloak reste responsable de l'authentification et des identifiants techniques. Security Service est propriétaire des rôles, permissions et politiques d'autorisation. Project Management Service est propriétaire des organisations, invitations, appartenances et projets. 

#### **2. Objectifs** 

- Fournir une identité ASPEN stable, unique et indépendante de l'identifiant Keycloak. 

- Créer les comptes de manière contrôlée et les associer à Keycloak. 

- Permettre à l'utilisateur authentifié de consulter et modifier les données de profil autorisées. 

- Permettre aux administrateurs autorisés de consulter et gérer le cycle de vie des comptes. 

- Garantir la traçabilité des opérations sensibles. 

- Fournir des API REST versionnées et documentées. 

- Préparer les évolutions sans créer prématurément toutes les tables. 

#### **3. Frontières de responsabilité** 

|**Donnée / responsabilité**|**Propriétaire**|**Rôle d'Identity Service**|
|---|---|---|
|Mot de passe, authentification, émission des tokens|Keycloak|Aucun stockage de secret ; intégration uniquement.|
|Session d'authentification|Keycloak|Ne conserve pas la session ; historique de connexion<br>ultérieur éventuel.|
|Rôles, permissions, politiques|Security Service|Consomme les décisions ; ne modifie pas les rôles.|
|Organisations, invitations, projets, appartenances|Project Management Service|Consultation/coordination via API, sans copie<br>faisant autorité.|
|Notifications persistées et distribuées|Notification Service|Pourra émettre des événements, ne gère pas la boîte<br>de notification.|
|Fichiers binaires|Object Storage|Conserve ultérieurement les métadonnées et<br>références.|



#### **4. Principes directeurs** 

- Chaque service est propriétaire de ses données et règles métier. 

- Aucune jointure SQL ni clé étrangère physique entre bases de microservices. 

- Échanges interservices REST/JSON versionnés pour le MVP. 

- Aucune transaction distribuée entre PostgreSQL et les systèmes externes. 

- Les opérations rejouables sont idempotentes. 

- Validation JWT, autorisation explicite, validation des entrées et journalisation sans secrets. 

### **PARTIE II — PÉRIMÈTRE FONCTIONNEL** 

#### **5. Fonctionnalités MVP** 

|**ID**|**Fonctionnalité**|**Comportement attendu**|**Priorité**|
|---|---|---|---|
|MVP-01|Création administrative|Créer une identité et déclencher la<br>création du compte Keycloak.|Must|
|MVP-02|Association Keycloak|Enregistrer le Keycloak user ID sans<br>stocker de mot de passe.|Must|
|MVP-03|Activation|Passer à ACTIVE après confirmation<br>de vérification email.|Must|
|MVP-04|Mon profil|Consulter son profil via /me.|Must|
|MVP-05|Modification profil|Modifier les champs personnels<br>autorisés ; email séparé.|Must|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|MVP-06|Administration|Rechercher et consulter les comptes<br>dans le périmètre autorisé.|Must|
|---|---|---|---|
|MVP-07|Cycle de vie|Suspension, réactivation,<br>désactivation et réactivation.|Must|
|MVP-08|Audit|Tracer création, changements d'état et<br>opérations sensibles.|Must|
|MVP-09|Opérations|Suivre opérations interservices,<br>tentatives et idempotence.|Must|
|MVP-10|API|API documentée, versionnée, erreurs<br>homogènes.|Must|



#### **6. Fonctionnalités reportées** 

|**Version**|**Fonctionnalités**|
|---|---|
|V1.x|Préférences avancées, profil professionnel, expériences, compétences, langues,<br>diplômes, certifications, liens, disponibilités, visibilité par champ, fichiers de<br>profil.|
|V1.x / V2|Annuaire professionnel avancé, historique de connexion, événements de<br>sécurité détaillés, notifications d'événements.|
||Comptes invités complets, comptes techniques avancés, fusion d'identités, MFA|
|V2+|piloté depuis ASPEN, détection avancée d'inactivité, exports et administration<br>avancée.|



Les fonctionnalités différées restent décrites dans le modèle cible, mais leurs tables ne sont créées que lorsque l'incrément correspondant est approuvé. 

#### **7. Acteurs du MVP** 

|**Acteur**|**Responsabilité**|
|---|---|
|Utilisateur ASPEN|Consulter son identité et modifier ses champs autorisés.|
|Administrateur central|Créer, consulter et administrer les identités selon les permissions.|
|Administrateur d'organisation|Administrer les comptes dans le périmètre organisationnel explicitement<br>autorisé.|
|Keycloak|Authentifier, gérer mots de passe, vérifier email, émettre/révoquer sessions et<br>tokens.|
|Security Service|Fournir les décisions d'autorisation.|
|Project Management Service|Fournir les informations d'organisation/invitation nécessaires.|



### **PARTIE III — EXIGENCES FONCTIONNELLES** 

#### **8. Identité et création** 

|**ID**|**Exigence**|**Critère d'acceptation**|
|---|---|---|
|IDM-FR-001|Chaque identité possède un UUID ASPEN unique et<br>immuable.|Aucun doublon d'identifiant.|
|IDM-FR-002|Chaque compte lié possède un keycloakUserId<br>distinct.|L'identifiant Keycloak est persisté après création.|
|IDM-FR-003|L'email est normalisé avant contrôle d'unicité.|Les variantes de casse/espaces suivent une règle<br>documentée.|
|IDM-FR-004|La création est réservée à un acteur autorisé.|Absence de USER_CREATE : refus.|
|IDM-FR-005|La création coordonne Keycloak et PostgreSQL.|État cohérent ou opération récupérable enregistrée.|
|IDM-FR-006|Le compte commence PENDING_VERIFICATION.|Activation uniquement après confirmation.|
|IDM-FR-007|Aucun mot de passe n'est stocké dans Identity.|Aucun champ, log ou événement ne contient le<br>secret.|



#### **9. Profil utilisateur** 

|**ID**|**Exigence**|**Critère d'acceptation**|
|---|---|---|
|IDM-FR-010|L'utilisateur consulte son profil via /me.|Identité résolue à partir du claim sub du JWT validé.|
|IDM-FR-011|L'utilisateur modifie prénom, nom et téléphone<br>autorisés.|Champs techniques ou interdits rejetés/ignorés.|
|IDM-FR-012|Le changement d'email utilise un workflow distinct<br>Keycloak.|Nouvelle adresse non vérifiée avant confirmation.|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

||ASPE|N|PRODUCT REQUIREMENTS DOCUMENT|
|---|---|---|
|IDM-FR-013|La consultation d'une identité tierce exige<br>permission.|Accès non autorisé refusé selon politique.|
|IDM-FR-014|Les réponses n'exposent pas les champs internes.|DTO limités aux données autorisées.|



#### **10. Cycle de vie** 

|**État**|**Signification**|**Accès**|
|---|---|---|
|PENDING_VERIFICATION|Compte créé, email non vérifié.|Fonctions applicatives normales bloquées.|
|ACTIVE|Compte activé.|Selon permissions.|
|SUSPENDED|Blocage temporaire.|Bloqué ; rôles et appartenances restent chez leurs<br>propriétaires.|
|DISABLED|Désactivation administrative.|Bloqué jusqu'à réactivation.|
|DELETED|Suppression logique et période degrâce à définir.|Bloqué ; restauration selon permission.|
|ANONYMIZED|Données personnelles anonymisées.|Compte personnel non utilisable.|



EXPIRED et REVOKED sont réservés aux comptes invités et ne font pas partie des états généraux du MVP. 

|**ID**|**Exigence**|**Critère d'acceptation**|
|---|---|---|
|IDM-FR-020|Suspension avec motif par administrateur autorisé.|Transition et acteur historisés.|
|IDM-FR-021|Réactivation avec permission dédiée.|Anciennes sessions Keycloak non restaurées.|
|IDM-FR-022|Désactivation puis réactivation administratives.|Chaque transition auditée.|
|IDM-FR-023|Suppression logique sans effacement physique<br>implicite.|Politique de grâce et rétention confirmées avant<br>activation.|
|IDM-FR-024|Révocation des sessions Keycloak lors des états qui<br>l'exigent.|Échec de révocation suivi comme opération<br>récupérable.|



#### **11. Administration minimale** 

- Liste paginée des identités avec filtres statut, type de compte et email selon permission. 

- Consultation du détail administratif. 

- Création de compte avec contrôle USER_CREATE. 

- Suspension, réactivation, désactivation et réactivation selon permissions dédiées. 

- Consultation et relance contrôlée des opérations techniques récupérables. 

- Aucune modification de rôles ou permissions depuis Identity Service. 

#### **12. Audit et opérations** 

- Tracer création, changement d'état, changement d'email initié, modification administrative et relance. 

- Conserver actorId, action, cible, date, correlationId et résultat. 

- Ne jamais journaliser mots de passe, tokens, secrets ou données de vérification. 

- Suivre chaque opération externe avec identifiant, clé d'idempotence, tentatives, dates et statut. 

- Rétention d'audit configurable ; trois ans était la proposition du PRD initial, à confirmer juridiquement. 

### **PARTIE IV — ARCHITECTURE TECHNIQUE** 

#### **13. Technologies** 

|**Composant**|**Technologie**|**Usage**|
|---|---|---|
|Langage|Java 25|Langage du service.|
|Framework|SpringBoot compatible Java 25|Application/API.|
|Build|Maven|Dépendances et packaging.|
|Base|PostgreSQL|identity_db.|
|ORM|SpringData JPA / Hibernate|Persistance.|
|Migrations|Flyway|Versionnement schéma.|
|Authentification|Keycloak / OIDC|Authentification technique.|
|Sécurité|SpringSecurity OAuth2 Resource Server|Validation JWT.|
|Validation|Jakarta Validation|Validation DTO.|
|Mapping|MapStruct|DTO et modèle.|
|Documentation|Springdoc OpenAPI|Contrats API.|
|Observabilité|Actuator + Micrometer|Health et métriques.|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

||ASPEN||PRODUCT REQUIREMENTS DOCUMENT|
|---|---|---|
|Tests|JUnit 5, Mockito, Testcontainers|Tests unitaires/intégration.|
|Qualité|JaCoCo, Spotless|Couverture/formatage.|
|Conteneurs|Docker / Compose|Environnement reproductible.|



Les versions exactes des dépendances seront fixées dans le pom.xml après vérification de leur compatibilité mutuelle. Ne pas choisir indépendamment des versions Spring Boot, Spring Security et bibliothèques. 

#### **14. Architecture en couches** 

|**Couche**|**Responsabilité**|**Composants**|
|---|---|---|
|Presentation|Entrée/sortie HTTP.|REST controllers, DTO, validation.|
|Application|Orchestration des cas d'utilisation.|Use cases, services applicatifs, transactions.|
|Business|Règles métier.|Modèle, transitions d'état, services métier.|
|Persistence|Accès aux données.|Entités JPA, repositories, adaptateurs PostgreSQL.|
|Integration|Communication externe.|Clients Keycloak, Security Service, PM Service.|
|Shared|Transverse.|Configuration, exceptions, sécurité, logging,<br>correlation ID.|



#### **15. Modules internes** 

|**Module**|**MVP ?**|**Responsabilité**|
|---|---|---|
|identity|Oui|Identité ASPEN, profil et coordonnées de base.|
|account|Oui|Création, activation, suspension, désactivation et<br>cycle de vie.|
|keycloak|Oui|Admin API, OIDC, synchronisation et révocation.|
|audit|Oui|Journal métier des opérations sensibles.|
|preferences|Minimal|Langue simple si nécessaire.|
|professional|Non|Compétences, expérience, certifications, éducation.|
|directory|Non|Recherche professionnelle multicritère.|
|session|Non|Historique de connexion ; sessions réelles dans<br>Keycloak.|
|storage|Non|Métadonnées de fichiers et Object Storage.|



Chaque module contrôle ses règles et repositories. Les autres modules utilisent ses interfaces applicatives, jamais ses repositories directement. 

#### **16. Organisation de packages indicative** 

com.aspen.identity : shared (config, security, exception, logging) ; identity (presentation, application, business, persistence) ; account (presentation, application, business, persistence) ; keycloak (client, dto, configuration) ; audit (application, business, persistence) ; integration (securityclient, projectclient). 

#### **17. Workflow Keycloak** 

1. Identity Service reçoit une demande de création autorisée. 

2. Il valide les données et l'unicité locale de l'email. 

3. Il crée le compte Keycloak via Admin API avec un compte technique aux privilèges minimaux. 

4. Il récupère le Keycloak user ID et crée le profil ASPEN PENDING_VERIFICATION. 

5. Keycloak gère l'envoi et le processus de vérification email. 

6. Un mécanisme fiable de confirmation (événement Keycloak ou vérification contrôlée) permet de passer l'identité à ACTIVE. 

La transaction PostgreSQL ne couvre pas Keycloak. Si Keycloak réussit mais l'écriture locale échoue, l'opération doit être retrouvable et réconciliable. Un appel HTTP et une transaction SQL ne forment pas une transaction atomique. 

#### **18. Intégrations** 

|**Service**|**Échange**|**Règle**|
|---|---|---|
|Security Service|Décision d'autorisation.|Autorité des rôles et permissions.|
|Project Management Service|Validation d'invitation ou association<br>organisationnelle si le workflow MVP le requiert.|Aucune écriture directe dans project_db.|
|Keycloak|Admin API et OIDC.|Aucun mot de passe utilisateur dans identity_db.|
|Notification Service|Événements de sécurité futurs.|Pas de gestion des notifications persistées dans<br>Identity.|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

#### **19. Sécurité** 

- Valider signature, issuer, audience, expiration et claims nécessaires du JWT. 

- Un JWT valide n'est pas une autorisation suffisante. 

- Vérifier les permissions Security Service pour toute opération administrative/sensible. 

- Appliquer le moindre privilège aux comptes techniques. 

- Protéger les secrets via configuration sécurisée ; jamais dans Git. 

- Utiliser HTTPS hors environnements locaux isolés. 

- Empêcher mass assignment ; limiter strictement les champs modifiables. 

- Ne pas exposer les détails internes d'exception. 

- Paginer et borner les recherches. 

- Ne jamais journaliser Authorization, tokens, mots de passe ou secrets. 

#### **20. Erreurs et fiabilité** 

- @RestControllerAdvice centralise les erreurs : timestamp, status, code, message, path, traceId. 

- Codes HTTP cohérents : 400 validation, 401 authentification, 403 autorisation, 404 absent, 409 conflit, 503 dépendance indisponible, 500 inattendu. 

- Timeouts explicites pour appels externes. 

- Retries bornés avec backoff uniquement sur erreurs transitoires ; pas de rejeu aveugle. 

- AccountOperation suit les opérations non terminées et permet leur reprise contrôlée. 

### **PARTIE V — MODÈLE DE DONNÉES** 

#### **21. Stratégie progressive** 

Toutes les entités cibles sont documentées ici. Seules les tables requises par le MVP sont créées au premier déploiement. Chaque fonctionnalité ultérieure apporte ses migrations Flyway au moment de son implémentation. 

- Base dédiée identity_db, administrée uniquement par Identity Service. 

- Clés primaires UUID ; dates en UTC avec TIMESTAMPTZ. 

- Noms SQL snake_case ; noms Java PascalCase/camelCase. 

- created_at et updated_at sur les tables modifiables. 

- Contraintes NOT NULL, UNIQUE et CHECK explicites. 

- Aucune FK vers les bases d'autres microservices. 

#### **22. Tables à créer au MVP** 

|**Table**|**But**|**Statut**|
|---|---|---|
|user_identity|Identité ASPEN et liaison Keycloak.|MVP|
|user_contact|Coordonnées complémentaires si téléphone séparé.|MVP|
|account_lifecycle_history|Historique des transitions de statut.|MVP|
|account_operation|Suivi des workflows et opérations interservices.|MVP|
|audit_entry|Traçabilité des actions sensibles.|MVP|
|user_preferences|Préférences minimales si besoin confirmé.|Option MVP|



#### **23. Dictionnaire des entités MVP** 

##### **UserIdentity / user_identity** 

|**Attribut**|**Type proposé**|**Contraintes**|**Description**|
|---|---|---|---|
|id|UUID|PK, NOT NULL|Identifiant ASPEN immuable.|
|keycloak_user_id|VARCHAR(100)|UNIQUE, NOT NULL après liaison|Identifiant technique Keycloak.|
|email|VARCHAR(320)|NOT NULL, UNIQUE normalisé|Email de contact/connexion,<br>vérification gérée par Keycloak.|
|email_verified|BOOLEAN|NOT NULL DEFAULT FALSE|Vérification confirmée.|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|first_name|VARCHAR(100)|NOT NULL|Prénom.|
|---|---|---|---|
|last_name|VARCHAR(100)|NOT NULL|Nom.|
|phone_number|VARCHAR(30)|NULL|Téléphone si non externalisé dans<br>UserContact.|
|status|VARCHAR(30)|NOT NULL|PENDING_VERIFICATION, ACTIVE,<br>SUSPENDED, DISABLED, DELETED,<br>ANONYMIZED.|
|account_type|VARCHAR(30)|NOT NULL DEFAULT STANDARD|Type de compte.|
|created_at|TIMESTAMPTZ|NOT NULL|Création UTC.|
|updated_at|TIMESTAMPTZ|NOT NULL|Dernière modification.|
|deleted_at|TIMESTAMPTZ|NULL|Suppression logique.|
|anonymized_at|TIMESTAMPTZ|NULL|Anonymisation.|



##### **UserContact / user_contact** 

|**Attribut**|**Type proposé**|**Contraintes**|**Description**|
|---|---|---|---|
|id|UUID|PK|Identifiant coordonnée.|
|user_id|UUID|FK locale NOT NULL|Identité propriétaire.|
|contact_type|VARCHAR(30)|NOT NULL|PHONE, ALTERNATE_EMAIL ou type<br>approuvé.|
|contact_value|VARCHAR(320)|NOT NULL|Valeur.|
|is_primary|BOOLEAN|DEFAULT FALSE|Coordonnée principale.|
|verified_at|TIMESTAMPTZ|NULL|Date de vérification éventuelle.|
|created_at|TIMESTAMPTZ|NOT NULL|Création.|
|updated_at|TIMESTAMPTZ|NOT NULL|Modification.|



##### **AccountLifecycleHistory / account_lifecycle_history** 

|**Attribut**|**Type proposé**|**Contraintes**|**Description**|
|---|---|---|---|
|id|UUID|PK|Identifiant événement.|
|user_id|UUID|FK locale NOT NULL|Identité concernée.|
|previous_status|VARCHAR(30)|NULL à la création|État précédent.|
|new_status|VARCHAR(30)|NOT NULL|Nouvel état.|
|reason|VARCHAR(500)|NULL/selon transition|Motif.|
|changed_by|VARCHAR(150)|NOT NULL|Acteur ou service initiateur.|
|changed_at|TIMESTAMPTZ|NOT NULL|Date UTC.|
|correlation_id|VARCHAR(100)|NULL|Corrélation.|



##### **AccountOperation / account_operation** 

|**Attribut**|**Type proposé**|**Contraintes**|**Description**|
|---|---|---|---|
|id|UUID|PK|Identifiant opération.|
|user_id|UUID|FK locale nullable|Identité concernée.|
|operation_type|VARCHAR(60)|NOT NULL|CREATE_IDENTITY, LINK_KEYCLOAK,<br>REVOKE_SESSIONS, etc.|
|target_system|VARCHAR(60)|NOT NULL|KEYCLOAK, SECURITY_SERVICE,<br>PROJECT_SERVICE.|
|status|VARCHAR(20)|NOT NULL|PENDING, PROCESSING,<br>COMPLETED, FAILED, CANCELLED.|
|attempt_count|INTEGER|DEFAULT 0|Nombre de tentatives.|
|idempotency_key|VARCHAR(150)|Unique selon portée|Clé anti-double traitement.|
|correlation_id|VARCHAR(100)|NULL|Corrélation.|
|last_error_code|VARCHAR(100)|NULL|Code expurgé.|
|last_error_message|VARCHAR(500)|NULL|Résumé sans secret.|
|created_at|TIMESTAMPTZ|NOT NULL|Création.|
|updated_at|TIMESTAMPTZ|NOT NULL|Mise à jour.|
|next_retry_at|TIMESTAMPTZ|NULL|Prochaine tentative.|
|completed_at|TIMESTAMPTZ|NULL|Fin.|



##### **AuditEntry / audit_entry** 

|**Attribut**|**Type proposé**|**Contraintes**|**Description**|
|---|---|---|---|
|id|UUID|PK|Identifiant audit.|
|actor_id|VARCHAR(150)|NOT NULL|Sujet de l'acteur.|
|actor_type|VARCHAR(30)|NOT NULL|USER, SERVICE, SYSTEM.|
|action|VARCHAR(100)|NOT NULL|Action métier.|
|target_type|VARCHAR(80)|NOT NULL|Type de cible.|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|target_id|VARCHAR(150)|NOT NULL|Identifiant cible.|
|---|---|---|---|
|result|VARCHAR(20)|NOT NULL|SUCCESS ou FAILURE.|
|reason|VARCHAR(500)|NULL|Motif.|
|before_data|JSONB|NULL, filtré|État précédent expurgé.|
|after_data|JSONB|NULL, filtré|État après expurgé.|
|correlation_id|VARCHAR(100)|NULL|Corrélation.|
|created_at|TIMESTAMPTZ|NOT NULL|Date UTC.|



##### **UserPreferences / user_preferences** 

|**Attribut**|**Type proposé**|**Contraintes**|**Description**|
|---|---|---|---|
|id|UUID|PK|Identifiant préférences.|
|user_id|UUID|FK locale UNIQUE|Une ligne par identité.|
|preferred_language|VARCHAR(10)|DEFAULT fr|Langue préférée.|
|timezone|VARCHAR(60)|NULL|Fuseau IANA.|
|created_at|TIMESTAMPTZ|NOT NULL|Création.|
|updated_at|TIMESTAMPTZ|NOT NULL|Modification.|



#### **24. Dictionnaire des entités différées** 

##### **UserFieldVisibility** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|field_name|VARCHAR(80)|NOT NULL|
|visibility|VARCHAR(20)|PRIVATE / ORGANIZATION / PROJECT|
|created_at|TIMESTAMPTZ|NOT NULL|
|updated_at|TIMESTAMPTZ|NOT NULL|



##### **UserProfessionalProfile** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|UNIQUE, FK locale|
|headline|VARCHAR(180)|NULL|
|summary|TEXT|NULL|
|city|VARCHAR(100)|NULL|
|country_code|CHAR(2)|NULL|
|created_at|TIMESTAMPTZ|NOT NULL|
|updated_at|TIMESTAMPTZ|NOT NULL|



##### **Skill** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|name|VARCHAR(120)|UNIQUE|
|category|VARCHAR(80)|NULL|
|is_custom|BOOLEAN|DEFAULT FALSE|
|created_at|TIMESTAMPTZ|NOT NULL|



##### **UserSkill** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|skill_id|UUID|FK locale|
|proficiency_level|VARCHAR(20)|BEGINNER/INTERMEDIATE/ADVANCED/EXPERT|



##### **UserProfessionalExperience** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|company|VARCHAR(180)|NOT NULL|
|---|---|---|
|position|VARCHAR(180)|NOT NULL|
|contract_type|VARCHAR(30)|NULL|
|location|VARCHAR(150)|NULL|
|description|TEXT|NULL|
|start_date|DATE|NOT NULL|
|end_date|DATE|NULL|
|is_current|BOOLEAN|DEFAULT FALSE|



##### **Certification** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|name|VARCHAR(180)|NOT NULL|
|issuer|VARCHAR(180)|NOT NULL|
|credential_id|VARCHAR(180)|NULL|
|credential_url|TEXT|NULL|
|issue_date|DATE|NULL|
|expiry_date|DATE|NULL|
|verification_status|VARCHAR(20)|DECLARED/PENDING/VERIFIED/REJECTED/EXPIRED|
|profile_file_id|UUID|référence locale nullable|



##### **UserEducation** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|institution|VARCHAR(180)|NOT NULL|
|qualification|VARCHAR(180)|NOT NULL|
|field_of_study|VARCHAR(180)|NULL|
|start_date|DATE|NULL|
|end_date|DATE|NULL|
|status|VARCHAR(20)|COMPLETED/IN_PROGRESS/OTHER|



##### **Language** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|code|VARCHAR(10)|UNIQUE|
|name|VARCHAR(100)|NOT NULL|



##### **UserLanguage** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|language_id|UUID|FK locale|
|proficiency_level|VARCHAR(20)|BEGINNER à NATIVE|



##### **UserAvailabilityHistory** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|status|VARCHAR(30)|AVAILABLE/BUSY/UNAVAILABLE/OPEN_TO_OPPORTUNITIES|
|valid_from|DATE|NOT NULL|
|valid_until|DATE|NULL|
|created_at|TIMESTAMPTZ|NOT NULL|



##### **UserProfessionalLink** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

|||ASPEN|PRODUCT REQUIREMENTS DOCUMENT|
|---|---|---|
|link_type|VARCHAR(30)|NOT NULL|
|url|TEXT|NOT NULL|
|visibility|VARCHAR(20)|NULL|



##### **UserSessionHistory** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|connected_at|TIMESTAMPTZ|NOT NULL|
|ip_address|INET|NULL, sensible|
|user_agent|VARCHAR(500)|NULL|
|event_type|VARCHAR(30)|NULL|



##### **LoginSecurityEvent** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale nullable|
|event_type|VARCHAR(60)|NOT NULL|
|severity|VARCHAR(20)|NOT NULL|
|occurred_at|TIMESTAMPTZ|NOT NULL|
|source|VARCHAR(60)|NULL|
|correlation_id|VARCHAR(100)|NULL|



##### **GuestAccountProfile** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|UNIQUE, FK locale|
|valid_until|TIMESTAMPTZ|NOT NULL|
|grace_period_until|TIMESTAMPTZ|NULL|
|guest_status|VARCHAR(20)|INVITED/PENDING_VERIFICATION/ACTIVE/EXPIRED/REVOKED/SUSPENDED|



##### **ServiceAccountMetadata** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|external_id|VARCHAR(150)|UNIQUE|
|owner|VARCHAR(150)|NOT NULL|
|status|VARCHAR(30)|NOT NULL|
|description|TEXT|NULL|
|created_at|TIMESTAMPTZ|NOT NULL|



##### **ProfileFile** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|user_id|UUID|FK locale|
|storage_key|VARCHAR(500)|NOT NULL|
|file_type|VARCHAR(80)|NOT NULL|
|original_name|VARCHAR(255)|NOT NULL|
|mime_type|VARCHAR(120)|NOT NULL|
|size_bytes|BIGINT|NOT NULL|
|verification_status|VARCHAR(20)|NULL|
|created_at|TIMESTAMPTZ|NOT NULL|



##### **AccountMergeRecord** 

|**Attribut**|**Type proposé**|**Contraintes / remarque**|
|---|---|---|
|id|UUID|PK|
|source_identity_id|UUID|référence identity locale|
|target_identity_id|UUID|référence identity locale|
|status|VARCHAR(30)|NOT NULL|
|approved_by|JSONB|NULL|



ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|reason|VARCHAR(500)|NOT NULL|
|---|---|---|
|created_at|TIMESTAMPTZ|NOT NULL|
|completed_at|TIMESTAMPTZ|NULL|



#### **25. Relations et contraintes** 

- UserIdentity 1—N UserContact, AccountLifecycleHistory, AccountOperation, ProfileFile, UserFieldVisibility, 

UserProfessionalExperience, Certification, UserEducation, UserAvailabilityHistory, UserProfessionalLink, UserSessionHistory et LoginSecurityEvent. 

- UserIdentity 1—1 UserPreferences et UserProfessionalProfile si activés. 

- UserIdentity N—N Skill via UserSkill ; UserIdentity N—N Language via UserLanguage. 

- AccountMergeRecord référence deux identités : source et cible. 

- AuditEntry référence acteur et cible par identifiants logiques, pas nécessairement par FK. 

- Aucune FK vers organisations, appartenances, rôles ou permissions des autres services. 

- UNIQUE sur email normalisé et keycloak_user_id lorsqu'il est renseigné. 

- Index sur status, email et dates selon les requêtes réellement utilisées. 

- UNIQUE user_id sur UserPreferences et UserProfessionalProfile. 

- Index (user_id, changed_at) sur account_lifecycle_history. 

- Index (status, next_retry_at) sur account_operation. 

- Index (target_type, target_id, created_at) sur audit_entry. 

- CHECK attempt_count >= 0 ; contrôle des transitions dans la couche métier. 

### **PARTIE VI — API ET CONTRATS** 

#### **26. Conventions API** 

- Base path /api/v1 ; JSON ; dates ISO-8601 UTC ; UUID pour les identifiants ASPEN. 

- Pagination page, size, sort avec taille maximale serveur. 

- PATCH pour modification partielle ; DTO séparés pour création, modification et réponse. 

- Erreurs structurées avec code stable et traceId ; OpenAPI versionné. 

#### **27. Endpoints MVP proposés** 

|**Méthode**|**Endpoint**|**Usage**|**Accès**|
|---|---|---|---|
|POST|/api/v1/identities|Créer identité et workflow Keycloak.|USER_CREATE|
|GET|/api/v1/identities/me|Consulter son profil.|Utilisateur authentifié|
|PATCH|/api/v1/identities/me|Modifier champs autorisés.|Utilisateur authentifié|
|PATCH|/api/v1/identities/me/email|Initier changement email Keycloak.|Utilisateur authentifié|
|GET|/api/v1/identities/{id}|Consulter identité.|Permission dédiée|
|GET|/api/v1/admin/identities|Lister/rechercher identités.|Permission admin|
|POST|/api/v1/admin/identities/{id}/suspension|Suspendre compte.|USER_SUSPEND|
|POST|/api/v1/admin/identities/{id}/reactivation|Réactiver compte.|USER_ENABLE|
|POST|/api/v1/admin/identities/{id}/disable|Désactiver compte.|USER_DISABLE|
|GET|/api/v1/admin/account-operations|Consulter opérations.|Permission admin|
|POST|/api/v1/admin/account-<br>operations/{id}/retry|Relancer opération récupérable.|Permission dédiée|



Les chemins et verbes sont des propositions à figer avec Security Service et Project Management Service avant développement. 

#### **28. Contrat de création et erreurs** 

La requête de création accepte email, firstName, lastName, téléphone optionnel et type de compte autorisé. Le client ne fournit jamais keycloakUserId, status, createdAt, rôles ou permissions. La réponse retourne identityId, status=PENDING_VERIFICATION et operationId ; aucun secret Keycloak. 

|**HTTP**|**Code indicatif**<br>**Situation**|
|---|---|
|400|VALIDATION_ERROR<br>Données invalides.|
|401|AUTHENTICATION_REQUIRED<br>JWT absent/invalide/expiré.|
||ASPEN Identity Service • PRD MVP autonome • Version 1.0|



ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|403|PERMISSION_DENIED|Permission insuffisante.|
|---|---|---|
|404|IDENTITY_NOT_FOUND|Identité absente ou masquée.|
|409|EMAIL_ALREADY_EXISTS /<br>INVALID_STATE_TRANSITION|Conflit métier.|
|502/503|DEPENDENCY_UNAVAILABLE|Dépendance indisponible.|
|500|INTERNAL_ERROR|Erreur inattendue, sans détails internes.|



### **PARTIE VII — QUALITÉ, TESTS ET EXPLOITATION** 

#### **29. Stratégie de tests** 

|**Niveau**|**Outils**|**Tests attendus**|
|---|---|---|
|Unitaires|JUnit 5, Mockito|Validation, transitions d'état, règles métier,<br>permissions simulées.|
|Persistance|Testcontainers PostgreSQL|Repositories, contraintes, Flyway, transactions.|
|Intégration|Spring Boot Test, WireMock ou équivalent|API + PostgreSQL + dépendances simulées.|
|Contrats|OpenAPI / tests contractuels|Compatibilité API et clients interservices.|
|Sécurité|Spring Security Test|JWT absent/invalide, issuer/audience, accès interdit,<br>privilèges.|
|Non-régression|Suite automatisée|Création, activation, profil, cycle de vie.|



#### **30. Critères de sortie MVP** 

- Compte créé par acteur autorisé et lié à Keycloak. 

- Vérification email reflétée correctement dans le statut ASPEN. 

- Utilisateur actif consulte et modifie son profil autorisé. 

- Compte suspendu/désactivé bloqué sur endpoints protégés. 

- Opérations sensibles auditées sans secrets. 

- Pannes externes traçables et récupérables sans doublon. 

- API documentées et tests automatisés réussis. 

- Migrations reproductibles depuis base vide. 

- Logs et métriques permettent le diagnostic par correlationId. 

#### **31. Observabilité** 

- Actuator health pour application et dépendances. 

- Logs structurés : timestamp, niveau, service, traceId, code opération. 

- Métriques : taux d'erreur, latence, disponibilité DB, appels Keycloak, opérations échouées. 

- Aucune donnée personnelle excessive ou secret dans les logs. 

- Endpoints de management protégés. 

#### **32. Configuration et déploiement** 

- Profils local, test et production. 

- Configuration externalisée ; secrets injectés de façon sécurisée. 

- Docker Compose pour environnement de développement reproductible quand la phase conteneurisation commence. 

- PostgreSQL non exposé publiquement en production ; réseau privé. 

- Utilisateur DB applicatif à privilèges limités. 

- Flyway seule voie de modification du schéma partagé ; ddl-auto=validate en production. 

- Sauvegardes et tests de restauration à définir avant production. 

#### **33. Bonnes pratiques de développement** 

7. Branches courtes, commits atomiques et branche principale protégée. 

8. Compilation, tests et formatage obligatoires avant fusion. 

9. Ne jamais committer .env, secrets, certificats privés ou tokens. 

10. DTO distincts pour création, modification et réponse ; jamais d'entité JPA dans l'API. 

ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

11. Règles métier hors contrôleurs et repositories. 

12. @Transactional au niveau du cas d'utilisation lorsque nécessaire. 

13. Éviter appels réseau pendant transaction SQL longue ; persister les étapes du workflow. 

14. Éviter N+1, EAGER systématique et relations bidirectionnelles inutiles. 

15. Une migration Flyway par évolution ; ne pas réécrire une migration déjà appliquée. 

16. Documenter décisions techniques et changements de contrat. 

17. Ne pas introduire Redis, Kafka, RabbitMQ ou Kubernetes dans le MVP sans besoin démontré. 

### **PARTIE VIII — PLAN DE RÉALISATION** 

#### **34. Incréments proposés** 

|**Incrément**|**Livrable**|**Validation**|
|---|---|---|
|I0 — Fondations|Spring Boot, Maven, PostgreSQL, Flyway, config,<br>OpenAPI, erreurs.|Application démarre, migration et health check<br>passent.|
|I1 — Identité|UserIdentity, création locale contrôlée, /me, DTO et<br>validation.|Tests identité et persistance passent.|
|I2 — Keycloak|Création Keycloak, liaison ID, vérification email,<br>gestion erreurs/opérations.|Parcours nominal et pannes simulées maîtrisés.|
|I3 — Profil|Consultation/modification profil, coordonnées,<br>changement email séparé.|Tests propriétaire et validation passent.|
|I4 — Administration|Liste, détails, suspension, désactivation,<br>réactivation.|Permissions et transitions vérifiées.|
|I5 — Audit et intégration|Audit, appels Security/PM requis, idempotence.|Tests de contrat et résilience passent.|
|I6 — Stabilisation|Sécurité, documentation, métriques, packaging.|Critères de sortie MVP satisfaits.|



#### **35. Livrables attendus** 

- Code source du dépôt aspen-identity-service. 

- PRD MVP validé et matrice exigences/critères/tests. 

- Modèle conceptuel complet et dictionnaire de données. 

- Migrations Flyway correspondant aux seules tables livrées. 

- Spécification OpenAPI. 

- Tests automatisés et rapport de couverture. 

- Documentation de configuration/exécution locale. 

- Contrats d'intégration Keycloak, Security Service et Project Management Service. 

#### **36. Risques et décisions à arbitrer** 

|**Sujet**|**Question / risque**|**Décision àprendre**|
|---|---|---|
|Vérification email|Comment Identity reçoit une confirmation fiable de<br>Keycloak ?|Événement Keycloak, webhook ou vérification<br>contrôlée.|
|Création partielle|Keycloak créé mais écriture PostgreSQL échouée.|Stratégie de réconciliation/compensation.|
|Permissions admin|Contrat Security Service non figé.|Endpoints, claims, permissions et périmètre.|
|Association organisation|PM Service possède les memberships.|Le MVP Identity déclenche-t-il l'association ou est-<br>ellegérée séparément ?|
|Email unique|Normalisation et changements d'email.|Règles de canonicalisation et synchronisation.|
|Suppression|Période de grâce et anonymisation.|Durées et obligations de conservation.|
|Téléphone|Répartition UserIdentity / UserContact.|Choisir une seule source de vérité.|
|Versions techniques|Compatibilité Java 25 / SpringBoot.|Fixer les versions exactes au démarrage.|



#### **37. Gouvernance du PRD** 

Toute évolution est enregistrée avec un identifiant, priorité, statut (proposé, validé, implémenté, testé), version cible, propriétaire, critère d'acceptation et tests associés. Les décisions non validées restent marquées comme propositions. 

### **ANNEXE A — MATRICE DE TRAÇABILITÉ MVP** 

**<mark>Module</mark>** 

**<mark>Exigences</mark>** 

**<mark>API / composant</mark>** 

**<mark>Tests</mark>** 

ASPEN Identity Service • PRD MVP autonome • Version 1.0 

ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT 

|IDM-FR-001 à 007|identity/account/keycloak|POST /identities|Création, unicité email, Keycloak<br>indisponible, compensation.|
|---|---|---|---|
|IDM-FR-010 à 014|identity|GET/PATCH /identities/me|Propriétaire, JWT invalide, champs<br>interdits.|
|IDM-FR-020 à 024|account/keycloak/audit|Endpoints admin cycle de vie|Transitions, permission, révocation<br>sessions.|
|Administration minimale|identity/account|/admin/identities|Pagination, scope admin, filtrage.|
|Audit et opérations|audit/account|/admin/account-operations|Audit sans secrets, idempotence,<br>retry.|



### **ANNEXE B — GLOSSAIRE** 

|**Terme**|**Définition**|
|---|---|
|Identité ASPEN|Enregistrement applicatif détenu par Identity Service.|
|Keycloak User ID|Identifiant technique du comptegéré par Keycloak.|
|JWT|Jeton signé portant des claims d'identité et d'autorisation.|
|MVP|Première version livrable contenant les fonctions essentielles.|
|Idempotence|Une opération rejouée ne produit pas plusieurs effets métier.|
|Audit|Trace métier des actions significatives et de leur résultat.|
|Réconciliation|Traitement restaurant la cohérence après une opération partielle.|
|Référence externe|Identifiant d'une ressource possédée par un autre service, sans FK SQL<br>interservices.|



### **ANNEXE C — NOTE DE VALIDATION** 

Ce document est une proposition de PRD autonome pour lancer le développement du MVP Identity Service. Les attributs et types du dictionnaire sont des propositions de conception logique à valider ; ils ne sont pas tous explicitement définis dans le PRD historique. Les tables différées sont documentées pour préparer l'évolution, mais ne doivent être créées qu'au moment de l'incrément correspondant. 

Les décisions relatives à la vérification email, aux permissions, à l'association organisationnelle, aux durées de rétention et à la suppression doivent être confirmées avec les responsables des services concernés avant implémentation. 

ASPEN Identity Service • PRD MVP autonome • Version 1.0 


**ASPEN** 

# PRODUCT REQUIREMENTS DOCUMENT 

## **Identity Service — Nouvelles fonctionnalités uniquement** 

Version 1.0 — 6 décembre 2026 

Document complémentaire au socle déjà implémenté 

## **Contrôle du document** 

|**Élément**|**Valeur**|
|---|---|
|**Document**|PRD complémentaire — ASPEN Identity Service|
|**Objet**|Spécifier uniquement les fonctionnalités restant à concevoir et<br>intégrer après validation de la phase 1|
|**Socle existant exclu**|Identity, Account, intégration Keycloak de base et Audit —<br>considérés implémentés et validés par le porteur du projet|
|**Nouveaux modules couverts**|Session, Directory, Storage, Professional, Preferences|
|**Statut**|Document de travail fonctionnel et technique à valider avant<br>implémentation|
|**Référence**|PRD ASPEN Identity Service historique et décisions validées<br>dans les échanges|



## **1. Objet et règle de périmètre** 

Ce document est un PRD incrémental. Il ne remplace pas le PRD historique et ne redécrit pas les fonctionnalités déjà implémentées et vérifiées. Il constitue la spécification de travail des seuls nouveaux modules à intégrer dans le microservice ASPEN Identity Service. 

Le code source transmis contient déjà les modules identity, account, keycloak et audit, leurs contrôleurs, services, repositories, migrations V1 à V5 et tests associés. Le présent document les considère comme le socle existant, conformément à la validation de phase 1 faite par le porteur du projet. Les fonctionnalités de ces modules ne sont donc pas reprises comme exigences nouvelles. 

Une fonctionnalité transversale déjà fournie par le socle (validation JWT, gestion des erreurs, corrélation, pagination commune, configuration, client Security Service ou Audit) doit être réutilisée. Le présent PRD ne demande pas de la reconstruire ; il précise uniquement son usage par les nouveaux modules. 

## **2. Périmètre du présent incrément** 

|**Ordre**|**Module**|**État de départ retenu**|**Finalité de l'incrément**|
|---|---|---|---|
|**1**|Session|À créer|Sessions actives Keycloak,<br>révocation, historique de|
||||connexion et réconciliation|
||||Recherche et consultation|
|**2**|Directory|À créer|contrôlée des identités et<br>profils visibles|
||||Métadonnées, références et|
|**3**|Storage|À créer|cycle de vie des fichiers de<br>profil|
||||Compétences, expériences,|
|**4**|Professional|À créer|certifications, formations,<br>langues et disponibilités|
|**5**|Preferences|À créer|Préférences utilisateur,<br>confidentialité et visibilité|



## **3. Hors périmètre de ce document** 

- Réécriture ou redéfinition des fonctionnalités déjà validées des modules Identity, Account, Keycloak et Audit. 

- Réimplémentation des fondations transverses déjà présentes dans le code (JWT, gestion globale des exceptions, correlation ID, configuration OpenAPI, accès PostgreSQL et mécanismes communs). 

- Gestion des organisations, invitations, appartenances, projets et ressources : ces données restent sous la responsabilité de Project Management Service. 

- Gestion des rôles, permissions et politiques d'autorisation : elles restent sous la responsabilité de Security Service. 

- Authentification, mots de passe, sessions d'authentification et facteurs MFA : ils restent exécutés par Keycloak. 

- Stockage physique des objets : il reste délégué à un Object Storage externe. 

## **4. Principes d'intégration communs** 

- Les cinq modules sont des modules internes du même microservice Identity Service et utilisent identity_db. 

- Chaque module possède ses entités, repositories, services applicatifs, règles métier et contrats API ; les autres modules utilisent ses interfaces applicatives. 

- Aucune FK ni jointure SQL vers les bases d'autres microservices n'est autorisée. 

- Les contrôles JWT locaux et les mécanismes d'erreur/corrélation existants sont réutilisés. 

- Les autorisations administratives et contextuelles sont demandées à Security Service ; l'appartenance organisationnelle ou projet est vérifiée auprès de Project Management Service. 

- Les transactions sont locales. Les opérations impliquant Keycloak ou Object Storage sont conçues avec idempotence, compensation, reprise et réconciliation. 

- Les données personnelles sont minimisées, protégées et soumises à une politique de conservation documentée. 

## **5. Module Session** 

Objectif : fournir à l'utilisateur et aux administrateurs autorisés une interface ASPEN de consultation et de gestion des sessions d'authentification, tout en conservant un historique applicatif fiable. Keycloak demeure la source de vérité des sessions actives. 

### **5.1 Décisions validées** 

|**Paramètre**|**Décision**|
|---|---|
|**Sessions actives**|Interrogées auprès de Keycloak ; la projection locale n'est pas<br>une seconde source de vérité.|
|**Historique**|Keycloak pour les événements et PostgreSQL pour l'historique<br>applicatif.|
|**Accès tiers**|Administrateurs autorisés uniquement, selon permissions et<br>périmètre Security Service.|
|**Rétention**|Configurable par environnement ; valeur par défaut proposée :<br>90 jours, à confirmer selon exigences légales.|
|**Réconciliation**|Toutes les 60 minutes.|
|**Collecte**|Événements Keycloak comme source principale ; le mécanisme<br>de réception reste à valider selon la version déployée.|
|**Adresse IP**|Adresse complète conservée lorsqu'elle est disponible ; accès<br>restreint et rétention limitée.|



### **5.2 Exigences fonctionnelles** 

|**ID**|**Exigence**|
|---|---|
|**SES-001**|L'utilisateur peut consulter ses sessions actives, avec pagination<br>si nécessaire.|
|**SES-002**|L'utilisateur peut identifier la session courante lorsque Keycloak<br>et le contexte OIDC fournissent cette information.|
|**SES-003**|Les détails exposés sont limités aux informations non secrètes :<br>dates, client, état, adresse IP et user-agent lorsque disponibles.|
||Un administrateur peut consulter les sessions d'un tiers|
|**SES-004**|uniquement après validation de sa permission et de son<br>périmètre.|
|**SES-005**|L'utilisateur peut demander la révocation d'une session lui<br>appartenant.|
|**SES-006**|L'utilisateur peut révoquer ses autres sessions en préservant la<br>session courante lorsque le fournisseur le permet.|
|**SES-007**|Un administrateur habilitépeut révoquer une session ou toutes|



||les sessions d'un utilisateur dans son périmètre.|
|---|---|
|**SES-008**|Les événements de connexion et déconnexion reçus de Keycloak<br>sont enregistrés dans l'historique PostgreSQL.|
|**SES-009**|Les demandes et résultats de révocation, y compris les échecs,<br>sont historisés.|
|**SES-010**|Les événements reçus en double sont dédupliqués lorsque leur<br>identifiant ou une clé fiable est disponible.|
|**SES-011**|Une réconciliation avec Keycloak est exécutée toutes les 60<br>minutes.|
|**SES-012**|Le système distingue ACTIVE, EXPIRED, REVOKED et UNKNOWN<br>; une indisponibilité Keycloak ne constitue pas une<br>expiration/révocation.|
|**SES-013**|L'utilisateur consulte son historique avec filtres temporels et<br>pagination.|
|**SES-014**|Les consultations administratives d'historique respectent les<br>permissions et le périmètre.|
|**SES-015**|Les données sont supprimées ou anonymisées selon la durée de<br>conservation configurée.|
|**SES-016**|Les consultations administratives et révocations sensibles sont<br>tracées par le module Audit existant.|
|**SES-017**|Aucun mot de passe, access token, refresh token ou secret n'est<br>stocké ni journalisé.|
|**SES-018**|L'adresse IP complète et le user-agent sont traités comme<br>données personnelles à accès restreint.|
|**SES-019**|Une révocation n'est déclarée réussie qu'après confirmation de<br>Keycloak.|
|**SES-020**|Les traitements d'événements et de réconciliation sont<br>idempotents et corrélés.|



### **5.3 Modèle de données attendu** 

|**Entité/table**|**Attributsprincipaux**|**Règles**|
|---|---|---|
|**UserSession**|id UUID, keycloakSessionId,<br>userIdentityId, startedAt, lastSeenAt,<br>endedAt, status, clientId, ipAddress,<br>userAgent, createdAt, updatedAt|Projection locale d'une session observée ;<br>aucun jeton ni secret.|
|**SessionEvent**|id UUID, sessionId nullable,<br>userIdentityId, eventType, result,<br>occurredAt, source, actorIdentityId<br>nullable, ipAddress, userAgent,<br>correlationId,metadata JSONB|Historique append-oriented ;<br>déduplication et rétention configurable.|



### **5.4 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**GET**|/api/v1/sessions/me|Lister mes sessions|
|**GET**|/api/v1/sessions/me/current|Consulter ma session courante|
|**GET**|/api/v1/sessions/me/history|Consulter mon historique|
|**DELETE**|/api/v1/sessions/me/{sessionId}|Révoquer une de mes sessions|
|**DELETE**|/api/v1/sessions/me/others|Révoquer mes autres sessions|
|**GET**|/api/v1/sessions/users/{userId}|Lister les sessions d'un utilisateur (admin<br>scoped)|
|**GET**|/api/v1/sessions/users/{userId}/history|Historique d'un utilisateur (admin scoped)|
|**DELETE**|/api/v1/sessions/users/{userId}/{sessionId}|Révocation administrative ciblée|
|**DELETE**|/api/v1/sessions/users/{userId}|Révocation administrativeglobale|



### **5.5 Points techniques à confirmer** 

- Version Keycloak et mécanisme de publication/réception des événements LOGIN/LOGOUT. 

- Correspondance entre l'identifiant de session fourni dans les événements ou le claim sid et celui exposé par l'API Admin. 

- Disponibilité d'une révocation individuelle sur la version Keycloak cible ; sinon, définir une stratégie alternative. 

- Authentification du canal d'événements, protection contre rejeu, retries, ordre et déduplication. 

- Durée de conservation applicable aux IP et user-agent ; 90 jours est une valeur par défaut proposée, non une validation juridique. 

## **6. Module Directory** 

Objectif : permettre la recherche et la consultation des profils ASPEN accessibles, en appliquant les règles de visibilité et les autorisations contextuelles. 

### **6.1 Exigences fonctionnelles** 

|**ID**|**Exigence**|
|---|---|
|**DIR-001**|Rechercher les utilisateurs par nom et prénom.|
|**DIR-002**|Rechercher les profils par compétences déclarées.|
|**DIR-003**|Filtrer les résultats par langues maîtrisées.|
|**DIR-004**|Filtrer par certifications et formations.|
|**DIR-005**|Filtrer par disponibilité professionnelle déclarée.|
|**DIR-006**|Combiner plusieurs critères de recherche dans une même<br>requête.|
|**DIR-007**|Paginer, trier et limiter les résultats ; appliquer des bornes<br>serveur.|
|**DIR-008**|Appliquer les préférences de visibilité aux résultats et aux détails<br>retournés.|
|**DIR-009**|Respecter les contextes organisationnels et projets fournis par<br>Project Management Service.|
|**DIR-010**|Soumettre toute recherche par adresse électronique à une<br>permission spécifique et empêcher l'énumération abusive.|
|**DIR-011**|Ne retourner que les champs autorisés selon le demandeur, le<br>contexte et la visibilité définie.|
|**DIR-012**|Permettre la consultation d'un profil public/interne détaillé après<br>vérification des droits.|
||Exclure les identités suspendues, désactivées ou supprimées|
|**DIR-013**|des recherches ordinaires, sauf autorisation administrative<br>explicite.|
|**DIR-014**|Journaliser les consultations et recherches<br>administratives/sensibles conformément à la politique Audit.|
||Fournir des réponses cohérentes lorsque Professional ou|
|**DIR-015**|Preferences est temporairement indisponible : aucune visibilité|
||ne doit être élargiepar défaut.|



### **6.2 Règles de visibilité** 

|**Niveau**|**Règle attendue**|
|---|---|
|**PRIVATE**|Visible uniquement par le propriétaire et les acteurs<br>explicitement autorisés.|
|**ORGANIZATION**|Visible dans le contexte organisationnel autorisé, vérifié via<br>Project Management Service.|
|**PROJECT**|Visible dans le contexte du projet autorisé, vérifié via Project<br>Management Service.|



Les champs professionnels peuvent disposer de visibilité individuelle. Les préférences sont prises en compte, mais ne peuvent pas accorder à elles seules un droit que Security Service ou le contexte métier ne confère pas. 

### **6.3 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**GET**|/api/v1/directory/users|Recherche paginée avec filtres|
|**GET**|/api/v1/directory/users/{userId}|Consulter un profil selon visibilité|
|**GET**|/api/v1/directory/users/{userId}/professional-<br>profile|Consulter les informations<br>professionnelles visibles|



Les critères de recherche sont transmis par paramètres contrôlés (q, skills, languages, certifications, availability, organizationId/projectId si autorisés, page, size, sort). Les identifiants de contexte ne constituent jamais une preuve d'appartenance. 

### **6.4 Modèle de données** 

Le module Directory est principalement un service de recherche et de composition. Il réutilise les données des modules Identity, Professional et Preferences via leurs interfaces applicatives. Aucun doublon de profil ni table de copie n'est créé par défaut. Une projection/index de recherche ne sera ajoutée que si les exigences de performance le justifient et après validation de sa stratégie de cohérence. 

### **6.5 Critères d'acceptation** 

- Les filtres combinés et la pagination retournent des résultats déterministes. 

- Un champ PRIVATE n'est jamais exposé à un autre utilisateur non autorisé. 

- Les contextes organisationnels/projets sont vérifiés auprès de PM Service. 

- Une panne de Security Service ou PM Service ne conduit pas à une autorisation implicite. 

- La recherche par email est protégée contre l'énumération et limitée aux acteurs autorisés. 

## **7. Module Storage** 

Objectif : gérer les références et métadonnées des fichiers liés aux profils sans prendre en charge le stockage physique, qui reste confié à Object Storage. 

|**ID**|**Exigence**|
|---|---|
|**STO-001**|Permettre l'ajout d'une photo de profil.|
|**STO-002**|Permettre le dépôt de justificatifs et documents professionnels<br>autorisés.|
||Enregistrer les métadonnées du fichier : propriétaire, catégorie,|
|**STO-003**|nom original assaini, type MIME détecté, taille, empreinte, clé<br>objet, dates et statut.|
|**STO-004**|Vérifier le type réel, la taille maximale et les règles de contenu<br>avant validation.|
|**STO-005**|Utiliser des transferts sécurisés vers Object Storage (URL pré-<br>signée ou proxy sécurisé selon décision d'architecture).|
|**STO-006**|Ne jamais exposer directement les clés internes ou chemins de<br>stockage aux utilisateurs non autorisés.|
|**STO-007**|Contrôler l'accès à chaque téléchargement selon propriétaire,<br>visibilité et permissions.|
|**STO-008**|Permettre le remplacement et la suppression logique d'un fichier<br>selon les règles de conservation.|
|**STO-009**|Gérer les états d'upload : INITIATED, UPLOADED, VERIFIED,<br>AVAILABLE, REJECTED, DELETED, FAILED.|
|**STO-010**|Détecter et traiter les uploads incomplets ou abandonnés.|
|**STO-011**|Tracer les opérations sensibles de dépôt, consultation et<br>suppression via Audit.|
||Appliquer des règles de rétention et de|
|**STO-012**|suppression/anonymisation compatibles avec le cycle de vie du<br>compte.|
|**STO-013**|Garantir l'idempotence des opérations d'initialisation et de<br>finalisation d'upload.|
|**STO-014**|Limiter les extensions et types MIME autorisés par catégorie<br>documentaire.|
|**STO-015**|Nepas conserver les contenus binaires dans PostgreSQL.|



### **7.1 Modèle de données attendu** 

**<mark>Entité/table Attributs principaux Règles</mark>** 

|**ProfileFile**|id UUID, userIdentityId, category,<br>originalFileName, objectKey,<br>contentType, sizeBytes, checksum,<br>status, visibility, createdAt, updatedAt,<br>deletedAt|Métadonnées uniquement ; objectKey non<br>exposée ; référence vers Object Storage.<br>|
|---|---|---|
|**FileOperation (si nécessaire)**|id UUID, fileId, operationType, status,<br>idempotencyKey, attempts, createdAt,<br>completedAt, errorCode|À créer uniquement si les opérations<br>asynchrones/reprises ne peuvent pas être<br>suivies par les mécanismes communs<br>existants.|



### **7.2 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**POST**|/api/v1/profile-files/uploads|Initialiser un dépôt|
|**POST**|/api/v1/profile-files/{fileId}/complete|Finaliser et vérifier un dépôt|
|**GET**|/api/v1/profile-files/me|Lister mes fichiers|
|**GET**|/api/v1/profile-files/{fileId}|Consulter les métadonnées autorisées|
|**GET**|/api/v1/profile-files/{fileId}/download|Obtenir un accès temporaire sécurisé|
|**DELETE**|/api/v1/profile-files/{fileId}|Demander la suppression|



### **7.3 Sécurité et critères d'acceptation** 

- Contrôle du propriétaire et des autorisations avant tout accès ou téléchargement. 

- Validation du type MIME réel, de la taille et de la catégorie ; nom original traité comme donnée non fiable. 

- Accès temporaire, durée courte et non-publicité des objets privés. 

- Un fichier uploadé n'est AVAILABLE qu'après vérification de son existence et de son intégrité. 

- Les suppressions respectent les obligations de conservation et le workflow de suppression/anonymisation du compte. 

- Une panne Object Storage n'entraîne pas la perte des métadonnées ni une confirmation erronée d'upload/suppression. 

## **8. Module Professional** 

Objectif : permettre à chaque utilisateur de constituer et maintenir un profil professionnel structuré, réutilisable dans l'annuaire et les fonctionnalités collaboratives. 

|**ID**|**Exigence**|
|---|---|
|**PRO-001**|Gérer plusieurs compétences par utilisateur.|
|**PRO-002**|Proposer un catalogue de compétences et permettre des<br>compétences personnalisées contrôlées.|
|**PRO-003**|Associer à chaque compétence un niveau de maîtrise selon une<br>échelle documentée.|
|**PRO-004**|Gérer plusieurs expériences professionnelles avec employeur,<br>poste, période, description et localisation facultative.|
|**PRO-005**|Gérer les certifications avec organisme, référence, date<br>d'obtention et expiration éventuelle.|
|**PRO-006**|Distinguer les certifications déclarées des certifications<br>vérifiées.|
|**PRO-007**|Gérer les diplômes et formations avec établissement, intitulé,<br>période et statut.|
|**PRO-008**|Gérer plusieurs langues avec niveau de maîtrise.|
|**PRO-009**|Gérer les liens professionnels : site personnel, LinkedIn, portfolio<br>et autres liens autorisés.|
|**PRO-010**|Gérer les informations complémentaires professionnelles, dont<br>ville et pays si l'utilisateur choisit de les publier.|
|**PRO-011**|Déclarer une disponibilité professionnelle avec périodes de<br>validité.|
|**PRO-012**|Conserver l'historique des périodes de disponibilité.|
|**PRO-013**|Permettre une vérification administrative des éléments|



||concernés selon permission.|
|---|---|
|**PRO-014**|Permettre la modification, l'archivage et la suppression logique<br>des éléments du profil.|
|**PRO-015**|Appliquer une visibilité par élément et exposer les données via<br>Directory selon le contexte autorisé.|
|**PRO-016**|Valider la cohérence des dates, niveaux, URL et références de<br>certification.|
|**PRO-017**|Ne pas présenter une information déclarée comme vérifiée sans<br>preuve de validation.|



### **8.1 Modèle de données attendu** 

|**Entité**|**Rôle**|
|---|---|
|**UserProfessionalProfile**|Informations générales professionnelles et préférences de<br>présentation.|
|**Skill / UserSkill**|Catalogue et compétences déclarées avec niveau et visibilité.|
|**UserProfessionalExperience**|Expériences, employeurs, postes et périodes.|
|**Certification**|Certifications déclarées, vérification et dates.|
|**UserEducation**|Diplômes et formations.|
|**Language / UserLanguage**|Langues et niveaux.|
|**UserAvailabilityHistory**|Périodes de disponibilité et historique.|
|**UserProfessionalLink**|Liens externesprofessionnels.|



### **8.2 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**GET**|/api/v1/professional/me|Consulter mon profil professionnel|
|**PUT**|/api/v1/professional/me|Créer ou remplacer les informations<br>générales|
|**PATCH**|/api/v1/professional/me|Modifier partiellement les informations<br>générales|
|**GET/POST**|/api/v1/professional/me/skills|Lister/ajouter des compétences|
|**PATCH/DELETE**|/api/v1/professional/me/skills/{skillId}|Modifier/retirer une compétence|
|**GET/POST**|/api/v1/professional/me/experiences|Lister/ajouter une expérience|
|**PATCH/DELETE**|/api/v1/professional/me/experiences/{id}|Modifier/archiver une expérience|
|**GET/POST**|/api/v1/professional/me/certifications|Lister/ajouter une certification|
|**GET/POST**|/api/v1/professional/me/educations|Lister/ajouter une formation|
|**GET/POST**|/api/v1/professional/me/languages|Lister/ajouter une langue|
|**GET/PUT**|/api/v1/professional/me/availability|Consulter/définir la disponibilité|
|**GET/POST**|/api/v1/professional/me/links|Lister/ajouter des liens|



### **8.3 Critères d'acceptation** 

- Un utilisateur peut gérer plusieurs éléments de chaque catégorie sans écrasement des autres éléments. 

- Les dates de fin ne précèdent pas les dates de début ; les niveaux sont issus d'échelles documentées. 

- Les données déclarées et vérifiées sont distinguées dans les réponses API. 

- Les champs masqués ne sont pas exposés par Directory. 

- Les suppressions logiques et historiques respectent les règles de conservation. 

## **9. Module Preferences** 

Objectif : centraliser les préférences individuelles et les règles de visibilité configurables par l'utilisateur. 

|**ID**|**Exigence**|
|---|---|
|**PRE-001**|Permettre de définir la langue préférée de l'interface.|
|**PRE-002**|Permettre de configurer les préférences de notification par<br>catégorie et canal, en coordination avec Notification Service.|
|**PRE-003**|Permettre de définir la visibilité générale du profil.|
|**PRE-004**|Permettre de définir la visibilité individuelle des champs|



||personnels pris en charge.|
|---|---|
|**PRE-005**|Permettre de définir la visibilité des compétences.|
|**PRE-006**|Permettre de définir la visibilité des certifications.|
|**PRE-007**|Permettre de définir la visibilité des langues.|
|**PRE-008**|Permettre de définir la visibilité des expériences, formations,<br>liens et disponibilités.|
|**PRE-009**|Distinguer les contextes PRIVATE, ORGANIZATION et PROJECT.|
|**PRE-010**|Appliquer une valeur par défaut restrictive lorsqu'une préférence<br>est absente.|
|**PRE-011**|Empêcher une préférence utilisateur de désactiver une<br>notification de sécurité obligatoire selon les politiques ASPEN.|
|**PRE-012**|Permettre la consultation et la mise à jour des préférences du<br>propriétaire.|
|**PRE-013**|Permettre une consultation administrative uniquement si une<br>permission explicite le permet.|
|**PRE-014**|Tracer les modifications sensibles de confidentialité et de<br>visibilité.|



### **9.1 Modèle de données attendu** 

|**Entité/table**|**Attributsprincipaux**|**Règles**|
|---|---|---|
|**UserPreferences**|id UUID, userIdentityId, locale,<br>notificationSettings JSONB ou structure<br>normalisée, createdAt, updatedAt|Un enregistrement par identité ; valeurs<br>validées contre les options supportées.|
|**UserFieldVisibility**|id UUID, userIdentityId, fieldKey, visibility,<br>updatedAt|Unicité identité + champ ; valeurs<br>PRIVATE,ORGANIZATION,PROJECT.|



### **9.2 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**GET**|/api/v1/preferences/me|Consulter mes préférences|
|**PATCH**|/api/v1/preferences/me|Modifier mes préférences générales|
|**GET**|/api/v1/preferences/me/visibility|Consulter mes règles de visibilité|
|**PUT**|/api/v1/preferences/me/visibility|Remplacer mes règles de visibilité|
|**PATCH**|/api/v1/preferences/me/visibility/{fieldKey}|Modifier la visibilité d'un champ|



### **9.3 Critères d'acceptation** 

- Les préférences sont propres à chaque identité et ne peuvent pas être modifiées par un autre utilisateur. 

- Les valeurs inconnues ou non supportées sont rejetées avec une erreur de validation standard. 

- Une préférence ne peut pas accorder une visibilité supérieure aux droits du contexte ou de Security Service. 

- Les notifications de sécurité obligatoires restent activées même si l'utilisateur désactive d'autres catégories. 

- Directory applique les règles de visibilité de manière cohérente. 

## **10. Dépendances et scénarios transverses** 

|**Scénario**|**Modules impliqués**|**Comportement attendu**|
|---|---|---|
|**Recherche d'un collaborateur**|Directory, Professional, Preferences,<br>Security, PM|Recherche professionnelle, filtrage par<br>visibilité et validation du périmètre.|
|**Affichage d'un profil**|Directory, Identity, Professional,<br>Preferences|Composition des informations<br>accessibles uniquement.|
|**Ajout d'une pièce justificative**|Storage, Professional, Object Storage,<br>Audit|Dépôt sécurisé, métadonnées,<br>association au profil et traçabilité.|
|**Suspension d'un compte**|Account existant, Session, Keycloak,<br>Audit|Révocation des sessions selon le<br>workflow existant et conservation de<br>l'historique.|
|**Suppression/anonymisation**|Account existant, Storage, Professional,<br>Preferences, Audit|Appliquer les règles de conservation,<br>suppression ou anonymisation sans<br>casser les références historiques.|



## **11. Exigences non fonctionnelles complémentaires** 

- Les API sont versionnées sous /api/v1 et documentées en OpenAPI. 

- Les endpoints de recherche et d'historique sont paginés, bornés et protégés contre les requêtes coûteuses. 

- Les traitements externes utilisent timeouts, retries contrôlés, idempotence et observabilité. 

- Les journaux excluent les tokens, secrets, contenus de documents et données personnelles non nécessaires. 

- Les métadonnées de fichiers ne contiennent pas le contenu binaire. 

- Les contrôles d'accès appliquent le principe fail-closed en cas d'indisponibilité ou de réponse non fiable d'un service d'autorisation. 

- Les opérations de suppression et de rétention sont auditables et exécutables de façon répétable. 

## **12. Livrables attendus pour cet incrément** 

- Spécifications détaillées validées des cinq modules. 

- Modèles de données et dictionnaire de données propres aux nouveaux modules. 

- Contrats OpenAPI et contrats d'intégration avec Keycloak, Security Service, Project Management Service, Notification Service et Object Storage. 

- Matrice exigences / endpoints / permissions / critères d'acceptation / tests. 

- Décisions d'architecture documentées pour les événements Keycloak, la recherche, le stockage objet et la rétention. 

- Plan de tests unitaires, d'intégration, sécurité, résilience et non-régression. 

## **13. Critères de clôture du présent incrément** 

1. Les cinq modules ont leurs exigences et règles métier validées. 

2. Les modèles de données ne dupliquent pas les données dont un autre service est propriétaire. 

3. Les contrats API et permissions sont validés avec les services concernés. 

4. Les scénarios transverses sont couverts par des critères d'acceptation. 

5. Les points ouverts et dépendances externes sont explicitement arbitrés avant l'implémentation. 

6. Les fonctionnalités déjà présentes dans Identity, Account, Keycloak et Audit ne sont pas redéveloppées au titre de cet incrément. 

## **14. Registre des décisions encore ouvertes** 

|**ID**|**Sujet**|**Décision requise**|
|---|---|---|
|**DEC-SES-01**|Version et événements Keycloak|Valider le mécanisme concret de<br>réception et les types d'événements<br>disponibles.|
|**DEC-SES-02**|Révocation individuelle|Confirmer la capacité de la version<br>Keycloak cible et la stratégie si non<br>disponible.|
|||Choisir fournisseur, protocole, upload|
|**DEC-STO-01**|Object Storage|direct ou proxy, URL pré-signée et<br>antivirus/scanning.|
|**DEC-STO-02**|Politique fichiers|Définir tailles, formats, catégories,<br>rétention et suppression.|
|**DEC-DIR-01**|Recherche|Définir les champs indexés, stratégie de<br>recherche et exigences de performance.|
|||Valider niveaux de compétences et|
|**DEC-PRO-01**|Échelles professionnelles|langues, référentiels et valeurs<br>contrôlées.|
|**DEC-PRE-01**|Valeurs de visibilité|Valider valeurspar défautpar champet|



|**DEC-CROSS-01**|Permissions|les exceptions par contexte.<br>Valider les noms définitifs des<br>permissions avec SecurityService.|
|---|---|---|



Note de gouvernance : les noms d'API, entités et permissions présentés dans ce PRD sont des propositions de contrat à valider. Ils ne doivent pas être considérés comme des implémentations déjà existantes. 

## **16. Authentification par endpoint Login (AUTH)** 

**Décision validée :** Option A — authentification classique par email et mot de passe via un endpoint REST exposé par ASPEN Identity Service. Identity Service orchestre l'authentification auprès de Keycloak ; il ne vérifie ni ne conserve luimême les mots de passe. 

### **16.1 Objectif et périmètre** 

Permettre à un client ASPEN et aux développeurs utilisant Swagger UI de démarrer un parcours d'authentification sans devoir appeler manuellement l'API OIDC de Keycloak ni copier un jeton obtenu par une procédure externe. L'endpoint Login reçoit les identifiants, les transmet à Keycloak via le flux Direct Access Grants (grant_type=password) si ce flux est activé et autorisé pour le client OIDC ASPEN, puis retourne les jetons émis par Keycloak. 

Cette décision concerne le périmètre d'intégration demandé. Le flux Direct Access Grants est moins adapté aux applications web publiques modernes que Authorization Code avec PKCE. Son activation doit donc être limitée au client et aux environnements explicitement autorisés. Elle ne doit pas conduire à exposer les identifiants dans les journaux, les traces ou les outils de supervision. 

### **16.2 Exigences fonctionnelles** 

|**Référence**|**Exigence**|
|---|---|
|AUTH-001|Exposer POST /api/v1/auth/login acceptant l'adresse email et le<br>mot depasse.|
|AUTH-002|Transmettre les identifiants à Keycloak par HTTPS, au moyen du<br>token endpoint OIDC et du grant_type=password, avec le client<br>ASPEN configuré.|
|AUTH-003|Retourner les tokens Keycloak (access token, refresh token si<br>fourni, type de token et durée de validité) sans les modifier ni les<br>fabriquer localement.|
|AUTH-004|Après obtention du token, vérifier la cohérence du sujet (sub), de<br>l'émetteur, de l'audience et des claims attendus ; récupérer le<br>profil ASPEN correspondant.|
|AUTH-005|Refuser l'accès applicatif si l'identité ASPEN est absente, non<br>activée ou dans un état incompatible avec la connexion. Les<br>tokens éventuellement obtenus ne doivent pas être présentés<br>comme une connexion ASPEN réussie.|
|AUTH-006|Fournir des réponses d'erreur maîtrisées pour identifiants<br>invalides, compte non autorisé, configuration incorrecte et<br>indisponibilité Keycloak.|
|AUTH-007|Ne jamais persister le mot de passe, le refresh token ou l'access<br>token dans la base Identity.|
|AUTH-008|Permettre l'utilisation du token obtenu dans Swagger UI via le<br>mécanisme Bearer existant.|
|AUTH-009|Ne pas révéler si une adresse email existe lors d'un échec<br>d'authentification ; utiliser un message générique pour les<br>identifiants invalides.|
|AUTH-010|Appliquer une limitation de débit et une protection contre les<br>tentatives répétées, en coordination avec les mécanismes<br>Keycloak et l'infrastructure.|



### **16.3 Contrat API proposé** 

POST /api/v1/auth/login 

##### Content-Type: application/json 

Requête indicative : 

{ "email": "alice.martin@aspen.example", "password": "<mot-de-passe>" } 

Réponse indicative en cas de succès (200 OK) : 

#### { 

"accessToken": "<access_token_keycloak>", 

- "refreshToken": "<refresh_token_keycloak>", 

- "tokenType": "Bearer", 

"expiresIn": 300, "user": { "id": "<identityId_ASPEN>", "email": "alice.martin@aspen.example", 

- "firstName": "Alice", 

- "lastName": "Martin", 

"status": "ACTIVE" } } 

Les noms exacts des champs et la présence du refresh token dépendent du contrat retenu et de la réponse Keycloak. L'API ne doit jamais retourner le mot de passe, le secret client, ni des informations internes sensibles. 

### **16.4 Gestion des erreurs** 

|**Situation**|**HTTPproposé**|**Code applicatifproposé**|
|---|---|---|
|Identifiants invalides|401|INVALID_CREDENTIALS|
|Compte ASPEN non activé / suspendu /<br>désactivé|403|ACCOUNT_NOT_ACTIVE ou<br>PERMISSION_DENIED|
|Keycloak indisponible ou délai dépassé|503|DEPENDENCY_UNAVAILABLE|
|Requête invalide|400|VALIDATION_ERROR|
|Configuration client OIDC invalide ou<br>grant désactivé|502/503|IDENTITY_PROVIDER_ERROR|



### **16.5 Responsabilités et sécurité** 

- Keycloak demeure l'unique autorité qui vérifie le mot de passe, applique les politiques d'authentification et émet les tokens. 

- Identity Service agit comme façade/orchestrateur ; il ne stocke jamais de mot de passe ni de hash de mot de passe. 

- • Le client OIDC doit être configuré explicitement pour Direct Access Grants uniquement dans les environnements où cette option est acceptée. Ne pas activer ce grant globalement ou par défaut pour tous les clients. 

- Le secret client, lorsqu'un client confidentiel est utilisé, reste côté serveur dans la configuration sécurisée ; il ne doit jamais être envoyé par le navigateur ni retourné au client. 

- Les échanges avec Keycloak utilisent HTTPS hors environnement local isolé. Les identifiants et tokens doivent être masqués dans les logs, traces, exceptions et outils d'observabilité. 

- Prévoir limitation de débit, protection anti-brute-force, délais d'attente, gestion des erreurs et absence de révélation de l'existence d'un compte. 

- Après l'authentification Keycloak, vérifier l'état ASPEN ACTIVE avant de considérer la connexion comme réussie. En cas d'état non autorisé, ne pas exposer les données de profil. 

- La validation JWT existante sur les endpoints protégés reste obligatoire ; l'endpoint Login ne remplace ni les filtres de sécurité locaux ni les décisions du Security Service. 

### **16.6 Intégration Swagger et critères d'acceptation** 

- Le endpoint POST /api/v1/auth/login est documenté dans OpenAPI avec un exemple de requête et les réponses possibles. 

- Un développeur peut exécuter le Login dans Swagger, copier l'accessToken retourné dans Authorize (bearerAuth), puis appeler GET /api/v1/identities/me. 

- Avec un compte ACTIVE et des identifiants valides, le Login retourne 200 et un access token utilisable sur les endpoints protégés. 

- Avec un mot de passe erroné, le Login retourne 401 sans révéler si l'email existe. 

- Avec un compte PENDING_VERIFICATION, SUSPENDED ou DISABLED, l'accès applicatif est refusé selon les règles de statut déjà implémentées. 

- Lorsque Keycloak est indisponible, le Login retourne une erreur de dépendance contrôlée et ne crée pas de session locale fictive. 

- Les tests vérifient qu'aucun mot de passe, access token ou refresh token n'est persisté ou journalisé. 

### **16.7 Points de conception à figer avant implémentation** 

- Confirmer la version Keycloak cible et le token endpoint du realm. 

- Confirmer que le client OIDC ASPEN autorise Direct Access Grants et déterminer s'il s'agit d'un client public ou confidentiel. 

- Confirmer que l'email est bien utilisable comme username Keycloak et que la synchronisation email/username est garantie. 

- Définir précisément le comportement lorsque Keycloak émet des tokens mais que l'identité ASPEN n'est pas ACTIVE ; prévoir, si nécessaire, une révocation côté Keycloak. 

- Décider si les endpoints refresh et logout font partie de ce lot ou restent couverts par les mécanismes OIDC du client. Ils ne sont pas inclus implicitement dans le contrat minimal POST /login. 

## **17. Historique de version** 

|**Version**|**Date**|**Évolution**|
|---|---|---|
|||Ajout du périmètre AUTH : endpoint POST|
|1.1|2026-12-06|/api/v1/auth/login selon l'option A validée,|
|||intégration Keycloak et tests Swagger.|



## **18. Authentification via Google** 

**Décision fonctionnelle complémentaire :** ASPEN doit permettre à un utilisateur de s'authentifier avec son compte Google, en complément de l'authentification classique par email et mot de passe validée dans la section 16. 

### **18.1 Principe d'architecture** 

L'authentification Google est intégrée par fédération d'identité (Identity Brokering) dans Keycloak. ASPEN Identity Service ne doit pas implémenter directement le protocole Google, ne doit pas recevoir le mot de passe Google et ne doit pas gérer les secrets OAuth Google. Keycloak est le courtier OIDC : il redirige l'utilisateur vers Google, traite le retour Google, puis émet les tokens ASPEN/Keycloak. 

Le endpoint Login classique de la section 16 reste destiné à l'authentification email/mot de passe via Keycloak Direct Access Grants si ce flux est autorisé. Le parcours Google repose sur une redirection OIDC Authorization Code (avec les protections adaptées, notamment state et nonce ; PKCE lorsque le client et la configuration du flux le permettent). Un appel JSON contenant email et mot de passe ne convient pas à l'authentification Google. 

### **18.2 Parcours fonctionnel** 

7. Le client ASPEN demande le démarrage de l'authentification Google auprès de Keycloak (ou utilise directement l'URL d'autorisation OIDC de Keycloak). 

8. Keycloak redirige l'utilisateur vers Google ; l'utilisateur s'authentifie auprès de Google et consent aux autorisations demandées. 

9. Google redirige vers l'URI de retour enregistrée dans Keycloak. 

10. Keycloak valide la réponse Google, applique les règles de liaison de compte et crée ou retrouve l'utilisateur fédéré selon la politique ASPEN. 

11. Keycloak termine le flux OIDC et redirige vers le client ASPEN avec un code d'autorisation ; le client échange ce code contre les tokens auprès de Keycloak. 

12. Le client présente l'access token Keycloak à Identity Service ; Identity vérifie le JWT et le statut du compte ASPEN, puis retourne le profil ASPEN. 

### **18.3 Endpoints et contrat d'intégration** 

Le parcours recommandé n'est pas un POST /login avec un champ provider=GOOGLE et un mot de passe. Il s'agit d'un flux de redirection OIDC. Deux possibilités d'exposition sont à arbitrer à la conception détaillée : 

- Option d'intégration préférée : le client utilise l'endpoint d'autorisation standard de Keycloak pour le realm ASPEN, avec Google configuré comme Identity Provider. 

- Option de façade ASPEN : GET /api/v1/auth/oauth2/google/authorize initie une redirection HTTP 302 vers l'endpoint d'autorisation Keycloak avec les paramètres OIDC requis ; le callback reste traité par Keycloak et le client OIDC, pas par un contrôleur qui manipule les identifiants Google. 

Après obtention du token Keycloak, GET /api/v1/auth/me (ou le endpoint de profil déjà défini) fournit le profil ASPEN. L'API de profil ne doit pas accepter un jeton Google comme substitut au JWT ASPEN émis par Keycloak. 

### **18.4 Liaison des comptes et règles de sécurité** 

- La liaison automatique d'un compte Google à un compte ASPEN existant ne doit pas reposer uniquement sur une égalité d'adresse email non vérifiée. L'adresse doit être vérifiée par le fournisseur et la politique de liaison doit être explicitement définie. 

- Prévoir une règle de traitement des collisions : compte ASPEN existant avec le même email, compte Google déjà lié à une autre identité ASPEN, email Google absent ou non vérifié. 

- Ne pas créer automatiquement un compte ASPEN actif simplement parce qu'une authentification Google a réussi. La politique de provisioning, d'invitation et d'activation doit respecter le cycle de vie Identity déjà implémenté. 

- Les secrets client Google sont stockés uniquement dans la configuration sécurisée de Keycloak, jamais dans le code source, la base Identity, les réponses API ou les journaux. 

- Limiter les scopes Google au minimum nécessaire pour l'identification (généralement openid, email et profile). ASPEN ne doit pas demander l'accès aux données Google sans besoin fonctionnel distinct. 

- Valider state, nonce, redirect URI et les paramètres OIDC ; prévenir les attaques de rejeu et les redirections ouvertes. 

- • Les tokens Google ne sont pas utilisés directement pour appeler les microservices ASPEN ; ceux-ci continuent à valider les JWT émis par Keycloak. 

- Le statut du compte ASPEN demeure déterminant : un compte PENDING_VERIFICATION, SUSPENDED, DISABLED ou DELETED ne doit pas obtenir l'accès applicatif du seul fait que Google l'a authentifié. 

### **18.5 Exigences fonctionnelles** 

|**Référence**|**Exigence**|
|---|---|
|AUTH-GOOGLE-001|Permettre de démarrer un parcours d'authentification Google via<br>Keycloak.|
|AUTH-GOOGLE-002|Traiter le retour Google dans Keycloak et obtenir un code<br>d'autorisation OIDCpour le client ASPEN.|
|AUTH-GOOGLE-003|Émettre et utiliser uniquement les tokens Keycloak pour accéder<br>aux API ASPEN.|
|AUTH-GOOGLE-004|Définir et appliquer les règles de liaison entre identité Google et<br>identité ASPEN existante.|
|AUTH-GOOGLE-005|Empêcher la connexion applicative d'un compte ASPEN non<br>actif,même si Google a authentifié l'utilisateur.|
|AUTH-GOOGLE-006|Gérer les erreurs de refus de consentement,fournisseur|



||indisponible, callback invalide, collision de compte et identité<br>Google non vérifiée.|
|---|---|
|AUTH-GOOGLE-007|Ne pas stocker les identifiants Google, mots de passe Google ou<br>secrets OAuth Google dans IdentityService.|
||Documenter dans Swagger les endpoints Identity de|
|AUTH-GOOGLE-008|consultation du profil et les éventuels endpoints de démarrage,<br>sans prétendre que le flux de redirection complet se teste<br>comme un simple POST JSON.|



### **18.6 Critères d'acceptation** 

- Un utilisateur autorisé peut choisir Google et terminer le parcours de connexion via Keycloak. 

- Après le retour OIDC, le client reçoit un token Keycloak valide et peut appeler GET /api/v1/identities/me. 

- Un compte ASPEN non actif est refusé même si l'authentification Google réussit. 

- Un compte existant n'est pas lié silencieusement à Google sur la seule base d'une adresse email non vérifiée. 

- Une collision de liaison est traitée explicitement sans fusion automatique des identités. 

- Les erreurs du fournisseur Google et les callbacks invalides sont gérés sans divulguer de secrets ni de données personnelles inutiles. 

- Les API ASPEN rejettent un token Google brut et acceptent le JWT attendu émis par Keycloak. 

### **18.7 Décisions restant à valider** 

- Politique de création d'identité : Google est-il réservé aux utilisateurs déjà invités/préprovisionnés, ou peut-il déclencher une demande de création de compte ASPEN ? 

- Politique de liaison : liaison d'un compte Google à une identité existante après authentification préalable, ou liaison automatique uniquement lorsque l'email Google est vérifié et qu'une règle métier l'autorise ? 

- Client OIDC et URLs de redirection autorisées pour les environnements local, test et production. 

- Déterminer si une façade GET /api/v1/auth/oauth2/google/authorize est réellement nécessaire, ou si le client doit rediriger directement vers Keycloak. 

## **19. Historique de version** 

|**Version**|**Date**|**Évolution**|
|---|---|---|
|1.2|2026-12-06|Ajout de l'authentification Google via<br>fédération d'identité Keycloak (OIDC),<br>complémentaire au login email/mot de<br>passe.|



## **Décision validée — Connexion Google (Option A)** 

##### **Statut :** VALIDÉE PAR LE PORTEUR DU PROJET 

La connexion Google est réservée aux personnes qui disposent déjà d'une identité ASPEN créée ou provisionnée au préalable. Une première connexion Google ne crée donc pas automatiquement un compte ASPEN. 

### **Règles fonctionnelles** 

- Un utilisateur doit déjà exister dans ASPEN avant de pouvoir utiliser Google pour s'authentifier. 

- L'authentification Google est déléguée à Keycloak au moyen de l'Identity Brokering OIDC. Keycloak valide le retour du fournisseur Google et émet les jetons ASPEN. 

- Si l'identité Google n'est pas encore associée à un compte Keycloak correspondant à l'utilisateur ASPEN, le parcours doit appliquer une procédure de liaison sécurisée. La seule correspondance d'adresse e-mail ne suffit pas à autoriser automatiquement la liaison. 

- La liaison peut être réalisée après une authentification préalable de l'utilisateur sur son compte ASPEN existant, ou par une procédure administrative explicitement autorisée et auditée. 

- Si aucun compte ASPEN préexistant ne peut être identifié et lié de manière sûre, la connexion est refusée. Aucun compte ASPEN n'est créé automatiquement ; l'utilisateur est invité à contacter le processus d'inscription ou l'administrateur ASPEN. 

- Après authentification, l'état du compte ASPEN reste déterminant : un compte suspendu, bloqué ou non actif ne doit pas obtenir l'accès aux fonctionnalités ASPEN, même si Google a authentifié l'utilisateur. 

- L'identifiant stable utilisé pour relier les systèmes est l'identifiant du compte Keycloak (claim sub), associé à l'identifiant interne user_identity.id. L'adresse e-mail sert de donnée de contact et de vérification, pas de clé primaire de rapprochement. 

### **Exigences mises à jour** 

- **AUTH-GOOGLE-009 —** Le système DOIT réserver la connexion Google aux utilisateurs disposant déjà d'une identité ASPEN provisionnée. 

- **AUTH-GOOGLE-010 —** Le système NE DOIT PAS créer automatiquement une identité ASPEN lors d'une première connexion Google. 

- **AUTH-GOOGLE-011 —** Le système DOIT exiger une liaison sécurisée entre l'identité Google et le compte ASPEN existant ; une simple égalité d'adresses e-mail ne constitue pas une preuve suffisante. 

- **AUTH-GOOGLE-012 —** Le système DOIT refuser la connexion Google lorsqu'aucun compte ASPEN préexistant ne peut être lié de manière sûre. 

- **AUTH-GOOGLE-013 —** Le système DOIT appliquer les contrôles d'état du compte ASPEN après le retour d'authentification Keycloak, comme pour les autres modes de connexion. 

- **AUTH-GOOGLE-014 —** Toute liaison ou tentative administrative de liaison d'identité externe DOIT être autorisée, journalisée et auditable. 

### **Critères d'acceptation** 

- Un utilisateur ASPEN existant, dont l'identité Google est liée de façon sûre, peut s'authentifier via Google et reçoit les jetons Keycloak attendus. 

- Un utilisateur Google sans identité ASPEN préexistante ne peut pas créer automatiquement un compte en se connectant. 

- Une adresse e-mail identique, à elle seule, ne provoque jamais une liaison automatique de comptes. 

- Un compte ASPEN non actif reste bloqué après une authentification Google réussie. 

- Les tentatives de connexion refusées et les opérations de liaison sont traçables sans enregistrer de jetons, secrets ou données d'authentification sensibles. 

### **Conséquences sur le périmètre et les composants** 

Cette décision n'introduit pas de mécanisme d'auto-inscription Google dans Identity Service. Keycloak reste responsable du protocole OIDC et du courtage d'identité ; Identity Service conserve la responsabilité du rattachement à l'identité ASPEN et du contrôle du cycle de vie du compte. Aucun mot de passe Google, secret client Google ou jeton Google ne doit être stocké dans la base de données Identity Service. 

Les paramètres techniques restant à renseigner lors de la configuration sont notamment le Realm, le client OIDC ASPEN, les URI de redirection autorisées, les scopes minimaux (openid, email, profile) et le flux Keycloak First Broker Login correspondant à la politique de liaison validée. 

## **Historique des versions** 

**Version 1.3 —** Validation de l'Option A pour Google : accès réservé aux utilisateurs ASPEN préexistants, sans création automatique de compte, avec liaison d'identité sécurisée. 

## **Mise à jour de décision — Connexion Google (Option C)** 

**Statut : VALIDÉE —** Cette décision remplace et annule la décision Option A de la version 1.3. 

L'Option C autorise deux parcours complémentaires : les utilisateurs ASPEN déjà provisionnés peuvent se connecter avec Google après liaison sécurisée de leur identité ; les personnes sans compte ASPEN peuvent initier une demande d'accès via Google, mais la création et l'activation de leur compte restent soumises à une approbation et à un provisionnement contrôlés. 

### **Règles fonctionnelles** 

- Un utilisateur ASPEN préexistant peut utiliser Google après association sécurisée de son identité Google à son compte Keycloak/ASPEN. 

- Une personne sans identité ASPEN peut démarrer un parcours de demande d'accès via Google. Cette étape crée une demande en attente, et non un compte ASPEN immédiatement actif. 

- Toute nouvelle identité ASPEN issue d'une demande Google est soumise à une approbation explicite par un acteur autorisé ou par un processus d'inscription approuvé. 

- Après approbation, le provisionnement coordonné dans Keycloak et Identity Service est exécuté. Le compte ne devient utilisable qu'après cohérence des identifiants et activation explicite. 

- Une simple correspondance d'adresses e-mail ne suffit jamais à lier automatiquement une identité Google à un compte ASPEN existant. La liaison exige une authentification préalable du compte ASPEN ou une procédure administrative autorisée et auditée. 

- En cas de collision, d'adresse e-mail non vérifiée, d'informations insuffisantes ou d'échec de provisionnement, la demande reste en attente ou est rejetée ; aucun accès fonctionnel n'est accordé. 

- L'état du compte ASPEN reste déterminant après authentification Google : un compte suspendu, bloqué ou non actif ne peut pas accéder aux fonctionnalités ASPEN. 

- Keycloak gère l'Identity Brokering OIDC avec Google et émet les jetons ASPEN. Identity Service gère l'identité ASPEN et l'orchestration du provisionnement. Aucun mot de passe Google, secret client Google ou jeton Google n'est stocké dans Identity Service. 

- L'identifiant stable de correspondance côté ASPEN est l'identifiant Keycloak (claim sub) associé à user_identity.id. L'adresse e-mail est une donnée de contact, pas une clé primaire de rapprochement. 

### **Exigences mises à jour** 

- **AUTH-GOOGLE-009 —** Le système DOIT permettre la connexion Google aux utilisateurs ASPEN préexistants après liaison sécurisée de leur identité externe. 

- **AUTH-GOOGLE-010 —** Le système DOIT permettre à une personne sans compte ASPEN d'initier une demande d'accès via Google, sans lui accorder automatiquement un accès actif. 

- **AUTH-GOOGLE-011 —** Toute nouvelle identité ASPEN issue d'une demande Google DOIT être soumise à un mécanisme d'approbation et de provisionnement contrôlé. 

- **AUTH-GOOGLE-012 —** Le système NE DOIT PAS lier automatiquement deux comptes sur la seule base d'une adresse e-mail identique. 

- **AUTH-GOOGLE-013 —** Le système DOIT refuser l'accès fonctionnel tant que la demande n'est pas approuvée, provisionnée et que le compte ASPEN n'est pas actif. 

- **AUTH-GOOGLE-014 —** Le système DOIT appliquer les contrôles d'état du compte ASPEN après authentification Google. 

- **AUTH-GOOGLE-015 —** Les opérations de liaison, d'approbation, de rejet et de provisionnement DOIVENT être autorisées, journalisées et auditables. 

### **Critères d'acceptation** 

- Un utilisateur ASPEN existant dont l'identité Google est liée de façon sûre peut s'authentifier via Google. 

- Un nouvel utilisateur peut soumettre une demande d'accès via Google, mais ne reçoit aucun accès fonctionnel avant approbation et provisionnement. 

- Une demande rejetée ou en attente ne permet pas d'accéder aux API protégées ASPEN. 

- Une adresse e-mail identique ne déclenche jamais à elle seule une liaison automatique. 

- Un compte ASPEN non actif reste bloqué après une authentification Google réussie. 

- Les décisions d'approbation/rejet et les opérations de liaison/provisionnement sont traçables sans enregistrer de jetons ni de secrets. 

### **Points de conception à détailler** 

- Déterminer les profils autorisés à approuver les demandes et le périmètre de leurs droits. 

- Définir les informations ou justificatifs exigés lors d'une demande d'accès. 

- Définir les états de demande : PENDING, APPROVED, REJECTED, EXPIRED et PROVISIONING_FAILED. 

- Définir les délais de traitement, notifications et mécanismes de relance. 

- Définir le traitement des demandes en doublon, des comptes existants et des échecs partiels de synchronisation Keycloak/Identity. 

## **Historique des versions — complément** 

**Version 1.4 —** Validation de l'Option C pour Google. Elle remplace l'Option A : accès des utilisateurs existants et demandes d'accès des nouveaux utilisateurs avec approbation/provisionnement contrôlés. 

**AVENANT — AUTHENTIFICATION OIDC ET FRONTEND ASPEN** 

**Version 1.5 — 6 décembre 2026** 

## **14. Objet de la mise à jour** 

Le présent avenant met à jour les décisions d'architecture relatives à l'authentification et ajoute le périmètre de conception du frontend ASPEN. Il complète le PRD incrémental v1.4 sans modifier les exigences des modules Session, Directory, Storage, Professional et Preferences, sauf lorsqu'une disposition antérieure est explicitement remplacée cidessous. 

Les décisions de cet avenant prévalent sur toute exigence antérieure contradictoire du document, notamment les exigences AUTH-001 à AUTH-010 de la version 1.1 qui prévoyaient un endpoint de connexion email/mot de passe dans Identity Service. 

## **15. Décision d'architecture d'authentification** 

ASPEN utilise OpenID Connect (OIDC) avec le flux Authorization Code et PKCE (code_challenge_method=S256). L'authentification est exécutée directement par Keycloak. Le frontend React redirige l'utilisateur vers Keycloak ; Identity Service n'est pas un proxy d'authentification et ne reçoit pas les mots de passe de l'utilisateur. 

Keycloak est le fournisseur d'identité (Identity Provider) de la plateforme ASPEN. Le realm cible est nommé « aspen ». Le client OIDC de l'application web est un client public adapté à une SPA, sans secret client embarqué dans le navigateur. 

### **15.1 Flux de connexion standard** 

13. L'utilisateur ouvre l'application web ASPEN et sélectionne « Se connecter ». 

14. Le frontend React initialise le parcours OIDC et redirige le navigateur vers le endpoint d'autorisation de Keycloak. 

15. Keycloak affiche son écran de connexion personnalisé et authentifie l'utilisateur. 

16. Pour une connexion Google, Keycloak délègue l'authentification au fournisseur Google via Identity Brokering OIDC, puis reprend le flux ASPEN. 

17. Keycloak redirige le navigateur vers l'URI de retour autorisée de l'application avec un code d'autorisation. 

18. Le client OIDC échange le code contre les tokens selon Authorization Code + PKCE. 

19. Le frontend utilise l'access token Keycloak pour appeler les APIs ASPEN ; les microservices valident localement le JWT. 

20. L'application récupère le profil et l'état du compte ASPEN auprès d'Identity Service et applique le parcours d'accès correspondant. 

### **15.2 Responsabilités** 

|**Composant**|**Responsabilités**|
|---|---|
|Keycloak / realm aspen|Authentification, écrans d'authentification, fédération Google,<br>sessions, MFA si activée, émission et renouvellement des tokens<br>OIDC.|
|Frontend React|Interface utilisateur, déclenchement du flux OIDC, traitement du<br>callback, gestion sécurisée de l'état de connexion et appels API.|
|Identity Service|Identité et profil ASPEN, état du compte, cycle de vie,<br>liaison/provisionnement contrôlé des identités externes ; aucun<br>mot depasse ni token Google.|
|SecurityService|Rôles, permissions, politiques et décisions d'autorisation.|
|Project Management Service|Organisations, invitations, appartenances, projets et données<br>métier correspondantes.|



### **15.3 Exigences fonctionnelles OIDC** 

**<mark>Référence</mark>** 

**<mark>Exigence</mark>** 

|OIDC-001|L'application web ASPEN doit utiliser OpenID Connect<br>Authorization Code Flow avec PKCE S256.|
|---|---|
|OIDC-002|Le navigateur doit être redirigé vers Keycloak pour<br>l'authentification ; aucun formulaire ASPEN ne doit transmettre<br>directement le mot depasse à IdentityService.|
|OIDC-003|Le realm Keycloak ASPEN doit être nommé « aspen » dans les<br>environnements cibles, sauf décision de configuration<br>documentée.|
|OIDC-004|Le client OIDC de la SPA doit être public et ne doit contenir<br>aucun secret client dans le code ou les variables exposées au<br>navigateur.|
|OIDC-005|Les redirect URIs, web origins et post-logout redirect URIs<br>doivent être explicitement autorisés et limités aux<br>environnements ASPEN.|
|OIDC-006|Le frontend doit valider le paramètre state et utiliser nonce<br>lorsque requis par la configuration OIDC ; le flux PKCE doit<br>utiliser S256.|
|OIDC-007|Les APIs ASPEN doivent accepter les access tokens Keycloak et<br>vérifier localement signature,issuer,audience et expiration.|
|OIDC-008|Les tokens Google ne doivent jamais être utilisés comme jetons<br>d'accès aux APIs ASPEN ; seuls les tokens émis par Keycloak<br>sont acceptés.|
|OIDC-009|Après authentification, l'application doit récupérer le profil<br>ASPEN et vérifier que le compte est dans un état autorisant<br>l'accès.|
|OIDC-010|Un compte ASPEN absent, en attente d'approbation, non activé,<br>suspendu ou désactivé ne doit pas obtenir l'accès fonctionnel,<br>même si l'authentification Keycloak/Google a réussi.|
|OIDC-011|Les erreurs de callback, d'expiration, de refus de consentement,<br>de fournisseur indisponible et de session doivent être<br>présentées avec des messages maîtrisés.|
|OIDC-012|Les mots de passe, access tokens, refresh tokens, codes<br>d'autorisation et secrets ne doivent jamais être écrits dans les<br>journaux applicatifs.|



### **15.4 Authentification Google et demandes d'accès** 

Google est intégré exclusivement comme fournisseur d'identité externe de Keycloak (Identity Brokering OIDC). Keycloak traite le parcours Google et émet ensuite les tokens ASPEN. Le modèle d'accès validé est le suivant : 

- Un utilisateur ASPEN existant peut se connecter avec Google après une liaison d'identité sécurisée. 

- Une personne ne possédant pas encore de compte ASPEN peut initier une demande d'accès/inscription via Google. 

- Cette demande reste en attente : aucune création automatique d'un compte ASPEN actif et aucun accès fonctionnel immédiat ne sont autorisés. 

- La demande doit être approuvée par un acteur habilité ou selon un processus d'inscription explicitement approuvé, puis provisionnée de manière coordonnée dans Keycloak et Identity Service. 

- La correspondance par adresse email seule ne suffit pas à lier automatiquement un compte Google à une identité ASPEN. 

- L'identifiant externe stable (notamment le subject OIDC « sub ») doit être associé à l'identité ASPEN ; l'adresse email reste une donnée de contact et non la clé primaire d'identité. 

- Les collisions, emails non vérifiés, informations insuffisantes et échecs partiels de provisionnement doivent conduire à un état contrôlé sans accès ASPEN. 

### **15.5 Exigences de sécurité du client web** 

- Le frontend doit privilégier la conservation des tokens en mémoire et ne doit pas persister les tokens dans localStorage. 

- Le renouvellement de session doit respecter les mécanismes OIDC/Keycloak et les durées de vie configurées ; aucune logique locale ne doit prolonger artificiellement un token. 

- Les communications doivent utiliser HTTPS hors environnement local de développement. 

- Les endpoints et origines CORS doivent être explicitement configurés côté services ; CORS ne remplace jamais l'autorisation backend. 

- Les contrôles d'accès dans React servent l'expérience utilisateur, mais ne constituent pas une mesure de sécurité suffisante : chaque microservice protège ses propres endpoints et données. 

- Les mécanismes de déconnexion doivent terminer la session Keycloak selon le parcours OIDC configuré et nettoyer l'état local de l'application. 

## **16. Périmètre frontend ASPEN** 

Le frontend ASPEN est une application web indépendante des trois microservices backend. Le choix validé est React. La conception initiale retient React avec TypeScript et Vite, React Router pour la navigation, keycloak-js pour l'intégration OIDC, Axios pour les appels REST, Tailwind CSS pour les styles, React Hook Form et Zod pour les formulaires et leur validation, et Vitest avec Testing Library pour les tests. Ces choix constituent la base technique proposée et pourront être affinés lors de la conception détaillée. 

### **16.1 Identité visuelle validée** 

|**Élément**|**Décision**|
|---|---|
|Style graphique|Modern SaaS : interface épurée, professionnelle et<br>contemporaine.|
|Couleurprincipale|Bleu nuit.|
|Thème|Thème clair par défaut, avec possibilité de basculer en mode<br>sombre.|
|Cohérence|L'application ASPEN et les pages Keycloak personnalisées<br>doiventpartager une identité visuelle cohérente.|



### **16.2 Interfaces et écrans à concevoir** 

|**Écran**|**Contenu fonctionnel**|
|---|---|
|Accueil ASPEN|Présentation de la plateforme, accès à la connexion et<br>orientation vers les fonctionnalitéspubliques.|
|Connexion|Déclenchement du flux OIDC vers Keycloak ; les identifiants sont<br>saisis sur la page Keycloak, pas dans un formulaire transmis à<br>IdentityService.|
|Pages Keycloak personnalisées|Écrans de connexion, connexion Google, erreurs, mot de passe<br>oublié et autres actions de compte prises en charge par<br>Keycloak.|
|Tableau de bord|Vue synthétique des organisations, projets et activités<br>accessibles à l'utilisateur.|
|Gestion des projets|Accès aux projets et fonctionnalités métier selon les droits<br>effectifs.|
|Profil et paramètres|Consultation/gestion des informations d'identité et préférences<br>autorisées.|



### **16.3 Organisation frontend indicative** 

aspen-frontend/ public/ src/ app/          # router, providers, configuration assets/ 

components/   # composants communs, layout, formulaires features/     # authentication, dashboard, identity, 

# organizations, projects, resources, settings services/     # clients API Identity, Security, Project Management hooks/ types/ utils/ 

main.tsx 

.env.example package.json vite.config.ts 

### **16.4 Exigences frontend** 

|**Référence**|**Exigence**|
|---|---|
|FE-001|Le frontend doit être développé avec React et TypeScript.|
|FE-002|Le frontend doit être organisé par domaines fonctionnels et<br>séparer composants visuels, appels API, configuration et logique<br>applicative.|
|FE-003|L'application doit proposer une page d'accueil ASPEN et un<br>accès explicite à l'authentification.|
|FE-004|Le parcours de connexion doit rediriger vers Keycloak via OIDC<br>Authorization Code + PKCE.|
|FE-005|Le frontend et les pages Keycloak doivent partager l'identité<br>visuelle Modern SaaS,bleu nuit.|
|FE-006|Le thème clair doit être le thème initial ; un mode sombre<br>sélectionnable doit être disponible.|
|FE-007|Le frontend doit proposer les écrans d'accueil, de<br>connexion/retour OIDC, de tableau de bord, de gestion des<br>projets,deprofil et deparamètres.|
|FE-008|Les routes et composants protégés doivent tenir compte de<br>l'état de connexion et des droits récupérés, sans remplacer les<br>contrôles backend.|
|FE-009|Les appels aux trois microservices doivent utiliser des clients API<br>distincts et transmettre le Bearer access token lorsque requis.|
|FE-010|Les états de chargement, erreurs réseau, erreurs d'autorisation<br>et sessions expirées doivent êtregérés de manière cohérente.|
|FE-011|L'interface doit être responsive et utilisable sur les tailles d'écran<br>desktop,tablette et mobile.|
|FE-012|Les composants et parcours essentiels doivent être couverts par<br>des tests unitaires et d'intégration frontend.|



## **17. Exigences remplacées et statut des décisions** 

Les exigences AUTH-001 à AUTH-010 de la version 1.1, qui prévoyaient POST /api/v1/auth/login avec transmission email/mot de passe à Keycloak via Direct Access Grants (grant_type=password), sont RETIRÉES et ne doivent pas être implémentées. L'authentification passe désormais directement par le flux OIDC du client web vers Keycloak. 

Les exigences AUTH-GOOGLE relatives à la fédération Google sont conservées dans leur intention, mais leur mise en œuvre est précisée par les exigences OIDC- et le modèle d'accès Google de la présente version. Les décisions antérieures de provisioning contrôlé (utilisateurs existants liés de manière sécurisée et nouvelles demandes soumises à approbation) restent applicables. 

## **18. Livrables complémentaires** 

- Maquettes visuelles validées de l'accueil ASPEN, du parcours de connexion, du tableau de bord et de la gestion des projets. 

- Thème Keycloak personnalisé reprenant l'identité visuelle ASPEN. 

- Configuration documentée du realm aspen, du client OIDC, des redirect URIs, des web origins et des paramètres de session. 

- Contrat d'intégration frontend–Keycloak et frontend–trois microservices. 

- Matrice des routes frontend, états d'authentification, permissions et comportements d'erreur. 

- Plan de tests OIDC, Google SSO, compte ASPEN non actif, expiration de session, déconnexion et accès API. 

## **19. Historique des versions** 

|**Version**|**Date**|**Évolution**|
|---|---|---|
|1.4|06/12/2026|Périmètre incrémental Identity Service et<br>politique Google avec demande d'accès<br>soumise à approbation.|
|1.5|06/12/2026|Remplacement du login Direct Access<br>Grants par OIDC Authorization Code +<br>PKCE ; authentification directe via<br>Keycloak ; ajout du frontend React, du<br>thème Keycloak ASPEN et de l'identité<br>visuelle Modern SaaS bleu nuit, thème<br>clair avec mode sombre.|



**AVENANT — ADOPTION DU TEMPLATE FRONTEND AURORA** 

#### **Version 1.6 — 6 décembre 2026** 

## **20. Objet de la mise à jour** 

La présente version précise la base technique du frontend ASPEN à partir de l'archive fournie par le porteur du projet : « aurora-free-v1.0.0.zip ». Le frontend ne sera pas créé de zéro : le template Aurora Free constitue le socle initial à adapter. Les décisions fonctionnelles et visuelles de la version 1.5 restent applicables, sauf précision ou remplacement explicite dans cet avenant. 

## **21. Template frontend de référence** 

Le projet frontend ASPEN doit partir du template Aurora Free React Material UI v1.0.0 fourni. L'analyse de son archive confirme l'utilisation de React 19, Vite 7, TypeScript 5.9 dans les dépendances de développement, React Router 7, Material UI 7, Emotion et Sass. Le code applicatif livré est déjà majoritairement écrit en TypeScript/TSX. 

Le template fournit notamment les pages Dashboard, Users, Account, Starter, Login, Sign up et Error 404, ainsi que des composants de navigation, de mise en page, de formulaires, de tableaux, de graphiques et de paramètres. Ces éléments constituent des bases de réutilisation et non des fonctionnalités ASPEN déjà terminées. 

### **21.1 Stack frontend retenue** 

|**Élément**|**Technologie constatée / retenue**|**Décision**|
|---|---|---|
|Framework UI|React 19|Conserver|
|Langage|TypeScript 5.9 / TSX|Conserver et utiliser pour les nouveaux<br>développements|
|Build et serveur de développement|Vite 7|Conserver|
|Routage|React Router 7|Conserver et adapter les routes|
|Bibliothèque de composants|Material UI 7 (MUI)|Conserver ; ne pas remplacer par Tailwind<br>CSS|
|Moteur de styles MUI|Emotion|Conserver|
|Styles complémentaires|Sass|Conserver|
|Icônes|Iconify|Réutiliser lorsquepertinent|
|Tableaux|MUI X Data Grid|Réutiliser et adapter|
|Graphiques|ECharts / echarts-for-react|Réutiliser pour les indicateurs ASPEN<br>pertinents|
|Authentification OIDC|keycloak-js|Dépendance à ajouter et intégrer|
|Client HTTP|Axios|Dépendance à ajouter si retenue pour les<br>appels REST|
|Validation de formulaires|À arbitrer selon les composants MUI<br>existants et les besoins|Ne pas imposer React Hook Form/Zod<br>avant analyse|
|Tests frontend|À définir dans leplan de réalisation|Ajouter une stratégie de tests adaptée|



### **21.2 Éléments Aurora à réutiliser** 

|**Zone**|**Réutilisationprévue**|
|---|---|
|Structure générale|App, layouts MainLayout et AuthLayout, navigation latérale,<br>barre supérieure, pied depage etgestion des routes.|
||Dashboard/Analytics comme point de départ du tableau de bord|
|Pages|; Users comme base possible de l'annuaire ; Account comme<br>base duprofil;Starter comme base des nouvellespages.|
|Authentification visuelle|Les pages Login et Sign up servent de références visuelles ou de<br>points de départ, mais leur logique de connexion locale doit être<br>remplacéepar leparcours OIDC Keycloak.|
||Composants communs, formulaires, tableaux, pagination,|
|Composants|menus, notifications, chargement, graphiques et composants de<br>navigation.|



ThemeProvider, thème MUI, palette, typographie et overrides de composants existants. 

Thème 

### **21.3 Éléments à adapter ou remplacer** 

- Remplacer l'identité Aurora (nom, logo, textes, favicons, assets de marque et métadonnées de page) par l'identité ASPEN. 

- Adapter la palette MUI pour appliquer le bleu nuit ASPEN comme couleur principale, avec une hiérarchie de couleurs secondaires, d'accentuation, d'état et de contraste cohérente. 

- Conserver le thème clair comme thème par défaut et développer/configurer un véritable thème sombre. L'archive fournie définit actuellement uniquement le color scheme clair (dark: false) ; le mode sombre demandé n'est donc pas déjà livré et devra être réalisé. 

- Adapter la navigation et les routes aux domaines ASPEN : tableau de bord, organisations, projets, ressources, identité/profil, préférences et administration selon les permissions. 

- Remplacer les données statiques et exemples du template par des appels aux APIs ASPEN ; ne pas considérer les données de démonstration comme des données métier. 

- Remplacer le formulaire Login local par un déclenchement OIDC vers Keycloak et traiter le retour OIDC de façon sécurisée. 

- Le formulaire Sign up du template ne doit pas créer directement un compte actif. Il doit être adapté au parcours de demande d'accès ASPEN soumis à approbation, ou retiré si le parcours dédié n'est pas encore implémenté. 

- Retirer ou adapter les pages, menus, composants et dépendances qui ne sont pas utiles au périmètre ASPEN après analyse de leur utilisation. 

## **22. Architecture cible du frontend basée sur Aurora** 

L'organisation exacte des fichiers devra partir de la structure existante d'Aurora. La cible est une organisation par domaines fonctionnels, obtenue progressivement sans réécriture globale du template. Les composants de présentation communs et les layouts restent mutualisés ; chaque domaine ASPEN regroupe ses pages, composants, hooks, types et logique de présentation propres. 

src/ app/                 # providers, configuration globale et intégration de l'application routes/              # routes publiques, protégées et gestion des layouts layouts/             # layouts authentifié et public, navigation components/          # composants communs réutilisables features/ authentication/ dashboard/ identity/ organizations/ projects/ resources/ settings/ services/ keycloak/           # client OIDC et gestion du cycle de connexion identity/           # client API Identity Service security/           # client API Security Service project-management/ # client API Project Management Service theme/                # thème MUI ASPEN clair/sombre et design tokens types/ utils/ 

## **23. Exigences complémentaires relatives à Aurora** 

|**Référence**<br>AUR-001|**Exigence**<br>Le frontend ASPEN doit être construit à partir de l'archive Aurora<br>Free v1.0.0 fournie, sauf décision ultérieure de remplacement<br>motivée.|
|---|---|
|AUR-002|Les dépendances et conventions déjà présentes dans Aurora<br>doivent être privilégiées lorsqu'elles répondent au besoin<br>ASPEN.|
|AUR-003|Material UI et Emotion doivent rester la base de composants et<br>de styles ; Tailwind CSS n'est pas retenu dans la baseline<br>actuelle.|
|AUR-004|React Router 7 et les layouts Aurora doivent être adaptés aux<br>routes et espaces fonctionnels ASPEN.|
|AUR-005|Les pages et composants de démonstration doivent être reliés<br>aux APIs réelles ou clairement identifiés comme données de<br>démonstrationpendant le développement.|
|AUR-006|Le thème ASPEN doit être défini dans le système de thème MUI<br>existant et utiliser le bleu nuit validé comme couleurprincipale.|
|AUR-007|Le thème clair doit être actif par défaut ; un color scheme<br>sombre complet doit être ajouté, car le template fourni ne<br>l'implémentepas dans sa configuration actuelle.|
|AUR-008|Le thème et les préférences d'affichage doivent permettre de<br>basculer entre clair et sombre et de conserver le choix selon une<br>politique depersistance définie lors de l'implémentation.|
|AUR-009|Le parcours Login Aurora doit être remplacé par le flux OIDC<br>Authorization Code + PKCE vers Keycloak.|
|AUR-010|Le parcours Sign up Aurora doit respecter le processus ASPEN<br>de demande d'accès et d'approbation ; il ne doit pas activer<br>automatiquement un compte.|
||Les nouveaux développements frontend doivent utiliser|
|AUR-011|TypeScript/TSX et respecter progressivement les conventions de<br>typage duprojet.|
||Les composants, pages et dépendances non utilisés doivent être|
|AUR-012|recensés avant suppression afin d'éviter de casser les<br>fonctionnalités réutilisées.|



## **24. Conséquences sur la conception et les livrables** 

- Les maquettes ASPEN doivent être conçues en tenant compte des composants, layouts et contraintes de Material UI/Aurora afin de faciliter leur intégration. 

- Les maquettes doivent couvrir au minimum l'accueil, le parcours de connexion/retour OIDC, le tableau de bord et la gestion des projets. 

- Le thème Keycloak doit être personnalisé séparément pour reprendre l'identité ASPEN ; il ne réutilise pas directement le runtime React du dashboard. 

- Une analyse technique de l'archive doit précéder les modifications : inventaire des routes, composants, providers, thème, dépendances, scripts et éléments de démonstration. 

- Le frontend reste indépendant des trois microservices. Il communique avec chacun par REST/JSON selon les contrats d'API et les règles de sécurité définis. 

## **25. Historique des versions** 

|**Version**|**Date**|**Évolution**|
|---|---|---|
|||Authentification OIDC Authorization Code|
|1.5|06/12/2026|+ PKCE, frontend React et identité visuelle<br>ASPEN.|
|||Adoption du template Aurora Free v1.0.0|
|1.6|06/12/2026|comme socle frontend ; stack confirmée|
|||depuis l'archive : React 19,TypeScript 5.9,|



Vite 7, React Router 7, Material UI 7, Emotion, Sass ; réutilisation des pages/composants et adaptation du thème clair/sombre, de l'identité ASPEN et du parcours OIDC. 


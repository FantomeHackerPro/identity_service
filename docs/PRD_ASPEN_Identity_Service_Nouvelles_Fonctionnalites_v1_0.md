**ASPEN** 

# PRODUCT REQUIREMENTS DOCUMENT 

## **Identity Service — Nouvelles fonctionnalités uniquement** 

Version 1.0 — 6 décembre 2026 

Document complémentaire au socle déjà implémenté 

## **Contrôle du document** 

|**Élément**|**Valeur**|
|---|---|
|**Document**|PRD complémentaire — ASPEN Identity Service|
|**Objet**|Spécifier uniquement les fonctionnalités restant à<br>concevoir et intégrer après validation de la phase 1|
|**Socle existant exclu**|Identity, Account, intégration Keycloak de base et Audit —<br>considérés implémentés et validés par le porteur du<br>projet|
|**Nouveaux modules couverts**|Session, Directory, Storage, Professional, Preferences|
|**Statut**|Document de travail fonctionnel et technique à valider<br>avant implémentation|
|**Référence**|PRD ASPEN Identity Service historique et décisions<br>validées dans les échanges|



## **1. Objet et règle de périmètre** 

Ce document est un PRD incrémental. Il ne remplace pas le PRD historique et ne redécrit pas les fonctionnalités déjà implémentées et vérifiées. Il constitue la spécification de travail des seuls nouveaux modules à intégrer dans le microservice ASPEN Identity Service. 

Le code source transmis contient déjà les modules identity, account, keycloak et audit, leurs contrôleurs, services, repositories, migrations V1 à V5 et tests associés. Le présent document les considère comme le socle existant, conformément à la validation de phase 1 faite par le porteur du projet. Les fonctionnalités de ces modules ne sont donc pas reprises comme exigences nouvelles. 

Une fonctionnalité transversale déjà fournie par le socle (validation JWT, gestion des erreurs, corrélation, pagination commune, configuration, client Security Service ou Audit) doit être réutilisée. Le présent PRD ne demande pas de la reconstruire ; il précise uniquement son usage par les nouveaux modules. 

## **2. Périmètre du présent incrément** 

|**Ordre**|**Module**|**État de départ retenu**|**Finalité de l'incrément**|
|---|---|---|---|
|**1**|Session|À créer|Sessions actives Keycloak,<br>révocation, historique de<br>connexion et réconciliation|
|**2**|Directory|À créer|Recherche et consultation<br>contrôlée des identités et<br>profils visibles|
|**3**|Storage|À créer|Métadonnées, références<br>et cycle de vie des fichiers<br>de profil|
|**4**|Professional|À créer|Compétences,<br>expériences, certifications,<br>formations, langues et<br>disponibilités|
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
|**Sessions actives**|Interrogées auprès de Keycloak ; la projection locale n'est<br>pas une seconde source de vérité.|
|**Historique**|Keycloak pour les événements et PostgreSQL pour<br>l'historique applicatif.|
|**Accès tiers**|Administrateurs autorisés uniquement, selon permissions<br>et périmètre Security Service.|
|**Rétention**|Configurable par environnement ; valeur par défaut<br>proposée : 90 jours, à confirmer selon exigences légales.|
|**Réconciliation**|Toutes les 60 minutes.|
|**Collecte**|Événements Keycloak comme source principale ; le<br>mécanisme de réception reste à valider selon la version<br>déployée.|
|**Adresse IP**|Adresse complète conservée lorsqu'elle est disponible ;<br>accès restreint et rétention limitée.|



### **5.2 Exigences fonctionnelles** 

|**ID**|**Exigence**|
|---|---|
|**SES-001**|L'utilisateur peut consulter ses sessions actives, avec|
||pagination si nécessaire.|
|**SES-002**|L'utilisateur peut identifier la session courante lorsque|
||Keycloak et le contexte OIDC fournissent cette|
||information.|



|**SES-003**|Les détails exposés sont limités aux informations non<br>secrètes : dates, client, état, adresse IP et user-agent|
|---|---|
||lorsque disponibles.|
|**SES-004**|Un administrateur peut consulter les sessions d'un tiers<br>uniquement après validation de sa permission et de son<br>périmètre.|
|**SES-005**|L'utilisateur peut demander la révocation d'une session<br>lui appartenant.|
|**SES-006**|L'utilisateur peut révoquer ses autres sessions en<br>préservant la session courante lorsque le fournisseur le<br>permet.|
|**SES-007**|Un administrateur habilité peut révoquer une session ou<br>toutes les sessions d'un utilisateur dans son périmètre.|
|**SES-008**|Les événements de connexion et déconnexion reçus de|
||Keycloak sont enregistrés dans l'historique PostgreSQL.|
|**SES-009**|Les demandes et résultats de révocation, y compris les<br>échecs, sont historisés.|
|**SES-010**|Les événements reçus en double sont dédupliqués<br>lorsque leur identifiant ou une clé fiable est disponible.|
|**SES-011**|Une réconciliation avec Keycloak est exécutée toutes les<br>60 minutes.|
|**SES-012**|Le système distingue ACTIVE, EXPIRED, REVOKED et<br>UNKNOWN ; une indisponibilité Keycloak ne constitue<br>pas une expiration/révocation.|
|**SES-013**|L'utilisateur consulte son historique avec filtres temporels<br>et pagination.|
|**SES-014**|Les consultations administratives d'historique respectent<br>les permissions et le périmètre.|
|**SES-015**|Les données sont supprimées ou anonymisées selon la<br>durée de conservation configurée.|
|**SES-016**|Les consultations administratives et révocations|
||sensibles sont tracées par le module Audit existant.|
|**SES-017**|Aucun mot de passe, access token, refresh token ou<br>secret n'est stocké ni journalisé.|
|**SES-018**|L'adresse IP complète et le user-agent sont traités<br>comme données personnelles à accès restreint.|
|**SES-019**|Une révocation n'est déclarée réussie qu'après<br>confirmation de Keycloak.|
|**SES-020**|Les traitements d'événements et de réconciliation sont|
||idempotents et corrélés.|



### **5.3 Modèle de données attendu** 

|**Entité/table**|**Attributsprincipaux**|**Règles**|
|---|---|---|
|**UserSession**|id UUID, keycloakSessionId,|Projection locale d'une session|
||userIdentityId, startedAt, lastSeenAt,<br>endedAt, status, clientId, ipAddress,<br>userAgent, createdAt, updatedAt|observée ; aucun jeton ni secret.|
|**SessionEvent**|id UUID, sessionId nullable,<br>userIdentityId, eventType, result,<br>occurredAt, source, actorIdentityId<br>nullable, ipAddress, userAgent,<br>correlationId,metadata JSONB|Historique append-oriented ;<br>déduplication et rétention<br>configurable.|



### **5.4 API attendue** 

|**Méthode**|**Endpoint**<br>**Fonction**|
|---|---|



|**GET**|/api/v1/sessions/me|Lister mes sessions|
|---|---|---|
|**GET**|/api/v1/sessions/me/current|Consulter ma session courante|
|**GET**|/api/v1/sessions/me/history|Consulter mon historique|
|**DELETE**|/api/v1/sessions/me/{sessionId}|Révoquer une de mes sessions|
|**DELETE**|/api/v1/sessions/me/others|Révoquer mes autres sessions|
|**GET**|/api/v1/sessions/users/{userId}|Lister les sessions d'un utilisateur<br>(admin scoped)|
|**GET**|/api/v1/sessions/users/{userId}/history|Historique d'un utilisateur (admin<br>scoped)|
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
|**DIR-006**|Combiner plusieurs critères de recherche dans une<br>même requête.|
|**DIR-007**|Paginer, trier et limiter les résultats ; appliquer des bornes<br>serveur.|
|**DIR-008**|Appliquer les préférences de visibilité aux résultats et aux<br>détails retournés.|
|**DIR-009**|Respecter les contextes organisationnels et projets<br>fournis par Project Management Service.|
|**DIR-010**|Soumettre toute recherche par adresse électronique à<br>une permission spécifique et empêcher l'énumération<br>abusive.|
|**DIR-011**|Ne retourner que les champs autorisés selon le<br>demandeur, le contexte et la visibilité définie.|
|**DIR-012**|Permettre la consultation d'un profil public/interne<br>détaillé après vérification des droits.|
|**DIR-013**|Exclure les identités suspendues, désactivées ou<br>supprimées des recherches ordinaires, sauf autorisation<br>administrative explicite.|
|**DIR-014**|Journaliser les consultations et recherches<br>administratives/sensibles conformément à la politique<br>Audit.|



**DIR-015** Fournir des réponses cohérentes lorsque Professional ou Preferences est temporairement indisponible : aucune visibilité ne doit être élargie par défaut. 

### **6.2 Règles de visibilité** 

|**Niveau**|**Règle attendue**|
|---|---|
|**PRIVATE**|Visible uniquement par le propriétaire et les acteurs|
||explicitement autorisés.|
|**ORGANIZATION**|Visible dans le contexte organisationnel autorisé, vérifié|
||via Project Management Service.|
|**PROJECT**|Visible dans le contexte du projet autorisé, vérifié via|
||Project Management Service.|



Les champs professionnels peuvent disposer de visibilité individuelle. Les préférences sont prises en compte, mais ne peuvent pas accorder à elles seules un droit que Security Service ou le contexte métier ne confère pas. 

### **6.3 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**GET**|/api/v1/directory/users|Recherche paginée avec filtres|
|**GET**|/api/v1/directory/users/{userId}|Consulter un profil selon visibilité|
|**GET**|/api/v1/directory/users/{userId}/professional-|Consulter les informations|
||profile|professionnelles visibles|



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
|**STO-002**|Permettre le dépôt de justificatifs et documents|
||professionnels autorisés.|
|**STO-003**|Enregistrer les métadonnées du fichier :propriétaire,|



||catégorie, nom original assaini, type MIME détecté, taille,<br>empreinte, clé objet, dates et statut.|
|---|---|
|**STO-004**|Vérifier le type réel, la taille maximale et les règles de<br>contenu avant validation.|
|**STO-005**|Utiliser des transferts sécurisés vers Object Storage (URL<br>pré-signée ou proxy sécurisé selon décision<br>d'architecture).|
|**STO-006**|Ne jamais exposer directement les clés internes ou<br>chemins de stockage aux utilisateurs non autorisés.|
|**STO-007**|Contrôler l'accès à chaque téléchargement selon<br>propriétaire, visibilité et permissions.|
|**STO-008**|Permettre le remplacement et la suppression logique d'un<br>fichier selon les règles de conservation.|
|**STO-009**|Gérer les états d'upload : INITIATED, UPLOADED,<br>VERIFIED, AVAILABLE, REJECTED, DELETED, FAILED.|
|**STO-010**|Détecter et traiter les uploads incomplets ou<br>abandonnés.|
|**STO-011**|Tracer les opérations sensibles de dépôt, consultation et<br>suppression via Audit.|
|**STO-012**|Appliquer des règles de rétention et de<br>suppression/anonymisation compatibles avec le cycle de<br>vie du compte.|
|**STO-013**|Garantir l'idempotence des opérations d'initialisation et<br>de finalisation d'upload.|
|**STO-014**|Limiter les extensions et types MIME autorisés par<br>catégorie documentaire.|
|**STO-015**|Nepas conserver les contenus binaires dans PostgreSQL.|



### **7.1 Modèle de données attendu** 

|**Entité/table**|**Attributsprincipaux**|**Règles**|
|---|---|---|
|**ProfileFile**|id UUID, userIdentityId, category,|Métadonnées uniquement ;|
||originalFileName, objectKey,|objectKey non exposée ; référence|
||contentType, sizeBytes, checksum,<br>status, visibility, createdAt,|vers Object Storage.|
||updatedAt, deletedAt||
|**FileOperation (si nécessaire)**|id UUID, fileId, operationType, status,|À créer uniquement si les opérations|
||idempotencyKey, attempts,<br>createdAt, completedAt, errorCode|asynchrones/reprises ne peuvent pas<br>être suivies par les mécanismes|
|||communs existants.|



### **7.2 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**POST**|/api/v1/profile-files/uploads|Initialiser un dépôt|
|**POST**|/api/v1/profile-files/{fileId}/complete|Finaliser et vérifier un dépôt|
|**GET**|/api/v1/profile-files/me|Lister mes fichiers|
|**GET**|/api/v1/profile-files/{fileId}|Consulter les métadonnées|
|||autorisées|
|**GET**|/api/v1/profile-files/{fileId}/download|Obtenir un accès temporaire sécurisé|
|**DELETE**|/api/v1/profile-files/{fileId}|Demander la suppression|



### **7.3 Sécurité et critères d'acceptation** 

- Contrôle du propriétaire et des autorisations avant tout accès ou téléchargement. 

- Validation du type MIME réel, de la taille et de la catégorie ; nom original traité comme donnée non fiable. 

- Accès temporaire, durée courte et non-publicité des objets privés. 

- Un fichier uploadé n'est AVAILABLE qu'après vérification de son existence et de son intégrité. 

- Les suppressions respectent les obligations de conservation et le workflow de suppression/anonymisation du compte. 

- Une panne Object Storage n'entraîne pas la perte des métadonnées ni une confirmation erronée 

   - d'upload/suppression. 

## **8. Module Professional** 

Objectif : permettre à chaque utilisateur de constituer et maintenir un profil professionnel structuré, réutilisable dans l'annuaire et les fonctionnalités collaboratives. 

|**ID**|**Exigence**|
|---|---|
|**PRO-001**|Gérer plusieurs compétences par utilisateur.|
|**PRO-002**|Proposer un catalogue de compétences et permettre des<br>compétences personnalisées contrôlées.|
|**PRO-003**|Associer à chaque compétence un niveau de maîtrise<br>selon une échelle documentée.|
|**PRO-004**|Gérer plusieurs expériences professionnelles avec<br>employeur, poste, période, description et localisation<br>facultative.|
|**PRO-005**|Gérer les certifications avec organisme, référence, date<br>d'obtention et expiration éventuelle.|
|**PRO-006**|Distinguer les certifications déclarées des certifications<br>vérifiées.|
|**PRO-007**|Gérer les diplômes et formations avec établissement,<br>intitulé, période et statut.|
|**PRO-008**|Gérer plusieurs langues avec niveau de maîtrise.|
|**PRO-009**|Gérer les liens professionnels : site personnel, LinkedIn,<br>portfolio et autres liens autorisés.|
|**PRO-010**|Gérer les informations complémentaires<br>professionnelles, dont ville et pays si l'utilisateur choisit<br>de les publier.|
|**PRO-011**|Déclarer une disponibilité professionnelle avec périodes<br>de validité.|
|**PRO-012**|Conserver l'historique des périodes de disponibilité.|
|**PRO-013**|Permettre une vérification administrative des éléments<br>concernés selon permission.|
|**PRO-014**|Permettre la modification, l'archivage et la suppression<br>logique des éléments du profil.|
|**PRO-015**|Appliquer une visibilité par élément et exposer les<br>données via Directory selon le contexte autorisé.|
|**PRO-016**|Valider la cohérence des dates, niveaux, URL et<br>références de certification.|
|**PRO-017**|Ne pas présenter une information déclarée comme<br>vérifiée sanspreuve de validation.|



### **8.1 Modèle de données attendu** 

|**Entité**|**Rôle**|
|---|---|
|**UserProfessionalProfile**|Informations générales professionnelles et préférences|
||de présentation.|
|**Skill / UserSkill**|Catalogue et compétences déclarées avec niveau et<br>visibilité.|
|**UserProfessionalExperience**|Expériences, employeurs, postes et périodes.|
|**Certification**|Certifications déclarées, vérification et dates.|
|**UserEducation**|Diplômes et formations.|



|**Language / UserLanguage**|Langues et niveaux.|
|---|---|
|**UserAvailabilityHistory**|Périodes de disponibilité et historique.|
|**UserProfessionalLink**|Liens externesprofessionnels.|



### **8.2 API attendue** 

|**Méthode**|**Endpoint**|**Fonction**|
|---|---|---|
|**GET**|/api/v1/professional/me|Consulter mon profil professionnel|
|**PUT**|/api/v1/professional/me|Créer ou remplacer les informations<br>générales|
|**PATCH**|/api/v1/professional/me|Modifier partiellement les<br>informations générales|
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
|**PRE-002**|Permettre de configurer les préférences de notification<br>par catégorie et canal, en coordination avec Notification<br>Service.|
|**PRE-003**|Permettre de définir la visibilité générale du profil.|
|**PRE-004**|Permettre de définir la visibilité individuelle des champs<br>personnels pris en charge.|
|**PRE-005**|Permettre de définir la visibilité des compétences.|
|**PRE-006**|Permettre de définir la visibilité des certifications.|
|**PRE-007**|Permettre de définir la visibilité des langues.|
|**PRE-008**|Permettre de définir la visibilité des expériences,<br>formations, liens et disponibilités.|
|**PRE-009**|Distinguer les contextes PRIVATE, ORGANIZATION et<br>PROJECT.|
|**PRE-010**|Appliquer une valeur par défaut restrictive lorsqu'une<br>préférence est absente.|
|**PRE-011**|Empêcher une préférence utilisateur de désactiver une<br>notification de sécurité obligatoire selon les politiques<br>ASPEN.|
|**PRE-012**|Permettre la consultation et la mise àjour des|



||préférences du propriétaire.|
|---|---|
|**PRE-013**|Permettre une consultation administrative uniquement si|
||une permission explicite le permet.|
|**PRE-014**|Tracer les modifications sensibles de confidentialité et de|
||visibilité.|



### **9.1 Modèle de données attendu** 

|**Entité/table**|**Attributsprincipaux**|**Règles**|
|---|---|---|
|**UserPreferences**|id UUID, userIdentityId, locale,|Un enregistrement par identité ;|
||notificationSettings JSONB ou|valeurs validées contre les options|
||structure normalisée, createdAt,|supportées.|
||updatedAt||
|**UserFieldVisibility**|id UUID, userIdentityId, fieldKey,<br>visibility,updatedAt|Unicité identité + champ ; valeurs<br>PRIVATE,ORGANIZATION,PROJECT.|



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
|**Recherche d'un collaborateur**|Directory, Professional, Preferences,<br>Security, PM|Recherche professionnelle, filtrage<br>par visibilité et validation du<br>périmètre.|
|**Affichage d'un profil**|Directory, Identity, Professional,<br>Preferences|Composition des informations<br>accessibles uniquement.|
|**Ajout d'une pièce justificative**|Storage, Professional, Object<br>Storage, Audit|Dépôt sécurisé, métadonnées,<br>association au profil et traçabilité.|
|**Suspension d'un compte**|Account existant, Session, Keycloak,<br>Audit|Révocation des sessions selon le<br>workflow existant et conservation de<br>l'historique.|
|**Suppression/anonymisation**|Account existant, Storage,<br>Professional, Preferences, Audit|Appliquer les règles de conservation,<br>suppression ou anonymisation sans<br>casser les références historiques.|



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
|**DEC-STO-01**|Object Storage|Choisir fournisseur, protocole,<br>upload direct ou proxy, URL pré-<br>signée et antivirus/scanning.|
|**DEC-STO-02**|Politique fichiers|Définir tailles, formats, catégories,<br>rétention et suppression.|
|**DEC-DIR-01**|Recherche|Définir les champs indexés, stratégie<br>de recherche et exigences de<br>performance.|
|**DEC-PRO-01**|Échelles professionnelles|Valider niveaux de compétences et<br>langues, référentiels et valeurs<br>contrôlées.|
|**DEC-PRE-01**|Valeurs de visibilité|Valider valeurs par défaut par champ<br>et les exceptions par contexte.|
|**DEC-CROSS-01**|Permissions|Valider les noms définitifs des<br>permissions avec SecurityService.|



Note de gouvernance : les noms d'API, entités et permissions présentés dans ce PRD sont des propositions de contrat à valider. Ils ne doivent pas être considérés comme des implémentations déjà existantes. 


**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

# ASPEN 

### PRODUCT REQUIREMENTS DOCUMENT 

## **Intégration du microservice Security Service** 

Identity Service  •  Project Management Service 

Version 1.0 — 11 décembre 2026 

Statut : spécification d’intégration basée sur le contrat OpenAPI fourni Référence API : ASPEN Security Service API v1 — OpenAPI 3.1.0 

ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

#### **Contrôle du document** 

|**Champ**|**Valeur**|
|---|---|
|**Produit**|ASPEN — plateforme web de gestion et simulation de<br>projets|
|**Composants concernés**|aspen-identity-service ; aspen-project-management-<br>service ; aspen-security-service|
|**Document**|PRD d’intégration interservices|
|**Version**|1.0|
|**Périmètre**|Consommation des décisions d’autorisation, gestion des<br>erreurs, sécurité JWT et tests|
|**Stack cible**|Java 25, Spring Boot, Maven, PostgreSQL, REST/JSON,<br>Keycloak|
|**Contrat de référence**|Fichier docs.json transmis par le porteur du projet|
|**Base URL observée dans OpenAPI**|http://localhost:8081 — environnement local uniquement|
|**Statut**|Base de travail;arbitrages listés en section 17|



##### **Historique des versions** 

|**Version**|**Date**|**Description**|
|---|---|---|
|**1.0**|11/12/2026|Première version fondée sur le fichier<br>OpenAPI 3.1.0 transmis.|



#### **1. Résumé exécutif** 

Ce PRD définit les exigences permettant à Identity Service et Project Management Service de consommer ASPEN Security Service pour obtenir une décision d’autorisation centralisée. Security Service reste propriétaire du catalogue de permissions, des rôles, des affectations, des politiques, des décisions ALLOW/DENY et de l’audit de sécurité. Les services consommateurs restent propriétaires de leurs données et de l’application effective du refus ou de l’autorisation. 

Le choix d’architecture validé est la transmission directe du JWT utilisateur Keycloak entre microservices ASPEN (option B). Le service consommateur valide d’abord localement le JWT reçu du frontend, puis le transmet à Security Service dans l’en-tête Authorization: Bearer. Le frontend React n’appelle jamais Security Service directement. 

#### **2. Objectifs** 

- Centraliser les décisions d’autorisation au lieu de dupliquer les règles RBAC/ABAC dans les microservices. 

- Permettre à Identity et Project Management de vérifier les droits avant toute opération protégée. 

- Conserver le JWT utilisateur comme preuve de l’identité de l’acteur lors du passage interservices. 

- Assurer une traçabilité corrélable des décisions et des changements de droits. 

- Standardiser les erreurs, les timeouts, les tests et la configuration des clients REST. 

#### **3. Périmètre et hors périmètre** 

##### **3.1 Inclus** 

- Client REST interne Security dans Identity Service et Project Management Service. 

- Transmission du JWT utilisateur selon l’option B. 

- Appel de POST /api/v1/authorization/decisions et interprétation de la réponse. 

- Construction du contexte d’autorisation depuis des données fiables détenues par le service métier. 

- Gestion des refus, erreurs HTTP, timeouts et indisponibilités (fail closed). 

ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

###### **ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

- Propagation du correlation/trace ID et journalisation sans exposer les tokens. 

- Tests unitaires, tests d’intégration et tests de sécurité. 

##### **3.2 Hors périmètre** 

- Authentification utilisateur, mot de passe, MFA et émission de JWT : Keycloak. 

- Gestion des organisations, projets, adhésions et ressources : Project Management Service. 

- Gestion du cycle de vie des identités et des comptes : Identity Service. 

- Administration complète des rôles, permissions et politiques : Security Service, sauf besoin explicitement consommé par les services. 

- Appel direct de Security Service depuis le frontend React. 

- Modification des données d’un autre microservice par accès SQL direct. 

#### **4. Architecture et principes obligatoires** 

|**Composant**|**Responsabilité dans le flux**|
|---|---|
||Authentifie l’utilisateur auprès de Keycloak via OIDC|
|**Frontend React / aspen-frontend**|Authorization Code + PKCE, puis appelle les API métier<br>avec le JWT. Aucun appel direct à Security.|
|**Keycloak / realm aspen**|Authentifie l’utilisateur et émet le JWT. Le token destiné<br>aux API doit inclure l’audience requise.|
|**Identity Service**|Valide localement le JWT, identifie l’acteur, prépare la<br>demande d’autorisation et appelle Security.|
|**Project Management Service**|Valide localement le JWT, vérifie les faits métier et la<br>portée de la ressource, puis appelle Security.|
||Authentifie le bearer JWT selon sa configuration, évalue|
|**Security Service**|les rôles/permissions/politiques et renvoie ALLOW ou<br>DENY.|



###### Règles structurantes : 

- Chaque microservice conserve sa base de données dédiée ; aucune jointure ni lecture directe des bases voisines. 

- Le JWT utilisateur est transmis sans être décodé puis reconstruit ou modifié par le service appelant. 

- Le service appelant ne fait jamais confiance à un actorId fourni par le frontend : il le dérive du JWT validé et/ou d’une correspondance stable confirmée avec Identity. 

- Le service appelant construit resourceType, resourceId, scopeType et scopeId à partir de la ressource qu’il contrôle. 

- Security Service n’est pas appelé par le navigateur. 

- Une décision ALLOW est nécessaire mais ne remplace pas les validations métier locales. 

- Tout échec du contrôle centralisé entraîne un refus de l’opération protégée. 

#### **5. Flux nominal d’autorisation** 

1. Le frontend envoie une requête métier au service concerné avec Authorization: Bearer <JWT utilisateur>. 

2. Le service consommateur valide localement signature, issuer, expiration et audience du JWT. 

3. Le service récupère l’acteur depuis les claims validés ; il ne fait pas confiance à une identité transmise dans le corps HTTP. 

4. Le service vérifie que la ressource existe et établit son type et sa portée depuis ses propres données. 

5. Le service appelle POST /api/v1/authorization/decisions en transmettant le même JWT utilisateur dans Authorization. 

6. Le corps JSON contient actorId, action, resourceType, resourceId, scopeType, scopeId et context selon les besoins. 

7. Security Service évalue les droits et renvoie une réponse AuthorizationDecisionResponse. 

8. Si decision=ALLOW, le service consommateur poursuit l’opération métier ; si DENY, il renvoie un refus au client. 

9. Le service journalise decisionId, reasonCode et correlationId, sans enregistrer le JWT. 

ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

#### **6. Contrat OpenAPI réellement disponible** 

Le fichier transmis annonce OpenAPI 3.1.0, titre « ASPEN Security Service API », version v1, serveur local http://localhost:8081 et sécurité globale bearerAuth de type HTTP Bearer / JWT. 

##### **6.1 Endpoint central à utiliser pour l’intégration** 

|**Méthode et route**|**Usage**|**Réponse nominale**|
|---|---|---|
|**POST**<br>**/api/v1/authorization/decisions**|Évaluer une demande d’autorisation|200 —<br>AuthorizationDecisionResponse|



Le contrat décrit les réponses d’erreur 400 (requête invalide), 401 (authentification requise) et 403 (accès refusé). 

##### **6.2 Corps AuthorizationDecisionRequest** 

|**Champ**|**Type / contraintes OpenAPI**|**Règle d’intégration**|
|---|---|---|
|**actorId**|string, maxLength 128 ; requis|Identifiant stable de l’utilisateur<br>ASPEN ; issu du contexte authentifié,<br>pas du frontend.|
|**action**|string, maxLength 128 ; requis|Code atomique présent dans le<br>catalogue, par ex. project.read<br>(exemple OpenAPI).|
|**resourceType**|string, maxLength 64|Type de ressource visée.|
|**resourceId**|string, maxLength 128|Identifiant de la ressource, si<br>applicable.|
|**scopeType**|PLATFORM | ORGANIZATION |<br>PROJECT|Portée de l’autorisation.|
|**scopeId**|string, maxLength 128|Obligatoire pour<br>ORGANIZATION/PROJECT et interdit<br>pour PLATFORM, selon la description<br>OpenAPI.|
|**context**|object<string,string>|Contexte complémentaire fiable et<br>minimal;facultatif.|



Le contrat marque actorId et action comme requis. Les champs resourceType, resourceId, scopeType et scopeId ne sont pas déclarés requis par le schéma OpenAPI, même si les règles métier peuvent les rendre nécessaires. Les consommateurs doivent appliquer les règles de cohérence décrites et faire évoluer le contrat si une validation stricte est souhaitée. 

##### **6.3 Réponse AuthorizationDecisionResponse** 

|**Champ**|**Type / signification**|
|---|---|
|**decision**|ALLOW ou DENY|
|**decisionId**|Identifiant unique de décision pour l’audit|
|**reasonCode**|Code stable : ALLOWED, MISSING_PERMISSION,<br>UNKNOWN_ACTION, INCOHERENT_SCOPE,<br>ACCOUNT_INACTIVE, ACCOUNT_STATUS_UNAVAILABLE<br>(description OpenAPI)|
|**policyVersion**|Version de politique évaluée ; la description indique null<br>au MVP|
|**evaluatedAt**|Horodatage ISO date-time UTC|
|**correlationId**|Identifiant de corrélationpropagé|



Règle de traitement : seul le littéral decision=ALLOW autorise la poursuite. Toute valeur absente, inconnue, illisible ou incohérente est traitée comme un refus. 

ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

##### **6.4 Autres familles de routes exposées** 

|**Famille**|**Routes repérées dans le contrat**|**Usage dans l’intégration métier**|
|---|---|---|
||GET /api/v1/roles ; GET/PUT /api/v1/roles/{id} ;<br>POST /api/v1/roles ; POST|Administration / consultation des|
|**Roles**|/api/v1/roles/{id}/state ; GET/POST<br>/api/v1/roles/{id}/permissions ; DELETE<br>/api/v1/roles/{id}/permissions/{permissionCode}|rôles. Pas nécessaire à chaque<br>contrôle métier.|
|**Permissions**|GET /api/v1/permissions ; GET/PUT<br>/api/v1/permissions/{id} ; POST<br>/api/v1/permissions ; POST<br>/api/v1/permissions/{id}/state|Catalogue des permissions.|
|**Assignments**|GET /api/v1/assignments ; GET<br>/api/v1/assignments/{id} ; POST<br>/api/v1/assignments ; POST<br>/api/v1/assignments/{id}/state ; GET<br>/api/v1/assignments/effective-rights|Affectations et consultation des<br>droits effectifs.|
||GET /api/v1/policies ; GET/PUT||
|**Policies**|/api/v1/policies/{id} ; POST /api/v1/policies ;<br>POST /api/v1/policies/{id}/state|Administration des politiques.|
|**Audit**|GET /api/v1/audit/decisions ; GET<br>/api/v1/audit/changes|Consultation des journaux<br>d’audit, sous autorisation.|
|**Decisions**|POST /api/v1/authorization/decisions|Endpoint à utiliser dans les<br>contrôles d’accès.|



Les routes de gestion sont présentes dans l’OpenAPI mais leur utilisation par les services consommateurs doit rester limitée au besoin fonctionnel. Les services ne doivent pas recalculer localement les permissions à partir de ces endpoints si une décision centrale est requise. 

#### **7. Exigences fonctionnelles communes** 

|**ID**|**Exigence**|**Description**|
|---|---|---|
|**SEC-INT-F-001**|Client REST|Chaque service consommateur doit<br>disposer d’un client HTTP dédié vers<br>Security Service, configuré par URL<br>externe.|
|||Le client doit transmettre le JWT|
|**SEC-INT-F-002**|JWT transmis|utilisateur entrant dans l’en-tête<br>Authorization: Bearer, sans le<br>journaliser ni le modifier.|
|**SEC-INT-F-003**|Validation locale|Le service consommateur doit valider<br>le JWT avant tout appel à Security.|
|||actorId doit provenir d’un claim validé|
|**SEC-INT-F-004**|Identité acteur|ou d’une correspondance d’identité<br>documentée ; jamais d’une valeur<br>arbitraire du frontend.|
|||Le service métier doit construire les|
|**SEC-INT-F-005**|Contexte ressource|identifiants de ressource et de portée<br>à partir de ses propres données.|
|||Seule une réponse 200 contenant|
|**SEC-INT-F-006**|Décision stricte|decision=ALLOW permet de<br>poursuivre.|
|||DENY entraîne l’arrêt de l’opération|
|**SEC-INT-F-007**|Refus|et une réponse 403 côté API métier,<br>sauf règle de confidentialité imposant<br>404.|



ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

|**SEC-INT-F-008**|Fail closed|Timeout, indisponibilité, erreur<br>réseau, 5xx, réponse vide ou invalide :<br>l’opération protégée est refusée.|
|---|---|---|
|**SEC-INT-F-009**|Traçabilité|decisionId et correlationId sont<br>propagés dans les logs applicatifs<br>lorsque disponibles.|
|**SEC-INT-F-010**|Minimisation|context ne contient que les attributs<br>nécessaires à la décision ; aucune<br>donnée sensible superflue.|
|**SEC-INT-F-011**|Aucune dépendance DB|Les consommateurs n’accèdent<br>jamais à security_db.|
|||Le client doit suivre le contrat|
|**SEC-INT-F-012**|Contrats versionnés|OpenAPI versionné et être couvert par<br>des tests de contrat.|



#### **8. Exigences spécifiques à Identity Service** 

Identity Service est propriétaire de l’identité ASPEN, du profil, du statut et du cycle de vie du compte. Il sollicite Security pour les opérations soumises à des droits administratifs ou à une politique d’accès. Il ne devient pas propriétaire des rôles et permissions. 

- Avant une opération d’administration d’un compte, vérifier la permission correspondante, par exemple un code de catalogue à confirmer tel que identity.account.update. 

- Pour les opérations portant sur le compte de l’utilisateur lui-même, définir explicitement les règles self-service et les exceptions ; ne pas supposer qu’un rôle administratif est requis. 

- actorId doit être l’identifiant ASPEN stable correspondant au sujet authentifié. La correspondance entre le claim Keycloak (sub) et l’identifiant ASPEN doit être déterministe. 

- Le statut de compte reste détenu par Identity. Security peut s’appuyer sur son mécanisme de vérification du statut, mais Identity ne doit pas déléguer à Security la mise à jour du compte. 

- Ne pas appeler Security pour les endpoints publics ou les opérations explicitement exemptées après validation de la matrice de sécurité. 

##### **8.1 Exemples de points de contrôle à cartographier** 

|**Opération Identity**|**Action depermission(à valider)**|**Portéeprobable**|
|---|---|---|
|**Consulter un profil utilisateur**|identity.profile.read|PLATFORM ou self-service|
|**Modifier un profil**|identity.profile.update|PLATFORM ou self-service|
|**Suspendre / réactiver un compte**|identity.account.status.update|PLATFORM|
|**Consulter l’audit d’identité**|identity.audit.read|PLATFORM|



Les codes de permission ci-dessus sont des exemples de conception, pas des codes attestés par le fichier OpenAPI fourni. Ils doivent être remplacés par les codes réellement présents dans le catalogue Security. 

#### **9. Exigences spécifiques à Project Management Service** 

Project Management Service est propriétaire des organisations, projets, adhésions, ressources et données métier. Il doit établir la portée réelle de la ressource avant d’interroger Security. 

- Pour une opération sur une organisation, transmettre scopeType=ORGANIZATION et scopeId égal à l’identifiant de l’organisation. 

- Pour une opération sur un projet, transmettre scopeType=PROJECT et scopeId égal à l’identifiant du projet ; resourceType/resourceId décrivent la ressource cible. 

ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

###### **ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

- Pour une action globale, utiliser scopeType=PLATFORM et omettre scopeId. 

- Vérifier localement que le projet appartient bien à l’organisation déclarée ; ne pas accepter une portée fournie uniquement par le frontend. 

- Lorsqu’une opération modifie plusieurs ressources, vérifier les autorisations nécessaires pour chaque périmètre pertinent avant la transaction. 

- Ne pas considérer une réponse ALLOW comme une preuve d’existence ou de cohérence métier de la ressource. 

##### **9.1 Exemples de points de contrôle à cartographier** 

|**Opération Project Management**|**Action depermission(à valider)**|**Portée**|
|---|---|---|
|**Créer une organisation**|organization.create|PLATFORM|
|**Inviter un membre dans une**<br>**organisation**|organization.member.invite|ORGANIZATION|
|**Consulter un projet**|project.read|PROJECT|
|**Modifier un projet**|project.update|PROJECT|
|**Supprimer un projet**|project.delete|PROJECT|
|**Affecter une ressource à unprojet**|project.resource.assign|PROJECT|



Les codes sont illustratifs et doivent être alignés sur le catalogue effectif de Security Service avant développement. 

#### **10. Sécurité JWT et Keycloak** 

- Keycloak reste l’émetteur des tokens. Les microservices consommateurs valident localement la signature, issuer, exp, nbf si présent et audience attendue. 

- Le token transmis à Security doit être un access token utilisateur, jamais un ID token ni un refresh token. 

- L’audience du token doit contenir l’identifiant d’audience attendu par Security Service. Le client frontend observé est aspen-frontend ; un mapper audience-aspen-api existe déjà dans le scope dédié du client, mais l’audience securityservice doit être confirmée dans le JWT réel. 

- Le JWT doit être transmis par TLS en environnement non local. Les URLs localhost sont uniquement des paramètres de développement. 

- Le token ne doit jamais être écrit dans les logs, traces, messages d’exception, métriques ou journaux d’audit. 

- Les consommateurs doivent refuser les tokens expirés, mal signés, émis par un issuer inattendu ou ne ciblant pas l’API attendue. 

POINT DE VIGILANCE : l’OpenAPI déclare un seul mécanisme bearerAuth (JWT) pour toutes les routes. Il ne décrit pas un second mécanisme d’identité technique Client Credentials ni un en-tête séparé d’identification du service appelant. Le corps AuthorizationDecisionRequest précise que le service appelant est dérivé du JWT et ne doit jamais être fourni dans le corps. Avec le choix de transmission du JWT utilisateur, le claim utilisé pour identifier le service appelant doit être défini et vérifié (par exemple azp, si sa sémantique et sa valeur sont fiables dans votre configuration). Il ne faut pas inventer un clientService dans le corps JSON. 

#### **11. Gestion des erreurs et résilience** 

|**Situation**|**Traitement obligatoire côté consommateur**|
|---|---|
|**200 + ALLOW**|Continuer l’opération métier.|
|**200 + DENY**|Interrompre ; renvoyer un refus API au client.|
|**200 + décision absente/inconnue**|Refuser ; réponse considérée invalide.|
|**400**|Considérer la demande comme mal formée ; corriger le<br>mapping ; ne jamais autoriser par défaut.|
||Considérer le JWT absent/invalide ou non accepté ; ne|
|**401**|pas retenter avec un token différent sans nouveau flux<br>authentifié.|



ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

|**403**|Refuser l’opération ; journaliser le code et la corrélation.|
|---|---|
|**404 sur ressource Security**|Traiter comme absence de ressource/contrat incohérent<br>et refuser.|
|**409 sur endpoints de gestion**|Traiter selon le cas métier ; non applicable au flux de<br>décision documenté.|
|**429 / 5xx / timeout / réseau**|Fail closed ; répondre par erreur contrôlée (503 possible<br>pour indisponibilité), sans exécuter l’action.|
|**JSON invalide / schéma inattendu**|Fail closed et déclencher alerte technique.|



Définir des timeouts de connexion et de réponse explicites. Les valeurs doivent être calibrées par test de charge et environnement ; elles ne sont pas fixées par l’OpenAPI. Les retries automatiques sur l’endpoint de décision doivent être limités et ne jamais transformer une indisponibilité en autorisation. Les opérations métier non idempotentes ne doivent pas être répétées aveuglément. 

#### **12. Corrélation, audit et observabilité** 

- Propager un correlationId stable depuis la requête entrante vers Security Service, idéalement via un en-tête standard convenu entre les services. 

- Conserver decisionId, reasonCode, decision, actorId pseudonymisé si nécessaire, action, ressource et portée dans les logs applicatifs selon la politique de rétention. 

- Ne pas dupliquer dans les logs les données personnelles ou le contexte complet de la requête si elles ne sont pas nécessaires. 

- Mesurer le nombre d’appels, la latence, les décisions ALLOW/DENY, les erreurs, les timeouts et la disponibilité de Security. 

- Ne jamais exposer les détails internes de Security à l’utilisateur final ; fournir un message API stable et non sensible. 

#### **13. Exigences non fonctionnelles** 

|**ID**|**Exigence**|**Critère**|
|---|---|---|
|**SEC-INT-NF-001**|Disponibilité sûre|Aucun fallback permissif si Security<br>est indisponible.|
|**SEC-INT-NF-002**|Performance|Mesurer p50/p95/p99 des appels de<br>décision ; objectifs chiffrés à définir<br>après baseline.|
|**SEC-INT-NF-003**|Timeout|Timeouts explicites configurables par<br>environnement.|
|**SEC-INT-NF-004**|Sécurité des secrets|Aucun token ou secret dans le code<br>source ou les logs.|
|**SEC-INT-NF-005**|Maintenabilité|Client REST encapsulé derrière un<br>service applicatif commun.|
|**SEC-INT-NF-006**|Testabilité|Client mockable et tests d’intégration<br>contre Security réel.|
|||Contrat OpenAPI versionné et|
|**SEC-INT-NF-007**|Compatibilité|changements rétrocompatibles<br>lorsque possible.|
|||Logs structurés, correlationId,|
|**SEC-INT-NF-008**|Observabilité|métriques et traces sans bearer<br>token.|



ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

#### **14. Proposition de conception technique** 

Dans chaque microservice consommateur, encapsuler l’appel dans un composant dédié (nom indicatif) : 

- SecurityServiceClient : effectue l’appel HTTP vers /api/v1/authorization/decisions. 

- AuthorizationRequestFactory : construit la requête à partir de l’acteur authentifié et du contexte métier. 

- AuthorizationService : expose une méthode métier du type requirePermission(...), centralise la règle ALLOW/DENY et les erreurs. 

- SecurityClientConfiguration : URL, timeouts, TLS, sérialisation, propagation de correlationId. 

- Exception mapping : convertit DENY en refus métier, et indisponibilité Security en erreur technique fail closed. 

Le code exact du client (RestClient, WebClient ou autre) est un choix d’implémentation à harmoniser avec les versions Spring Boot des deux dépôts. Ne pas dupliquer le code d’appel dans les contrôleurs. 

#### **15. Exemples de contrat HTTP** 

Exemple indicatif basé sur les champs et exemples explicitement présents dans l’OpenAPI. Le bearer doit être le JWT utilisateur réellement reçu et validé ; ne jamais utiliser les valeurs fictives en production. 

```
POST /api/v1/authorization/decisions
Host: localhost:8081
Authorization: Bearer <JWT_UTILISATEUR>
Content-Type: application/json
X-Correlation-Id: <UUID_CORRELATION>
{
  "actorId": "user-42",
  "action": "project.read",
  "resourceType": "project",
  "resourceId": "project-456",
  "scopeType": "PROJECT",
  "scopeId": "project-456",
  "context": {
    "source": "project-management-service"
  }
}
```

Exemple de réponse nominale : 

```
{
  "decision": "ALLOW",
  "decisionId": "<decision-id>",
  "reasonCode": "ALLOWED",
  "policyVersion": null,
  "evaluatedAt": "<date-time-UTC>",
  "correlationId": "<UUID_CORRELATION>"
}
```

Note : l’OpenAPI décrit context comme un objet de chaînes clé/valeur. Les valeurs d’exemple sont illustratives. Les noms de claims JWT et l’en-tête de corrélation exacts doivent être confirmés dans la configuration réelle. 

#### **16. Stratégie de tests et critères d’acceptation** 

|**ID test**|**Scénario**|**Résultat attendu**|
|---|---|---|
|**IT-001**|JWT valide, décision ALLOW|L’opération métier est exécutée.|
|**IT-002**|JWT valide, décision DENY|Aucune mutation métier ; réponse<br>refusée.|



ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

|**IT-003**|JWT absent ou expiré|401 ; Security n’accorde aucun droit.|
|---|---|---|
|**IT-004**|Audience Security absente|Token rejeté ; aucun ALLOW.|
|**IT-005**|Security indisponible|Fail closed ; aucune opération<br>protégée exécutée.|
|**IT-006**|Timeout de Security|Fail closed ; erreur technique<br>contrôlée.|
|**IT-007**|actorId incohérent avec le sujet<br>validé|Requête rejetée ou décision DENY ;<br>jamais ALLOW.|
|**IT-008**|scopeType=PROJECT et scopeId<br>incohérent|DENY / validation rejetée.|
|**IT-009**|Accès inter-organisation ou inter-<br>projet|Aucune fuite de données ; refus.|
|||La décision suivante respecte la|
|**IT-010**|Révocation d’un rôle|révocation selon le mécanisme de<br>cohérence défini.|
|**IT-011**|Réponse JSON invalide|Fail closed.|
|**IT-012**|Correlation ID présent|Même corrélation observable dans<br>les deux services.|
|**IT-013**|Logs applicatifs|Aucun bearer token ou secret<br>journalisé.|
|**IT-014**|Opération self-service Identity|Comportement conforme à la<br>matrice de droits validée.|



##### **Definition of Done** 

- Les deux services valident localement le JWT avant tout appel à Security. 

- Le client HTTP transmet le JWT utilisateur sans le modifier. 

- Les appels sont centralisés dans un composant dédié et configurable. 

- Les opérations protégées utilisent des codes de permission validés dans le catalogue. 

- Les décisions DENY et toutes les erreurs techniques empêchent l’opération métier. 

- Les tests couvrent ALLOW, DENY, 401, 403, timeout, 5xx, audience et portée. 

- Les traces sont corrélées et ne contiennent aucun token. 

- Le contrat OpenAPI est versionné et vérifié par tests. 

#### **17. Points ouverts à arbitrer avant développement** 

|**ID**|**Question / décision requise**|**Pourquoi c’est bloquant**|
|---|---|---|
|**OPEN-01**|Quel claim JWT fournit l’identifiant<br>stable actorId : sub Keycloak ou<br>identifiant ASPEN issu d’une<br>correspondance Identity ?|Éviter des identifiants divergents<br>entre services.|
|**OPEN-02**|Comment Security identifie-t-il le<br>service appelant quand le JWT<br>utilisateur est transmis directement ?<br>Claim azp, audience spécifique, ou<br>preuve technique complémentaire ?|L’OpenAPI ne définit pas<br>clientService dans le corps et indique<br>qu’il est dérivé du JWT.|
|**OPEN-03**|Le token émis pour aspen-frontend<br>contient-il bien l’audience security-<br>service en plus de aspen-api ?|Sans audience adéquate, Security<br>peut répondre 401.|
|**OPEN-04**|Security Service doit-il accepter le<br>même JWT utilisateur que les API<br>métier, ou faut-il un échange de<br>token / jeton délégué ?|Confirmer la compatibilité réelle avec<br>l’option B.|
|**OPEN-05**|Quels codes de permission exacts<br>sont enregistréspour Identityet|Les codes d’exemple du PRD ne sont<br>pas attestéspar OpenAPI.|



ASPEN — PRD d’intégration du Security Service  |  Version 1.0 

**ASPEN  |  PRODUCT REQUIREMENTS DOCUMENT** 

||Project Management ?||
|---|---|---|
|**OPEN-06**|Quel est le contrat de vérification du<br>statut actif du compte entre Security<br>et Identity ?|Le reasonCode<br>ACCOUNT_STATUS_UNAVAILABLE<br>existe, mais la route interne n’est pas<br>décrite dans ce fichier.|
|**OPEN-07**|Quelle politique de timeout, retry et<br>cache des décisions ?|Arbitrage performance vs révocation<br>immédiate.|
||Quel header de corrélation est||
|**OPEN-08**|standardisé : X-Correlation-Id,<br>traceparent ou autre ?|Assurer la traçabilité de bout en bout.|
|**OPEN-09**|Quelles opérations Identity sont self-<br>service et lesquelles nécessitent une<br>permission centrale ?|Éviter de bloquer ou autoriser à tort<br>les actions utilisateur.|
|**OPEN-10**|Le serveur OpenAPI local<br>correspond-il exactement au build<br>qui sera déployé ?|Éviter la dérive entre contrat transmis<br>et code exécuté.|



#### **18. Risques et mesures** 

|**Risque**|**Impact**|**Mesure**|
|---|---|---|
|||Configurer et tester le mapper|
|**Audience JWT incorrecte**|401 entre services|d’audience dans un access token<br>réel.|
|**ActorId falsifié**|Décision sur le mauvais sujet|Dériver l’acteur du JWT validé et<br>vérifier la correspondance.|
|**Portée construite depuis le**<br>**frontend**|Accès inter-tenant|Construire la portée à partir des<br>données possédées par le service<br>métier.|
|**Security indisponible**|Opération protégée non contrôlée|Fail closed, timeouts, alertes et<br>supervision.|
|**Révocation non propagée**|Droits obsolètes|Pas de cache permissif sans stratégie<br>d’invalidation validée.|
|**Confusion entre client utilisateur et**<br>**service appelant**|Attribution d’audit incorrecte|Arbitrer OPEN-02 ; ne pas inventer le<br>clientService.|



#### **19. Références et limites du document** 

Source primaire : fichier docs.json transmis dans la conversation, OpenAPI 3.1.0, « ASPEN Security Service API », serveur local http://localhost:8081. 

Ce PRD décrit les routes et schémas présents dans ce fichier. Il ne constitue pas une preuve que toutes les routes fonctionnent en exécution ni que les valeurs de configuration Keycloak sont déjà correctes. Les codes de permissions proposés dans les exemples sont des propositions à confirmer. Les points ouverts doivent être arbitrés avant d’engager l’intégration dans les dépôts. 

Fin du document. 

ASPEN — PRD d’intégration du Security Service  |  Version 1.0 


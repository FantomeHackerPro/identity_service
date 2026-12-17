ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

# ASPEN Identity Service 

## **PRD incrémental** 

Version de travail 0.1 — DRAFT_FOR_REVIEW 

Extraction des spécifications validées aux étapes 11.3–11.8. Les formulations sont conservées ; les rapprochements individuels, preuves techniques et contrats producteurs restent à vérifier. Aucun test exécuté. 

## **Sommaire** 

01  Identification et gestion du document 

- 02  Résumé exécutif 

- 03  Contexte, problématique et objectifs 

04  Périmètre fonctionnel et exclusions 

- 05  Architecture générale et responsabilités 

06  Méthodologie de réalisation incrémentale 

07  Baseline technique d'Identity Service 

- 08  Cartographie des modules existants 

09  Capacités existantes à préserver 

10  Analyse différentielle et classification des écarts 

- 11  Stratégie de non-régression 

- 12  Gouvernance et configuration Keycloak 

- 13  Authentification OIDC 

- 14  Validation JWT, claims et jetons 

- 15  Évaluation centralisée des accès 

16  Classification et protection des endpoints 

- 17  Authentification et résilience interservices 

- 18  Provisionnement des identités 

- 19  Profil utilisateur et propriété des attributs 

- 20  Synchronisation sortante et Outbox 

- 21  Événements Keycloak et Inbox 

- 22  Réconciliation et résolution des conflits 

23  Sessions et révocations 

- 24  Opérations sensibles, réauthentification et Step-Up 

- 25  Récupération des comptes 

26  Authentification multifacteur 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

- 27  Fédération d'identités 

- 28  Cycle de vie, suppression et restauration 

- 29  Harmonisation des interfaces et contrats 

- 30  Modèle de données et stratégie de migration 

- 31  Tests, audit, qualité et observabilité 

- 32  Industrialisation et continuité opérationnelle 

- 33  Priorisation et planification des incréments 

- 34  Gouvernance du développement assisté par IA 

- 35  Stratégie de validation et conditions de livraison 

- 36  Dépendances, risques, POC et points ouverts 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **01 — Identification et gestion du document** 

Extrait de référence : Texte collé(1).txt, lignes 15969–16065. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

ASPEN Identity Service — Étape 11.10 : Validation du référentiel documentaire définitif 

L'étape 11.9 est validée avec l'option C — Planification hybride, progressive, orientée risques et dépendances, ainsi que ses vingt paramètres complémentaires. 

Nous arrivons à la dernière étape de préparation du PRD incrémental d'ASPEN Identity Service. 

Cette étape ne vise plus à ajouter des fonctionnalités. Elle vise à définir précisément la structure, le contenu, les annexes, les conventions, la gouvernance et les conditions de publication du référentiel documentaire final. 

Le référentiel devra être suffisamment précis pour permettre le développement assisté par IA, sans devoir reprendre systématiquement les discussions précédentes pour comprendre une exigence ou une décision architecturale. 

1. État global des travaux 

Lots canoniques20 / 20 

Incréments de livraison8 

Exigences incrémentales brutes488 

Règles de gestion et techniques470 

Critères d'acceptation468 

Unités de travail directrices80 

Préparation documentaire — Étape 11 

9/10 

Neuf sous-étapes validées sur dix. Cet indicateur ne représente ni l'avancement du développement ni la conformité du code. 

Sous-étape | Périmètre | Statut 

11.1 | Structure et conventions du PRD | Validée 

11.2 | Préservation du patrimoine et non-régression | Validée 

11.3 | Fondations de sécurité | Validée 

11.4 | Identité, profil et synchronisation | Validée 

11.5 | Opérations sensibles, récupération, MFA et fédération | Validée 

11.6 | Cycle de vie des comptes | Validée 

11.7 | Interfaces et contrats | Validée 

11.8 | Qualité et industrialisation | Validée 

11.9 | Consolidation et planification | Validée 

11.10 | Référentiel documentaire définitif | En cours 

12 | Production du PRD final | À réaliser 

2. Finalité du PRD incrémental définitif 

Le document final portera sur le périmètre restant à réaliser pour ASPEN Identity Service. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Il ne devra pas être une simple compilation des précédents PRD ni une retranscription intégrale des discussions. 

Il devra constituer un référentiel normatif permettant de déterminer : 

- Ce qui existe déjà et doit être préservé. 

- Ce qui existe mais doit être corrigé. 

- Ce qui existe partiellement et doit être complété. 

- Ce qui reste entièrement à développer. 

- Ce qui relève de Keycloak ou des autres microservices. 

- Les conditions nécessaires à l'implémentation et à la livraison. 

- Les preuves permettant de démontrer la conformité. 

- 2.1. Identification documentaire proposée 

Attribut | Valeur 

#### Projet | ASPEN 

Composant | Identity Service 

Dépôt cible | aspen-identity-service 

Type de document | Product Requirements Document incrémental 

Identifiant | ASP-PRD-ID-INC 

Titre | ASPEN Identity Service — PRD incrémental de réalisation 

Sous-titre | Préservation, correction, extension, sécurisation et industrialisation 

Langue | Français 

Terminologie technique | Français et anglais 

Version initiale | 1.0 

Statut initial | DRAFT_FOR_REVIEW 

Méthodologie | Scrum 

Architecture | Microservices 

Public cible | Développeur backend, architecte, agents IA, intégrateurs et testeurs 

Classification proposée | Interne — Projet ASPEN 

La version 1.0 désigne la première version de ce référentiel incrémental. Elle ne remplace pas automatiquement la numérotation des anciens PRD. 

3. Choix de l'architecture documentaire 

Trois approches sont envisageables. 

Option A — Document monolithique 

Toutes les exigences, règles, interfaces, matrices et annexes sont intégrées dans un seul fichier Word. Avantage : centralisation. Limite : maintenance et exploitation difficiles. 

Option B — Documentation entièrement modulaire 

Chaque lot et chaque domaine dispose de son propre document indépendant. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW Avantage : maintenance ciblée. Limite : fragmentation du référentiel. 

Option C — Référentiel hybride structuré 

Un PRD Word principal autonome, accompagné d'annexes normatives, de matrices de traçabilité et de fichiers techniques exploitables. 

#### Option recommandée 

Je recommande l'option C, car le volume documentaire est devenu trop important pour être efficacement exploité dans un fichier unique, particulièrement dans le cadre du développement assisté par IA. 

Le document Word restera le document principal. Les annexes faciliteront l'exploitation des exigences dans Jira, Git et les outils de développement. 

4. Architecture globale du référentiel 

PRD incrémental principal 

Document Word normatif Référentiel des exigences 

Exigences, règles et critères 

Modèle de données 

Entités, migrations et intégrité 

Contrats techniques 

REST, OIDC et événements 

Sécurité et gouvernance 

Politiques et responsabilités 

Validation et qualité 

Tests, POC et Quality Gates Planification 

Backlog et incréments 

Décisions architecturales 

ADR et arbitrages 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **02 — Résumé exécutif** 

Extrait de référence : Texte collé(1).txt, lignes 5710–5760. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

ASPEN — Étape 11 : Préparation du PRD incrémental définitif 

L'étape 10.10 est validée avec l'option C — PRD différentiel et incrémental, ainsi que l'ensemble des sept paramètres complémentaires. 

Nous clôturons ainsi la phase de conception et d'analyse différentielle préliminaire. Nous entrons maintenant dans la phase de formalisation du document qui servira de référence pour la poursuite du développement d'ASPEN Identity Service. 

L'objectif est de produire un PRD suffisamment précis, autonome et structuré pour être exploité dans le cadre du développement assisté par IA (vibe coding), sans entraîner de réimplémentation inutile ni de modification incontrôlée du code existant. 

1. État d'avancement global 

Avancement de la démarche de conception 

83,3 % 

1. Catalogue fonctionnel 

Validée 

2. Cohérence architecturale 

#### Validée 

3. Exigences fonctionnelles 

Validée 

4. Règles de gestion 

Validée 

5. Modèle de données 

Validée 

6. API REST et contrats interservices 

Validée 

7. Événements et synchronisation 

Validée 

8. Exigences non fonctionnelles 

Validée 

9. Stratégie de tests 

Validée 

10. Analyse différentielle 

#### Validée 

11. Préparation du PRD incrémental définitif 

En cours 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

12. Finalisation et livraison du document Word 

À venir 

10 étapes de conception validées sur 12. Cet indicateur ne représente pas l'avancement du développement ni de l'audit technique. 

2. Identification du document final 

Je propose les caractéristiques documentaires suivantes. 

Propriété | Valeur proposée 

Projet | ASPEN 

Document | Product Requirements Document 

Composant | Identity Service 

Référence | ASP-ID-PRD-INC-001 

Version initiale | 1.0.0 

Nature | Différentiel et incrémental 

Langue | Français 

Format final | Word (.docx) Dépôt cible | aspen-identity-service 

Méthodologie | Scrum 

Public cible | Développeur Backend et agents de développement IA Statut initial | En attente de validation finale 

Titre proposé : 

ASPEN — Product Requirements Document (PRD) 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **03 — Contexte, problématique et objectifs** 

Extrait de référence : Texte collé(1).txt, lignes 6230–6280. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

ASPEN — Étape 11.2 : Socle existant et contraintes de non-régression 

L'étape 11.1 est validée avec l'option C — PRD hybride fonctionnel et technique, ainsi que les sept paramètres complémentaires. 

Nous allons maintenant formaliser la partie du PRD qui définira le patrimoine logiciel à préserver pendant la poursuite du développement d'Identity Service. 

Cette section est particulièrement importante dans le cadre du développement assisté par IA. Un agent de développement doit savoir non seulement ce qu'il doit implémenter, mais également ce qu'il ne doit pas recréer, supprimer ou modifier sans justification. 

1. Objectifs de l'étape 11.2 

Cette sous-étape doit permettre de définir : 

- Le catalogue des fonctionnalités existantes à préserver. 

- Les composants techniques à réutiliser prioritairement. 

- Les contraintes de non-régression fonctionnelles et techniques. 

- Les règles d'évolution du modèle de données. 

- Les garanties de compatibilité des API REST. 

- La stratégie de validation du patrimoine existant. 

- Les conditions autorisant une refactorisation. 

- Les critères d'acceptation de la non-régression. 

Le résultat constituera le chapitre « Socle existant et contraintes de non-régression » du PRD final. 

2. Principes de préservation du patrimoine 

La politique PRESERVE_VERIFY, validée à l'étape 10.10, devient la règle directrice. 

Situation constatée | Décision 

Fonctionnalité existante et conforme | Préserver 

Fonctionnalité existante non évaluée | Vérifier 

Fonctionnalité existante et non conforme | Corriger 

Fonctionnalité partiellement implémentée | Compléter 

Fonctionnalité absente | Développer 

Composant redondant | Étudier sa mutualisation 

Composant obsolète | Préparer son remplacement progressif 

Responsabilité externe | Formaliser le contrat 

La préservation du patrimoine ne signifie donc pas que le code existant devient intouchable. Elle signifie que chaque modification doit répondre à un besoin identifié, être proportionnée et faire l'objet d'une validation. 

3. Inventaire de référence du patrimoine existant 

Référentiel incrémental • 15 décembre 2026 

#### ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Une nouvelle inspection de l'archive identity-service.zip confirme les principaux éléments structurels recensés lors de l'analyse différentielle. 

Classes Java de production239 

Fichiers de test et support50 

Modules fonctionnels9 

Tables PostgreSQL20 

Migrations Flyway9 

#### Contrôleurs REST11 

Les analyses précédentes ont également recensé 79 opérations REST et 152 annotations de test. 

Ces éléments constituent la baseline documentaire du nouveau PRD. Ils ne constituent pas une certification du bon fonctionnement de l'ensemble du service. 

#### 3.1. Cartographie des modules existants 

ASPEN Identity Service 

Architecture modulaire existante 

Identity 

Identités et contacts 

#### Account 

Cycle de vie 

Keycloak 

Intégration IdP 

Session 

Sessions utilisateur 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **04 — Périmètre fonctionnel et exclusions** 

Extrait de référence : Texte collé(1).txt, lignes 6946–6990. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

ASPEN — Étape 11.3 : Exigences incrémentales de sécurité 

L'étape 11.2 est validée avec l'option C — Préservation active et évolution ciblée, ainsi que l'ensemble des huit paramètres complémentaires. 

Nous entrons maintenant dans la formalisation des exigences qui seront directement utilisées pour poursuivre le développement d'ASPEN Identity Service. 

Cette étape concerne les fondations de sécurité. Elle est prioritaire, car les futures fonctionnalités de provisionnement, de synchronisation, de récupération des comptes, de MFA et de fédération devront s'appuyer sur ces mécanismes. 

Contrairement aux étapes précédentes, nous ne cherchons plus à définir l'intégralité des fonctionnalités cibles. Nous cherchons à spécifier uniquement les corrections, extensions, nouvelles capacités et validations nécessaires par rapport au patrimoine existant. 

#### 1. Périmètre de l'étape 11.3 

Lot | Intitulé | Priorité 

LOT-ID-01 | Gouvernance Keycloak et configuration | P0 

LOT-ID-02 | Authentification OIDC et SSO | P0 

LOT-ID-03 | Validation JWT et cryptographie | P0 

LOT-ID-04 | Sécurité centralisée et Fail-Closed | P0 

LOT-ID-05 | Classification et protection des endpoints | P0 

LOT-ID-06 | Authentification et résilience interservices | P0 

Ces six lots constituent le socle de l'incrément INC-01 — Fondations de sécurité. 

Ils devront être précédés par l'établissement de la baseline technique INC-00, conformément aux décisions validées à l'étape 11.2. 

#### 2. Architecture de sécurité cible 

Les responsabilités restent réparties entre Keycloak, Identity Service, Security Service et Project Management Service. 

Architecture logique cible. Les échanges exacts, leurs contrats et les exemptions anti-récursion devront être validés entre les composants. 

#### 2.1. Répartition des responsabilités 

Responsabilité | Composant propriétaire 

Authentification des utilisateurs | Keycloak 

Émission et signature des jetons | Keycloak 

Gestion des mots de passe et facteurs MFA | Keycloak 

Identité métier et profil ASPEN | Identity Service 

Orchestration du cycle de vie des comptes | Identity Service 

Gouvernance des politiques de sécurité | Security Service 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Évaluation centralisée des accès | Security Service 

Validation locale des jetons | Chaque microservice 

Autorisations métier locales | Microservice concerné 

Gestion des organisations et projets | Project Management Service 

Le principe fondamental reste le suivant : centraliser la décision de sécurité sans supprimer les contrôles locaux indispensables. 

3. Conventions applicables aux exigences de sécurité 

Chaque exigence incrémentale sera identifiée selon les conventions validées à l'étape 11.1. 

Propriété | Valeur 

Identifiant | ASP-ID-INC-NN-NNN 

Niveau normatif | MUST, MUST_NOT, SHOULD, MAY, TBD 

Priorité dominante | P0 

Traitements | FIX, EXTEND, BUILD, VERIFY, INVESTIGATE 

Responsable principal | Identity Service 

Dépendances | Keycloak, Security Service, Frontend, infrastructure 

Validation | Tests unitaires, intégration, contrats et E2E 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **05 — Architecture générale et responsabilités** 

Extrait de référence : Texte collé(1).txt, lignes 32–64. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

#### 2. Décisions architecturales déjà validées 

Référence | Décision | Stratégie 

KC-UP-18 | Réauthentification et Step-up Authentication | C — Hybride adaptative 

KC-UP-19 | Récupération de compte | C — Hybride progressive 

KC-UP-20 | Authentification multifacteur | C — Hybride adaptative 

KC-UP-21 | Fédération d'identités | C — Hybride sécurisée 

Ces décisions reposent sur un principe fondamental : Keycloak reste le fournisseur d'identité et le responsable de l'exécution des mécanismes d'authentification. 

Identity Service ne doit pas devenir un second serveur d'authentification. 

3. Répartition cible des responsabilités 

#### Frontend ASPEN 

Interfaces utilisateur et parcours OIDC 

#### Keycloak 

Authentification, MFA, credentials et fédération 

Identity Service 

Orchestration, profil et cycle de vie 

Security Service 

Politiques, risques et décisions d'accès 

Project Management Service 

Rôles organisationnels, responsabilités métier et contexte des privilèges 

Architecture fonctionnelle cible, sans nouveau microservice d'authentification. 

Responsabilité | Système autoritaire 

Vérification du mot de passe | Keycloak 

Validation des facteurs MFA | Keycloak 

Émission des jetons | Keycloak 

Connexion Google | Keycloak 

Gestion du profil métier | Identity Service 

Orchestration de la récupération exceptionnelle | Identity Service 

Métadonnées des facteurs d'authentification | Identity Service, selon leur autorité 

Évaluation des risques | Security Service 

Politique de réauthentification | Security Service 

Permissions organisationnelles | Project Management Service 

Décision finale d'accès à une opération métier | Service responsable, après évaluation de sécurité 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **06 — Méthodologie de réalisation incrémentale** 

Extrait de référence : Texte collé(1).txt, lignes 14822–14910. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

ASPEN Identity Service — Étape 11.9 : Consolidation, priorisation et planification des incréments 

L'étape 11.8 est désormais validée avec l'option C — Industrialisation progressive, sécurisée et fondée sur le risque, ainsi que l'ensemble de ses 20 paramètres complémentaires. 

Nous disposons maintenant des spécifications des vingt lots canoniques du PRD incrémental. 

L'objectif de l'étape 11.9 est de transformer ce référentiel documentaire en un plan de développement opérationnel, cohérent, progressif et directement exploitable dans Jira et dans le cadre du développement assisté par IA. 

Cette étape est déterminante, car tu assures seul le développement backend des trois microservices ASPEN. Il faut donc éviter de traiter les 488 exigences comme 488 tâches indépendantes, de réimplémenter les fonctionnalités existantes ou de développer des fonctionnalités avancées avant leurs fondations techniques. 

1. État global du PRD incrémental 

Lots canoniques validés20 / 20 

Incréments de livraison8 

Exigences incrémentales brutes488 Règles de gestion et techniques470 

Critères d'acceptation468 Formalisation des lots100 % 11.3 — Sécurité 68 13.9 % 11.4 — Identité et synchronisation 92 18.9 % 11.5 — Protection avancée 

88 18.0 % 11.6 — Cycle de vie 60 12.3 % 

11.7 — Interfaces et contrats 

60 12.3 % 11.8 — Qualité et industrialisation 

120 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

24.6 % 

Avancement documentaire uniquement. Ces chiffres ne constituent pas une mesure de l'implémentation ou de la conformité du code. 

1.1. Consolidation des volumes 

Sous-étape | Lots | Exigences | Règles | Critères 

11.3 — Sécurité | 6 | 68 | 62 | 60 

11.4 — Identité et synchronisation | 6 | 92 | 80 | 80 

11.5 — Protection avancée | 4 | 88 | 88 | 88 

11.6 — Cycle de vie | 1 | 60 | 60 | 60 

11.7 — Interfaces et contrats | 1 | 60 | 60 | 60 

11.8 — Qualité et industrialisation | 2 | 120 | 120 | 120 

Total brut | 20 | 488 | 470 | 468 

À ces spécifications s'ajoutent les contraintes de préservation et de non-régression validées à l'étape 11.2. Elles ne constituent pas un nouveau périmètre fonctionnel à développer, mais des obligations à respecter pendant l'évolution du service. 

2. Stratégie de consolidation 

2.1. Distinction entre les différents référentiels 

Au cours des étapes précédentes, nous avons construit plusieurs niveaux de spécification. 

Référentiel | Volume historique | Finalité 

Décisions Keycloak | 30 | Gouvernance fonctionnelle et technique 

Domaines fonctionnels | 14 | Organisation du périmètre cible 

Exigences fonctionnelles cibles | 324 | Comportements attendus 

Règles de gestion historiques | 392 | Contraintes métier 

Exigences non fonctionnelles | 142 | Qualité et sécurité 

Interfaces candidates | 115 | Contrats d'intégration 

Événements candidats | 96 | Synchronisation distribuée 

Écarts issus de l'analyse différentielle | 265 | Insuffisances à examiner 

Travaux incrémentaux candidats | 334 | Actions identifiées pendant l'audit 

Capacités existantes à préserver | 60 | Protection du patrimoine 

Contraintes de non-régression | 60 | Préservation du comportement 

Exigences incrémentales brutes | 488 | Spécifications des évolutions 

Lots canoniques | 20 | Organisation des travaux 

Incréments | 8 | Organisation des livraisons 

Ces volumes ne doivent jamais être additionnés pour déterminer la charge de développement. 

Une même fonctionnalité peut apparaître dans plusieurs référentiels sous des formes différentes : décision architecturale, exigence fonctionnelle, règle de gestion, anomalie, travail de correction et scénario de test. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

2.2. Référentiel canonique cible 

Chaque besoin doit posséder une référence canonique, tout en conservant les références historiques qui permettent de retrouver son origine. 

2.3. Principes structurants de consolidation 

Référence | Principe 

PI-PLAN-01 | Une exigence canonique représente un besoin distinct. 

PI-PLAN-02 | Les références historiques doivent être conservées. 

PI-PLAN-03 | Les doublons ne doivent pas créer plusieurs travaux identiques. 

PI-PLAN-04 | Les fonctionnalités conformes existantes doivent être préservées. 

PI-PLAN-05 | Une fonctionnalité partiellement conforme doit être complétée. 

PI-PLAN-06 | Une anomalie doit être corrigée de manière ciblée. 

PI-PLAN-07 | Les nouvelles fonctionnalités doivent être justifiées. 

PI-PLAN-08 | Les dépendances externes doivent être explicitement identifiées. 

PI-PLAN-09 | Les fondations doivent précéder leurs consommateurs. 

PI-PLAN-10 | La sécurité ne doit pas être reportée à un incrément ultérieur. 

PI-PLAN-11 | Les tests doivent accompagner chaque livraison. 

PI-PLAN-12 | Les migrations doivent être progressives. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **07 — Baseline technique d'Identity Service** 

Extrait de référence : Texte collé(1).txt, lignes 65–90. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

#### 4. Inspection du code source existant 

L'archive identity-service.zip a été rouverte pour cette sous-étape. L'inspection porte notamment sur les services d'intégration Keycloak, les contrôles d'autorisation, les opérations de changement d'email et les mécanismes d'audit. 

#### 4.1. Composants existants pertinents 

Composant | Responsabilité actuelle 

EmailChangeService | Contrat de changement d'email 

EmailChangeServiceProvider | Orchestration du changement d'email 

UserIdentityEmailChangeRequest | Validation de la demande 

KeycloakAdminService | Contrat d'administration Keycloak 

KeycloakAdminServiceProvider | Exécution des opérations Keycloak 

KeycloakUserRepresentation | Représentation partielle de l'utilisateur Keycloak 

SecurityDecisionServiceProvider | Délégation des décisions d'autorisation 

AuthorizationService | Contrôle des permissions 

ActorIdResolver | Identification de l'acteur depuis le JWT 

AccountOperation | Suivi des opérations distribuées 

AuditDataSanitizer | Protection des données sensibles dans l'audit 

AuditService | Traçabilité des opérations 

SessionServiceProvider | Gestion des sessions 

4.2. État général des quatre domaines 

Domaine | Constat préliminaire 

Opérations sensibles | Fondations existantes, notamment le changement d'email 

Récupération de compte | Pas de workflow dédié identifié dans le code Java inspecté 

MFA | Pas de module de gestion des facteurs identifié 

Fédération | Pas de module de gestion des identités fédérées identifié 

L'absence de code Java dédié à la MFA ou à la fédération ne signifie pas que Keycloak ne dispose pas de ces fonctionnalités. Leur activation et leur configuration dans le realm doivent être examinées séparément. 

Le précédent document GAP_ANALYSIS_v1_3.md confirme également le principe de délégation des mots de passe et de la MFA à Keycloak. GAP_ANALYSIS_v1_3.md 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **08 — Cartographie des modules existants** 

Extrait de référence : Texte collé(1).txt, lignes 6230–6340. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

ASPEN — Étape 11.2 : Socle existant et contraintes de non-régression 

L'étape 11.1 est validée avec l'option C — PRD hybride fonctionnel et technique, ainsi que les sept paramètres complémentaires. 

Nous allons maintenant formaliser la partie du PRD qui définira le patrimoine logiciel à préserver pendant la poursuite du développement d'Identity Service. 

Cette section est particulièrement importante dans le cadre du développement assisté par IA. Un agent de développement doit savoir non seulement ce qu'il doit implémenter, mais également ce qu'il ne doit pas recréer, supprimer ou modifier sans justification. 

1. Objectifs de l'étape 11.2 

Cette sous-étape doit permettre de définir : 

- Le catalogue des fonctionnalités existantes à préserver. 

- Les composants techniques à réutiliser prioritairement. 

- Les contraintes de non-régression fonctionnelles et techniques. 

- Les règles d'évolution du modèle de données. 

- Les garanties de compatibilité des API REST. 

- La stratégie de validation du patrimoine existant. 

- Les conditions autorisant une refactorisation. 

- Les critères d'acceptation de la non-régression. 

Le résultat constituera le chapitre « Socle existant et contraintes de non-régression » du PRD final. 

2. Principes de préservation du patrimoine 

La politique PRESERVE_VERIFY, validée à l'étape 10.10, devient la règle directrice. 

Situation constatée | Décision 

Fonctionnalité existante et conforme | Préserver 

Fonctionnalité existante non évaluée | Vérifier 

Fonctionnalité existante et non conforme | Corriger 

Fonctionnalité partiellement implémentée | Compléter 

Fonctionnalité absente | Développer 

Composant redondant | Étudier sa mutualisation 

Composant obsolète | Préparer son remplacement progressif 

Responsabilité externe | Formaliser le contrat 

La préservation du patrimoine ne signifie donc pas que le code existant devient intouchable. Elle signifie que chaque modification doit répondre à un besoin identifié, être proportionnée et faire l'objet d'une validation. 

3. Inventaire de référence du patrimoine existant 

Référentiel incrémental • 15 décembre 2026 

#### ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Une nouvelle inspection de l'archive identity-service.zip confirme les principaux éléments structurels recensés lors de l'analyse différentielle. 

Classes Java de production239 

Fichiers de test et support50 

Modules fonctionnels9 

#### Tables PostgreSQL20 

#### Migrations Flyway9 

#### Contrôleurs REST11 

Les analyses précédentes ont également recensé 79 opérations REST et 152 annotations de test. 

Ces éléments constituent la baseline documentaire du nouveau PRD. Ils ne constituent pas une certification du bon fonctionnement de l'ensemble du service. 

#### 3.1. Cartographie des modules existants 

ASPEN Identity Service 

#### Architecture modulaire existante 

Identity 

Identités et contacts 

#### Account 

Cycle de vie 

Keycloak 

Intégration IdP 

Session 

Sessions utilisateur 

Audit 

Traçabilité 

Directory 

Annuaire 

Storage 

Fichiers de profil 

Professional 

Profil professionnel 

Preferences 

Préférences 

Infrastructure technique transversale 

Spring Security · REST Clients · Configuration · Validation · Gestion des erreurs · Persistance 

PostgreSQL 

20 tables — 9 migrations Flyway 

Référentiel incrémental • 15 décembre 2026 

#### ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Les neuf modules seront conservés. L'introduction de nouvelles fonctionnalités ne devra pas entraîner une réorganisation générale du service sans justification architecturale. 

#### 4. Catalogue du patrimoine fonctionnel à préserver 

Je propose de formaliser 60 capacités de référence réparties entre les neuf modules existants. 

Ces capacités sont des regroupements fonctionnels destinés au PRD. Elles ne constituent pas un décompte des méthodes Java ni des exigences dont la conformité a été démontrée. 

#### 4.1. Module Identity 

Responsabilité : gestion de l'identité métier ASPEN et des informations personnelles. 

Composants réutilisables identifiés : 

UserIdentityServiceProvider, UserContactServiceProvider, UserIdentityRestController, UserContactRestController. 

Référence | Capacité à préserver 

SOC-ID-001 | Création d'une identité utilisateur 

SOC-ID-002 | Attribution d'un identifiant ASPEN unique 

SOC-ID-003 | Association avec l'identifiant Keycloak 

SOC-ID-004 | Consultation de sa propre identité 

SOC-ID-005 | Consultation autorisée d'une identité 

SOC-ID-006 | Modification des informations personnelles 

SOC-ID-007 | Gestion des contacts 

SOC-ID-008 | Contrôle d'unicité des adresses email 

SOC-ID-009 | Normalisation des informations utilisateur 

Orientations d'évolution : introduire le username indépendant, renforcer la propriété des attributs, améliorer la validation et assurer la synchronisation sélective avec Keycloak. 

Le PRD ne devra pas demander la création d'un deuxième module de gestion des identités. 

#### 4.2. Module Account 

Responsabilité : gestion du cycle de vie métier des comptes. 

Composants réutilisables : 

AccountLifecycleServiceProvider, AccountOperationServiceProvider, EmailChangeServiceProvider, EmailVerificationConfirmationServiceProvider, PermissionsSyncServiceProvider. 

Référence | Capacité à préserver 

SOC-ID-010 | Gestion des états de compte 

SOC-ID-011 | Activation après vérification SOC-ID-012 | Suspension administrative SOC-ID-013 | Réactivation administrative 

SOC-ID-014 | Désactivation de compte 

SOC-ID-015 | Mécanismes existants de suppression 

SOC-ID-016 | Historique du cycle de vie 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW SOC-ID-017 | Modification de l'adresse email 

SOC-ID-018 | Suivi et reprise des opérations distribuées 

Orientations d'évolution : introduire les trois dimensions d'état, sécuriser la modification d'email, généraliser les opérations durables et mettre en place la Saga spécialisée de suppression. 

La préservation de ces capacités n'impose pas de conserver leurs comportements lorsqu'un écart de sécurité a été identifié. 

#### 4.3. Module Keycloak 

Responsabilité : intégration technique avec le fournisseur d'identité. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **09 — Capacités existantes à préserver** 

Extrait de référence : Texte collé(1).txt, lignes 6340–6510. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

Composant principal réutilisable : KeycloakAdminServiceProvider. 

Référence | Capacité à préserver 

SOC-ID-019 | Communication avec l'API d'administration Keycloak 

SOC-ID-020 | Authentification technique du client SOC-ID-021 | Gestion des jetons techniques SOC-ID-022 | Provisionnement des utilisateurs Keycloak 

SOC-ID-023 | Consultation et modification des utilisateurs Keycloak 

SOC-ID-024 | Déclenchement des actions de vérification 

SOC-ID-025 | Gestion des erreurs et métriques des appels Keycloak 

Orientations d'évolution : gouvernance du realm, séparation des clients techniques, sécurisation des parcours natifs, intégration événementielle, MFA et fédération. 

Aucun fournisseur d'identité propriétaire ne devra être développé dans Identity Service. 

#### 4.4. Module Session 

Responsabilité : consultation, suivi et synchronisation des sessions. 

Composants réutilisables : 

SessionServiceProvider, SessionSyncServiceProvider, SessionRestController. 

Référence | Capacité à préserver 

SOC-ID-026 | Consultation des sessions utilisateur 

SOC-ID-027 | Identification de la session courante 

SOC-ID-028 | Consultation de l'historique SOC-ID-029 | Révocation d'une session 

SOC-ID-030 | Révocation des autres sessions 

SOC-ID-031 | Synchronisation périodique avec Keycloak 

SOC-ID-032 | Persistance des événements de session 

SOC-ID-033 | Politique existante de conservation et de purge 

Orientations d'évolution : améliorer la fraîcheur des informations, intégrer les événements natifs et coordonner les révocations avec Security Service. 

#### 4.5. Module Audit 

Responsabilité : traçabilité des opérations effectuées dans Identity Service. 

Composant principal réutilisable : AuditServiceProvider. 

Référence | Capacité à préserver 

SOC-ID-034 | Enregistrement des événements d'audit 

SOC-ID-035 | Identification des acteurs et opérations 

SOC-ID-036 | Corrélation des événements Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

SOC-ID-037 | Expurgation des informations sensibles 

SOC-ID-038 | Persistance transactionnelle des traces métier applicables 

Orientations d'évolution : renforcer l'intégrité append-only, la classification des événements, la rétention et la supervision. 

#### 4.6. Module Directory 

Responsabilité : recherche et consultation des utilisateurs. 

Composants réutilisables : DirectoryServiceProvider, DirectoryRestController. 

Référence | Capacité à préserver SOC-ID-039 | Recherche des utilisateurs SOC-ID-040 | Consultation des informations autorisées 

SOC-ID-041 | Contrôle de la visibilité des informations 

Orientations d'évolution : renforcer la confidentialité, l'autorisation et la compatibilité des recherches. Aucune reconstruction générale de l'annuaire n'est prévue. 

#### 4.7. Module Storage 

Responsabilité : gestion des fichiers associés aux profils utilisateur. 

Composants réutilisables : ProfileFileServiceProvider, ProfileFileRestController, intégration ObjectStorageServiceProvider. 

Référence | Capacité à préserver SOC-ID-042 | Gestion des fichiers de profil SOC-ID-043 | Enregistrement des métadonnées SOC-ID-044 | Consultation et accès autorisé aux fichiers 

SOC-ID-045 | Gestion du cycle de vie des fichiers 

Orientations d'évolution : appliquer les nouvelles politiques de sécurité, de confidentialité et de suppression des comptes. 

#### 4.8. Module Professional 

Responsabilité : gestion des informations professionnelles des utilisateurs. 

Composants réutilisables : ProfessionalServiceProvider, ProfessionalRestController. 

Référence | Capacité à préserver SOC-ID-046 | Gestion du profil professionnel SOC-ID-047 | Gestion des compétences SOC-ID-048 | Gestion des expériences professionnelles 

SOC-ID-049 | Gestion des certifications SOC-ID-050 | Gestion des formations SOC-ID-051 | Gestion des langues SOC-ID-052 | Gestion de la disponibilité SOC-ID-053 | Gestion des liens professionnels 

SOC-ID-054 | Consultation des informations professionnelles autorisées Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Ce module ne fait pas l'objet d'une refonte fonctionnelle dans le PRD incrémental. Seules les adaptations nécessaires aux nouvelles exigences transversales seront retenues. 

#### 4.9. Module Preferences 

Responsabilité : gestion des préférences et paramètres utilisateur. 

Composants réutilisables : PreferencesServiceProvider, PreferencesRestController. 

Référence | Capacité à préserver 

SOC-ID-055 | Gestion des préférences utilisateur 

SOC-ID-056 | Consultation des préférences SOC-ID-057 | Modification des préférences 

SOC-ID-058 | Gestion de la visibilité des attributs 

SOC-ID-059 | Application des paramètres de confidentialité 

SOC-ID-060 | Intégration avec les préférences de notification 

Orientations d'évolution : garantir la cohérence avec la propriété des attributs et les nouvelles politiques d'autorisation. 

4.10. Synthèse du patrimoine fonctionnel 

Répartition des 60 capacités de référence 

Identity 

9 

Account 

9 

Keycloak 7 

Session 8 

Audit 

5 

Directory 

3 

Storage 

4 Professional 9 Preferences 6 

Catalogue proposé pour la préservation du patrimoine, sous réserve de vérification des comportements détaillés. 

5. Stratégie d'évolution des modules 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Tous les modules ne nécessitent pas le même niveau d'intervention. 

Module | Orientation dominante | Ampleur prévisionnelle Identity | EXTEND / FIX | Importante Account | EXTEND / FIX | Importante Keycloak | EXTEND | Importante Session | EXTEND / FIX | Importante Audit | EXTEND | Modérée Directory | KEEP / VERIFY | Limitée Storage | KEEP / VERIFY | Limitée Professional | KEEP / VERIFY | Limitée 

Preferences | KEEP / VERIFY | Limitée 

Les nouvelles fonctionnalités de récupération, MFA, fédération et réconciliation pourront nécessiter des modules ou sous-modules supplémentaires. Leur emplacement sera déterminé lors de la conception technique détaillée, sans imposer prématurément une nouvelle structure de packages. 

6. Patrimoine technique transversal 

Les mécanismes suivants devront être réutilisés prioritairement. 

Référence | Fondation technique | Orientation SOC-TECH-001 | Organisation modulaire Java | Préserver SOC-TECH-002 | Spring Boot | Préserver SOC-TECH-003 | Spring Security Resource Server | Renforcer SOC-TECH-004 | Validation JWT | Renforcer SOC-TECH-005 | Validation de l'audience | Corriger SOC-TECH-006 | Filtres de sécurité | Étendre SOC-TECH-007 | Infrastructure d'autorisation | Étendre SOC-TECH-008 | Client Security Service | Étendre SOC-TECH-009 | Client Keycloak Admin REST | Étendre SOC-TECH-010 | Clients REST Spring | Mutualiser SOC-TECH-011 | Propagation des identifiants de corrélation | Préserver et renforcer SOC-TECH-012 | Gestion des erreurs API | Harmoniser SOC-TECH-013 | Validation des DTO | Préserver SOC-TECH-014 | Mapping MapStruct | Préserver SOC-TECH-015 | Spring Data JPA | Préserver SOC-TECH-016 | Transactions PostgreSQL | Préserver SOC-TECH-017 | Migrations Flyway | Préserver SOC-TECH-018 | Documentation OpenAPI | Étendre SOC-TECH-019 | Tests JUnit et Mockito | Étendre 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

SOC-TECH-020 | Tests d'intégration | Étendre 

SOC-TECH-021 | Testcontainers | Réutiliser SOC-TECH-022 | WireMock | Réutiliser SOC-TECH-023 | JaCoCo | Renforcer SOC-TECH-024 | Spotless | Préserver SOC-TECH-025 | Actuator et Micrometer | Étendre SOC-TECH-026 | Métriques des intégrations | Étendre SOC-TECH-027 | Configuration Maven | Préserver et vérifier 

SOC-TECH-028 | Configuration par environnement | Corriger et renforcer 

SOC-TECH-029 | Planification des traitements périodiques | Réutiliser 

SOC-TECH-030 | Mécanismes de reprise des opérations | Généraliser 

Ces 30 fondations constituent un catalogue transversal proposé. Elles ne doivent pas devenir 30 demandes de réimplémentation. 

7. Préservation du modèle de données 

7.1. Catalogue des 20 tables existantes 

Les noms suivants ont été vérifiés dans les migrations SQL de l'archive. 

Table | Domaine | Orientation user_identity | Identity / Account | Étendre user_contact | Identity | Étendre SOC-ID-001 — Création d'une identité utilisateur SOC-ID-002 — Attribution d'un identifiant ASPEN unique SOC-ID-003 — Association avec l'identifiant Keycloak SOC-ID-004 — Consultation de sa propre identité SOC-ID-005 — Consultation autorisée d'une identité SOC-ID-006 — Modification des informations personnelles SOC-ID-007 — Gestion des contacts 

SOC-ID-008 — Contrôle d'unicité des adresses email SOC-ID-009 — Normalisation des informations utilisateur SOC-ID-010 — Gestion des états de compte SOC-ID-011 — Activation après vérification SOC-ID-012 — Suspension administrative SOC-ID-013 — Réactivation administrative SOC-ID-014 — Désactivation de compte SOC-ID-015 — Mécanismes existants de suppression 

SOC-ID-016 — Historique du cycle de vie 

SOC-ID-017 — Modification de l'adresse email 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW SOC-ID-018 — Suivi et reprise des opérations distribuées SOC-ID-019 — Communication avec l'API d'administration Keycloak SOC-ID-020 — Authentification technique du client SOC-ID-021 — Gestion des jetons techniques SOC-ID-022 — Provisionnement des utilisateurs Keycloak SOC-ID-023 — Consultation et modification des utilisateurs Keycloak SOC-ID-024 — Déclenchement des actions de vérification SOC-ID-025 — Gestion des erreurs et métriques des appels Keycloak SOC-ID-026 — Consultation des sessions utilisateur SOC-ID-027 — Identification de la session courante SOC-ID-028 — Consultation de l'historique SOC-ID-029 — Révocation d'une session SOC-ID-030 — Révocation des autres sessions SOC-ID-031 — Synchronisation périodique avec Keycloak SOC-ID-032 — Persistance des événements de session SOC-ID-033 — Politique existante de conservation et de purge SOC-ID-034 — Enregistrement des événements d'audit SOC-ID-035 — Identification des acteurs et opérations SOC-ID-036 — Corrélation des événements SOC-ID-037 — Expurgation des informations sensibles SOC-ID-038 — Persistance transactionnelle des traces métier applicables SOC-ID-039 — Recherche des utilisateurs SOC-ID-040 — Consultation des informations autorisées SOC-ID-041 — Contrôle de la visibilité des informations SOC-ID-042 — Gestion des fichiers de profil SOC-ID-043 — Enregistrement des métadonnées SOC-ID-044 — Consultation et accès autorisé aux fichiers SOC-ID-045 — Gestion du cycle de vie des fichiers SOC-ID-046 — Gestion du profil professionnel SOC-ID-047 — Gestion des compétences SOC-ID-048 — Gestion des expériences professionnelles SOC-ID-049 — Gestion des certifications SOC-ID-050 — Gestion des formations SOC-ID-051 — Gestion des langues SOC-ID-052 — Gestion de la disponibilité SOC-ID-053 — Gestion des liens professionnels 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW SOC-ID-054 — Consultation des informations professionnelles autorisées SOC-ID-055 — Gestion des préférences utilisateur SOC-ID-056 — Consultation des préférences SOC-ID-057 — Modification des préférences SOC-ID-058 — Gestion de la visibilité des attributs SOC-ID-059 — Application des paramètres de confidentialité SOC-ID-060 — Intégration avec les préférences de notification SOC-TECH-001 — Organisation modulaire Java | Préserver SOC-TECH-002 — Spring Boot | Préserver SOC-TECH-003 — Spring Security Resource Server | Renforcer SOC-TECH-004 — Validation JWT | Renforcer SOC-TECH-005 — Validation de l'audience | Corriger SOC-TECH-006 — Filtres de sécurité | Étendre SOC-TECH-007 — Infrastructure d'autorisation | Étendre SOC-TECH-008 — Client Security Service | Étendre SOC-TECH-009 — Client Keycloak Admin REST | Étendre SOC-TECH-010 — Clients REST Spring | Mutualiser SOC-TECH-011 — Propagation des identifiants de corrélation | Préserver et renforcer SOC-TECH-012 — Gestion des erreurs API | Harmoniser SOC-TECH-013 — Validation des DTO | Préserver SOC-TECH-014 — Mapping MapStruct | Préserver SOC-TECH-015 — Spring Data JPA | Préserver SOC-TECH-016 — Transactions PostgreSQL | Préserver SOC-TECH-017 — Migrations Flyway | Préserver SOC-TECH-018 — Documentation OpenAPI | Étendre SOC-TECH-019 — Tests JUnit et Mockito | Étendre SOC-TECH-020 — Tests d'intégration | Étendre SOC-TECH-021 — Testcontainers | Réutiliser SOC-TECH-022 — WireMock | Réutiliser SOC-TECH-023 — JaCoCo | Renforcer SOC-TECH-024 — Spotless | Préserver SOC-TECH-025 — Actuator et Micrometer | Étendre SOC-TECH-026 — Métriques des intégrations | Étendre SOC-TECH-027 — Configuration Maven | Préserver et vérifier SOC-TECH-028 — Configuration par environnement | Corriger et renforcer SOC-TECH-029 — Planification des traitements périodiques | Réutiliser 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

SOC-TECH-030 — Mécanismes de reprise des opérations | Généraliser 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **10 — Analyse différentielle et classification des écarts** 

Extrait de référence : Texte collé(1).txt, lignes 4779–4860. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

Réfléchi pendant 45s 

ASPEN — Étape 10.10 : Matrice différentielle consolidée 

L'étape 10.9 est validée avec l'option C — Industrialisation progressive fondée sur le risque, ainsi que les neuf paramètres complémentaires retenus. 

Nous arrivons à la dernière sous-étape de l'analyse différentielle d'Identity Service. Elle constitue la transition entre le travail de conception réalisé jusqu'à présent et la rédaction du nouveau PRD incrémental. 

L'objectif est désormais de transformer l'ensemble des décisions, exigences, écarts et travaux candidats en un référentiel cohérent, sans redondance et directement exploitable pour la future implémentation. 

Le nouveau PRD ne devra pas demander de redévelopper les fonctionnalités existantes et conformes. 

1. État d'avancement 

Étape 10 — Analyse différentielle 

90 % 

10.1 — Inventaire technique et cartographie 

#### Validée 

10.2 — Configuration et gouvernance Keycloak 

#### Validée 

10.3 — Authentification, JWT et sécurité centralisée 

#### Validée 

10.4 — Provisionnement, profil et modèle de données 

#### Validée 

10.5 — Synchronisation, événements et réconciliation 

#### Validée 

10.6 — Opérations sensibles, récupération, MFA et fédération 

#### Validée 

10.7 — Cycle de vie des comptes 

#### Validée 

10.8 — API REST et contrats interservices 

#### Validée 

10.9 — Tests, audit et exigences non fonctionnelles 

#### Validée 

10.10 — Matrice différentielle consolidée 

En cours de consolidation 

Avancement des validations de conception, et non de l'implémentation du logiciel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

2. Référentiel global à consolider 

Décisions structurantes Keycloak30 

Exigences fonctionnelles324 

Règles de gestion392 

Exigences non fonctionnelles142 

Interfaces candidates115 

Événements candidats96 

Références historiques de tests315 

Quality Gates20 

Objectifs SLO15 

Écarts et points de contrôle265 

Travaux incrémentaux bruts334 

Domaines fonctionnels14 

Ces volumes représentent les référentiels validés ou les inventaires candidats issus des étapes précédentes. Ils ne représentent pas autant de fonctionnalités distinctes restant à développer. 

La consolidation devra notamment éliminer les doublons entre les exigences fonctionnelles, les règles de gestion, les travaux techniques et les scénarios de test. 

3. Principes directeurs de la consolidation 

Référence | Principe 

CONS-ID-01 | Réutilisation prioritaire du code existant 

CONS-ID-02 | Absence de réimplémentation inutile 

CONS-ID-03 | Correction ciblée des non-conformités 

CONS-ID-04 | Extension progressive des fonctionnalités partielles 

CONS-ID-05 | Préservation de la compatibilité des consommateurs 

CONS-ID-06 | Migrations Flyway incrémentales 

CONS-ID-07 | Responsabilité unique par microservice 

CONS-ID-08 | Délégation native à Keycloak lorsque pertinente 

CONS-ID-09 | Centralisation des décisions de sécurité dans Security Service 

CONS-ID-10 | Maintien des contrôles locaux indispensables 

CONS-ID-11 | Traçabilité bidirectionnelle 

CONS-ID-12 | Déduplication par identifiant canonique 

CONS-ID-13 | Priorisation fondée sur le risque 

CONS-ID-14 | Validation expérimentale des hypothèses techniques 

CONS-ID-15 | Absence de déclaration de conformité sans preuve suffisante 

#### 4. Référence technique de départ 

Une nouvelle vérification de l'archive identity-service.zip confirme les éléments structurels suivants : 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW Indicateur | Existant 

Classes Java de production | 239 Fichiers Java de test et support | 50 Migrations Flyway | 9 Modules fonctionnels recensés | 9 

Tables existantes précédemment recensées | 20 

Contrôleurs précédemment recensés | 11 

Opérations REST précédemment recensées | 79 

Les neuf migrations existantes constituent le point de départ de l'évolution du modèle de données. Migration | Responsabilité 

V1 | Initialisation V2 | Identité utilisateur V3 | Cycle de vie et opérations de compte 

V4 | Contacts et modification email 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **11 — Stratégie de non-régression** 

Extrait de référence : Texte collé(1).txt, lignes 6510–6945. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

user_contact | Identity | Étendre 

account_lifecycle_history | Account | Étendre 

account_operation | Account | Réutiliser prioritairement 

audit_entry | Audit | Renforcer 

user_session | Session | Étendre 

session_event | Session | Étendre 

user_preferences | Preferences | Préserver 

user_field_visibility | Preferences | Préserver 

user_professional_profile | Professional | Préserver 

skill | Professional | Préserver 

user_skill | Professional | Préserver 

user_professional_experience | Professional | Préserver 

certification | Professional | Préserver 

user_education | Professional | Préserver 

language | Professional | Préserver 

user_language | Professional | Préserver 

user_availability_history | Professional | Préserver 

user_professional_link | Professional | Préserver 

profile_file | Storage | Préserver 

Orientation dominante des tables existantes 

13 tables 

Préservation prioritaire — 65 % 

7 tables 

Évolution ou renforcement — 35 % 

Orientation de conception proposée, et non estimation de la charge de développement. 

7.2. Migrations Flyway existantes 

Les neuf fichiers suivants constituent le patrimoine de migrations à préserver. 

Version | Fichier SQL 

V1 | V1__init_baseline.sql 

V2 | V2__create_user_identity.sql 

V3 | V3__create_account_lifecycle_and_operation.sql 

V4 | V4__create_user_contact_and_email_change_op.sql 

V5 | V5__create_audit_entry_and_operation_retry_support.sql 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

V6 | V6__create_session_tables.sql 

V7 | V7__create_preferences_tables.sql 

V8 | V8__create_professional_tables.sql 

V9 | V9__create_storage_tables.sql 

Les nouvelles migrations commenceront à V10, sous réserve qu'aucune migration supplémentaire n'ait été introduite dans le dépôt depuis la constitution de l'archive. 

#### 7.3. Stratégie de migration 

La stratégie EXPAND_CONTRACT précédemment validée sera obligatoire. 

1. Expand — Extension 

Ajouter les nouvelles colonnes, tables et structures compatibles avec les données existantes. 

2. Backfill — Alimentation 

Renseigner progressivement les nouvelles structures à partir des données existantes. 

3. Validate — Validation 

Vérifier l'intégrité, les contraintes, les performances et la compatibilité applicative. 

4. Contract — Consolidation 

Retirer les anciennes structures uniquement lorsque leur remplacement est validé et que les consommateurs concernés ont migré. 

Le passage à la phase Contract ne devra jamais être automatique. 

#### 7.4. Interdictions relatives aux données 

Les agents de développement ne devront pas : 

- Modifier les migrations V1 à V9 déjà appliquées. 

- Supprimer les données existantes pour faciliter une migration. 

- Activer ddl-auto: create ou create-drop sur un environnement persistant. 

- Utiliser Flyway Clean sur une base contenant des données à préserver. 

- Créer une table redondante sans étude de réutilisation. 

- Réduire une longueur de colonne sans vérifier les données existantes. 

- Introduire une suppression en cascade non maîtrisée. 

- Accéder directement aux tables internes de Keycloak ou des autres microservices. 

8. Préservation des API REST 

Le patrimoine précédemment recensé comprend 79 opérations REST réparties entre 11 contrôleurs. 

Domaine | Opérations recensées 

Account | 11 

Identity | 7 

Directory | 3 Preferences | 6 

Professional | 33 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW Session | 9 Storage | 10 Total | 79 8.1. Interfaces existantes à préserver prioritairement Méthode | Route existante POST | /api/v1/identities GET | /api/v1/identities/me PATCH | /api/v1/identities/me GET | /api/v1/identities/{id} PATCH | /api/v1/identities/me/email POST | /api/v1/identities/me/email/confirmation GET | /api/v1/admin/identities GET | /api/v1/admin/account-operations GET | /api/v1/sessions/me GET | /api/v1/sessions/me/current GET | /api/v1/sessions/me/history Il s'agit d'un extrait du patrimoine recensé, et non du catalogue OpenAPI exhaustif. 8.2. Politique de compatibilité Modification | Politique Ajout d'un endpoint | Autorisé si justifié Ajout d'un champ facultatif | Autorisé après vérification contractuelle 

Ajout d'un champ obligatoire | Analyse de compatibilité obligatoire Suppression d'un champ | Migration progressive Modification d'un type de données | Contrôle de compatibilité Renommage d'un endpoint | Adaptateur ou dépréciation progressive Modification d'un code HTTP | Analyse des consommateurs Renforcement de sécurité | Obligatoire lorsque nécessaire Suppression d'un endpoint | Après validation de la migration 

La compatibilité ne devra jamais servir de justification au maintien d'une vulnérabilité. 8.3. Exemple : évolution du format des erreurs 

Format existant recensé { "timestamp": "...", "status": 403, "code": "ACCESS_DENIED", "message": "...", 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW "path": "...", "traceId": "..." } Illustration du modèle ApiErrorResponse existant. Format cible proposé { "type": "urn:aspen:problem:access-denied", "title": "Access denied", "status": 403, "detail": "...", "instance": "...", "code": "ACCESS_DENIED", "traceId": "..." } Illustration d'une réponse Problem Details RFC 9457. 

L'évolution devra préserver les informations utiles aux consommateurs existants, notamment les codes métier et les identifiants de corrélation. 

9. Catalogue normatif des contraintes de non-régression 

Je propose 60 contraintes canoniques, qui seront intégrées au PRD avec les identifiants NR-ID-001 à NRID-060. 

9.1. Architecture et organisation du code 

Référence | Contrainte obligatoire 

NR-ID-001 | Préserver les responsabilités des neuf modules existants. NR-ID-002 | Réutiliser les services existants avant d'en créer de nouveaux. NR-ID-003 | Préserver la séparation des responsabilités entre microservices. NR-ID-004 | Interdire les dépendances circulaires non maîtrisées. NR-ID-005 | Justifier toute nouvelle dépendance Maven. 

NR-ID-006 | Préserver la cohérence des conventions Java existantes. 

NR-ID-007 | Maintenir l'indépendance des bases de données. 

NR-ID-008 | Préserver la compilation reproductible du projet. 

9.2. Identités et comptes 

Référence | Contrainte obligatoire NR-ID-009 | Préserver les identifiants ASPEN existants. NR-ID-010 | Préserver les associations valides avec Keycloak. NR-ID-011 | Préserver l'unicité des identités. NR-ID-012 | Préserver les informations personnelles valides. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

NR-ID-013 | Préserver les contacts existants. 

NR-ID-014 | Maintenir la consultation et la modification autorisées du profil. NR-ID-015 | Préserver les historiques de cycle de vie selon la rétention applicable. NR-ID-016 | Préserver les mécanismes de suspension et de réactivation. NR-ID-017 | Interdire toute élévation de privilèges introduite par une migration. NR-ID-018 | Interdire la réactivation involontaire d'un compte suspendu ou supprimé. 

9.3. Authentification et sécurité 

Référence | Contrainte obligatoire 

NR-ID-019 | Maintenir Keycloak comme fournisseur d'identité et émetteur de jetons. NR-ID-020 | Préserver la validation locale des jetons. NR-ID-021 | Ne pas affaiblir les contrôles d'audience. NR-ID-022 | Maintenir le principe Fail-Closed. NR-ID-023 | Préserver les contrôles d'autorisation métier. NR-ID-024 | Interdire l'utilisation d'une ancienne décision ALLOW comme solution de secours. NR-ID-025 | Préserver la séparation des identités humaines et techniques. NR-ID-026 | Interdire le stockage de credentials utilisateur dans Identity Service. NR-ID-027 | Interdire l'exposition des secrets dans les logs et erreurs. NR-ID-028 | Maintenir la protection des endpoints administratifs. 

9.4. Sessions et synchronisation 

Référence | Contrainte obligatoire 

NR-ID-029 | Maintenir la consultation des sessions. NR-ID-030 | Maintenir l'identification de la session courante. NR-ID-031 | Maintenir les capacités de révocation. NR-ID-032 | Préserver les historiques de session selon la rétention applicable. NR-ID-033 | Maintenir un mécanisme de rattrapage des événements manquants. NR-ID-034 | Interdire les doubles effets métier lors d'un retraitement. NR-ID-035 | Préserver les opérations distribuées non terminées pendant les migrations. NR-ID-036 | Interdire l'écrasement d'une donnée autoritative par une projection obsolète. 

9.5. Données et migrations 

Référence | Contrainte obligatoire 

NR-ID-037 | Préserver les migrations Flyway déjà appliquées. NR-ID-038 | Introduire les évolutions par migrations incrémentales. NR-ID-039 | Préserver les données existantes dont la conservation est légitime. NR-ID-040 | Préserver l'intégrité référentielle. NR-ID-041 | Valider les migrations sur une base vierge et une base représentative de l'existant. NR-ID-042 | Interdire les migrations destructives non approuvées. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW NR-ID-043 | Préserver les contraintes d'unicité nécessaires. NR-ID-044 | Empêcher la résurrection de comptes supprimés après restauration. 

9.6. API et contrats 

Référence | Contrainte obligatoire NR-ID-045 | Préserver les interfaces REST compatibles existantes. NR-ID-046 | Documenter toute rupture contractuelle. NR-ID-047 | Maintenir la nomenclature canonique identities. NR-ID-048 | Préserver les codes d'erreur métier utiles. NR-ID-049 | Maintenir la corrélation des requêtes. NR-ID-050 | Mettre à jour OpenAPI lors de chaque évolution d'interface. 9.7. Audit, confidentialité et qualité Référence | Contrainte obligatoire NR-ID-051 | Préserver la traçabilité des opérations sensibles. NR-ID-052 | Maintenir l'expurgation des informations confidentielles. NR-ID-053 | Interdire la modification arbitraire des traces d'audit. NR-ID-054 | Préserver les fonctionnalités du profil professionnel. NR-ID-055 | Préserver les préférences et paramètres de visibilité. NR-ID-056 | Préserver les contrôles d'accès aux fichiers de profil. NR-ID-057 | Maintenir les tests existants pertinents. NR-ID-058 | Interdire la désactivation injustifiée d'un test en échec. NR-ID-059 | Maintenir les Quality Gates applicables. 

NR-ID-060 | Interdire la livraison d'un incrément présentant une régression bloquante. 

10. Politique de refactorisation 

Trois approches sont envisageables. 

Critère | A — Conservation stricte | B — Refactorisation générale | C — Refactorisation ciblée Modification du code existant | Très limitée | Étendue | Selon les besoins 

Risque de régression | Faible à court terme | Élevé | Maîtrisable Dette technique | Peu traitée | Traitée largement | Traitée progressivement Compatibilité | Forte | Plus difficile | Forte Adaptation au PRD incrémental | Moyenne | Faible | Forte 

Option recommandée : C — Refactorisation ciblée et justifiée. 

Une refactorisation sera autorisée lorsqu'elle est nécessaire pour corriger une anomalie, introduire une fonctionnalité, mutualiser un mécanisme, améliorer la sécurité ou satisfaire une exigence non fonctionnelle. 

10.1. Conditions d'autorisation 

Condition | Exigence 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Justification | Référence à une exigence ou à un écart 

Analyse d'impact | Modules et consommateurs concernés 

Compatibilité | Préservée ou migration documentée 

Validation | Tests de non-régression 

Données | Absence de perte non autorisée 

Sécurité | Absence d'affaiblissement des protections 

Traçabilité | Modification documentée 

Les refactorisations générales motivées uniquement par une préférence stylistique seront exclues du périmètre incrémental. 

11. Stratégie de tests de non-régression 

La validation devra être progressive et fondée sur le risque. 

Stratégie de validation proposée. Les proportions illustrent les niveaux de test, pas leur nombre réel. 

11.1. Baseline de validation initiale 

Avant toute modification significative, l'incrément INC-00 devra établir une baseline reproductible. 

Référence | Travail de validation 

BASE-ID-01 | Identifier le commit de référence 

BASE-ID-02 | Vérifier les versions Java, Maven et Spring Boot 

BASE-ID-03 | Compiler le projet 

BASE-ID-04 | Exécuter les tests existants 

BASE-ID-05 | Recenser les tests réussis, échoués et ignorés 

BASE-ID-06 | Mesurer la couverture JaCoCo 

BASE-ID-07 | Exporter le contrat OpenAPI de référence 

BASE-ID-08 | Valider les migrations V1 à V9 

BASE-ID-09 | Exécuter les tests de sécurité existants 

BASE-ID-10 | Documenter les anomalies préexistantes 

Commandes Maven candidates pour ton environnement Windows, depuis la racine du dépôt : 

java -version 

mvn -version 

mvn clean compile 

mvn test 

mvn verify 

Les prérequis Docker, PostgreSQL, Keycloak et les profils de test devront être vérifiés avant l'exécution des tests d'intégration. 

#### 11.2. Gestion des anomalies préexistantes 

Une anomalie identifiée pendant l'établissement de la baseline ne devra pas être automatiquement attribuée au nouvel incrément. 

Situation | Traitement 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Test déjà en échec avant modification | Anomalie préexistante 

Test réussi avant et échoué après | Régression potentielle 

Nouveau test en échec | Exigence non satisfaite 

Test non exécuté | Validation non démontrée 

Test bloqué par une dépendance | Blocage documenté 

Test supprimé ou ignoré | Justification et validation obligatoires 

Une anomalie préexistante critique reste bloquante pour la livraison, même si elle n'a pas été introduite par le nouvel incrément. 

12. Catalogue des scénarios de non-régression 

Je propose un premier référentiel de 36 scénarios canoniques. 

Référence | Scénario à vérifier 

TNR-ID-001 | Compilation complète du service TNR-ID-002 | Démarrage avec une configuration valide TNR-ID-003 | Migration d'une base vierge TNR-ID-004 | Migration d'une base existante TNR-ID-005 | Préservation des identifiants ASPEN 

TNR-ID-006 | Création d'une identité TNR-ID-007 | Rejet d'une identité dupliquée TNR-ID-008 | Consultation de sa propre identité TNR-ID-009 | Modification autorisée du profil TNR-ID-010 | Gestion des contacts TNR-ID-011 | Vérification de l'adresse email TNR-ID-012 | Modification sécurisée de l'email TNR-ID-013 | Suspension d'un compte TNR-ID-014 | Réactivation autorisée TNR-ID-015 | Préservation des états de compte TNR-ID-016 | Reprise d'une opération distribuée TNR-ID-017 | Validation d'un JWT valide TNR-ID-018 | Rejet d'un JWT invalide ou expiré TNR-ID-019 | Rejet d'une audience incorrecte TNR-ID-020 | Refus d'un accès non autorisé TNR-ID-021 | Indisponibilité de Security Service TNR-ID-022 | Authentification technique Keycloak TNR-ID-023 | Consultation des sessions TNR-ID-024 | Identification de la session courante 

TNR-ID-025 | Révocation d'une session 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW TNR-ID-026 | Synchronisation des sessions 

TNR-ID-027 | Retraitement idempotent TNR-ID-028 | Enregistrement d'une trace d'audit TNR-ID-029 | Absence de secrets dans les logs TNR-ID-030 | Recherche dans l'annuaire TNR-ID-031 | Gestion des fichiers de profil TNR-ID-032 | Gestion du profil professionnel TNR-ID-033 | Gestion des compétences et expériences TNR-ID-034 | Gestion des préférences TNR-ID-035 | Respect de la visibilité des attributs TNR-ID-036 | Compatibilité des contrats REST 

Ces scénarios seront rapprochés des tests existants et des 315 références historiques. Ils ne devront pas systématiquement donner lieu à la création de nouveaux tests si des tests équivalents existent déjà. 

13. Matrice d'impact des lots incrémentaux 

Chaque lot devra identifier les modules existants susceptibles d'être affectés. 

Matrice prévisionnelle des impacts 

Tous les modulesImpact direct 

Impact indirect 

Pas d'impact identifié 

Analyse d'impact proposée pour orienter les tests. Elle devra être affinée à partir des fichiers réellement modifiés. 

Cette matrice permettra notamment d'éviter de négliger les modules Professional, Preferences ou Storage lors de l'introduction de changements transversaux de sécurité. 

14. Quality Gates de non-régression 

En complément des 20 Quality Gates globaux déjà retenus, je propose dix contrôles spécifiques de préservation du patrimoine. 

Référence | Contrôle | Politique 

QG-NR-01 | Compilation du patrimoine | Bloquant 

QG-NR-02 | Tests de non-régression applicables | Bloquant 

QG-NR-03 | Intégrité des migrations existantes | Bloquant 

QG-NR-04 | Migration des données existantes | Bloquant QG-NR-05 | Compatibilité des API | Bloquant QG-NR-06 | Absence de régression de sécurité | Bloquant 

QG-NR-07 | Préservation des données légitimes | Bloquant 

QG-NR-08 | Absence de désactivation injustifiée des tests | Bloquant 

QG-NR-09 | Couverture des nouveaux comportements | Bloquant 

QG-NR-10 | Traçabilité des modifications | Bloquant 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

Ces contrôles seront rattachés aux Quality Gates canoniques existants afin d'éviter la multiplication de mécanismes CI/CD redondants. 

15. Procédure de modification d'un composant existant 

Cette procédure devra être intégrée aux instructions destinées aux agents IA. 

1. Identifier l'exigence incrémentale 

Déterminer le besoin exact et les contraintes de non-régression associées. 

2. Inspecter les composants existants 

Identifier les services, entités, repositories, contrôleurs et tests concernés. 

3. Établir l'état initial 

Vérifier le comportement avant modification. 

4. Déterminer les impacts 

Examiner les données, API, dépendances et contrôles de sécurité. 

5. Réaliser la modification minimale nécessaire 

Réutiliser les composants compatibles et éviter les changements hors périmètre. 

6. Exécuter les validations 

Vérifier les nouveaux critères d'acceptation et les comportements existants. 

7. Documenter les résultats 

Mettre à jour la traçabilité et signaler les éventuelles limitations. 

16. Critères d'acceptation de la préservation du patrimoine 

Une évolution ne pourra être déclarée conforme que si les critères applicables sont satisfaits. 

Référence | Critère d'acceptation 

CA-NR-01 | Le service compile avec les versions technologiques retenues. 

CA-NR-02 | Les modules non concernés restent opérationnels. CA-NR-03 | Les identifiants utilisateur existants sont préservés. CA-NR-04 | Les données dont la conservation est légitime restent accessibles. CA-NR-05 | Les migrations Flyway historiques restent valides. CA-NR-06 | Les interfaces compatibles restent utilisables. CA-NR-07 | Les nouvelles protections ne peuvent pas être contournées. CA-NR-08 | Les opérations distribuées existantes ne sont pas perdues. CA-NR-09 | Les historiques applicables restent cohérents. CA-NR-10 | Les tests de non-régression applicables réussissent. CA-NR-11 | Les Quality Gates applicables sont satisfaits. CA-NR-12 | Les écarts résiduels et preuves de validation sont documentés. 

17. Orientations définitives proposées 

Référence | Orientation 

AD-NR-01 | Préserver les neuf modules existants 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

AD-NR-02 | Formaliser les 60 capacités de référence 

AD-NR-03 | Réutiliser les 30 fondations techniques AD-NR-04 | Préserver les identifiants ASPEN AD-NR-05 | Préserver les 20 tables existantes selon les besoins AD-NR-06 | Maintenir les migrations V1 à V9 AD-NR-07 | Appliquer la stratégie Expand-Contract AD-NR-08 | Maintenir la compatibilité progressive des API AD-NR-09 | Prioriser la sécurité sur la compatibilité dangereuse AD-NR-10 | Réutiliser les tests existants AD-NR-11 | Établir une baseline reproductible AD-NR-12 | Distinguer anomalies préexistantes et régressions AD-NR-13 | Autoriser uniquement les refactorisations justifiées 

AD-NR-14 | Formaliser l'analyse d'impact 

AD-NR-15 | Appliquer les 60 contraintes de non-régression AD-NR-16 | Mutualiser les scénarios de validation AD-NR-17 | Maintenir les Quality Gates bloquants AD-NR-18 | Documenter les preuves de validation AD-NR-19 | Préserver les fonctionnalités hors périmètre incrémental AD-NR-20 | Interdire les réimplémentations inutiles 18. Bilan de l'étape 11.2 

Socle existant Modules fonctionnels9 

Classes Java239 

Tables existantes20 Migrations Flyway9 Opérations REST recensées79 Fichiers de test et support50 Référentiel proposé pour le PRD Capacités fonctionnelles60 Fondations techniques30 Contraintes de non-régression60 

Scénarios de test36 

Travaux de baseline10 Contrôles Quality Gates10 Critères d'acceptation12 Orientations de préservation20 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

#### 18.1. Limites de cette formalisation 

La nouvelle inspection de l'archive a confirmé les nombres de fichiers Java, les composants nommés, les neuf migrations et les vingt tables. 

Cependant, les 60 capacités fonctionnelles constituent un catalogue de préservation proposé à partir de cette inspection structurelle et des analyses précédentes. Leur comportement individuel n'a pas été intégralement revérifié. 

Aucune compilation, aucun test, aucune migration et aucune modification du code source n'ont été exécutés pendant cette sous-étape. La matrice d'impact, les nouveaux identifiants et les contraintes de non-régression restent des propositions de conception soumises à validation. 

19. Validation de l'étape 11.2 

Stratégie de préservation du patrimoine 

Option A — Conservation stricte du code existant 

Option B — Refactorisation générale du patrimoine 

Option C — Préservation active et évolution ciblée (recommandée) 

Organisation des modulesPréserver et étendre les modules existants 

Autoriser une réorganisation justifiée 

RefactorisationCiblée et justifiée 

Améliorations opportunistes supplémentaires 

Migrations de donnéesExpand-Contract progressif 

Migrations additives uniquement 

Compatibilité des APICompatibilité progressive 

Rétrocompatibilité stricte hors corrections de sécurité indispensables 

Baseline technique initialeObligatoire avant les évolutions significatives 

Établissement progressif par module 

Tests de non-régressionFondés sur les risques et les impacts 

Suite complète à chaque modification 

Quality GatesContrôles bloquants 

Exceptions formelles pour les contrôles non critiques uniquement 

Réutilisation des composantsRéutilisation prioritaire 

Réutilisation ou remplacement selon analyse 

Valider l'option C 

20. Prochaine sous-étape — 11.3 

Après validation, nous commencerons la formalisation des véritables exigences incrémentales du nouveau PRD. 

L'étape 11.3 couvrira les six premiers lots : 

Lot | Périmètre | Priorité 

LOT-ID-01 | Gouvernance Keycloak et configuration | P0 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW LOT-ID-02 | Authentification OIDC et SSO | P0 LOT-ID-03 | Validation JWT et cryptographie | P0 LOT-ID-04 | Sécurité centralisée et Fail-Closed | P0 LOT-ID-05 | Classification des endpoints | P0 LOT-ID-06 | Authentification et résilience interservices | P0 

Pour chacun de ces lots, nous définirons les exigences incrémentales normatives, les règles de gestion, les composants à réutiliser, les contrats externes, les critères d'acceptation et les conditions de livraison. 

Cette prochaine étape constituera le premier ensemble de spécifications directement destinées à l'implémentation du nouveau PRD Identity Service. 

Je valide l'option C pour l'étape 11.2 : préservation active et évolution ciblée. Paramètres : modules = PRESERVE_EXTEND, refactorisation = TARGETED, migrations = EXPAND_CONTRACT, API = PROGRESSIVE_COMPATIBILITY, baseline = MANDATORY, tests = RISK_IMPACT_BASED, Quality Gates = BLOCKING, réutilisation = REUSE_FIRST. Je valide le catalogue des 60 capacités fonctionnelles, les 30 fondations techniques, les 60 contraintes NR-ID-001 à NR-ID-060, les 36 scénarios de non-régression, les 10 travaux de baseline, les 10 contrôles Quality Gates, les 12 critères d'acceptation, la matrice prévisionnelle des impacts et les 20 orientations AD-NR-01 à AD-NR-20, sous réserve de la traçabilité exhaustive, de la compatibilité des données et des validations techniques réelles. Passons à l'étape 11.3 : exigences incrémentales de sécurité. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **12 — Gouvernance et configuration Keycloak** 

LOT-ID-01 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-01-001** Rendre obligatoire la sélection explicite du profil Spring Boot. | FIX 

**ASP-ID-INC-01-002** Externaliser les configurations dépendantes de l'environnement. | FIX **ASP-ID-INC-01-003** Harmoniser les URL, ports et paramètres de connexion à Keycloak. | FIX **ASP-ID-INC-01-004** Valider les paramètres de configuration critiques au démarrage. | EXTEND 

**ASP-ID-INC-01-005** Externaliser et sécuriser les secrets techniques. | EXTEND 

**ASP-ID-INC-01-006** Établir un référentiel versionné de configuration du realm aspen. | BUILD 

**ASP-ID-INC-01-007** Établir un catalogue des clients Keycloak et de leurs responsabilités. | BUILD 

**ASP-ID-INC-01-008** Appliquer des politiques de sécurité différenciées selon les catégories de clients. | EXTEND 

**ASP-ID-INC-01-009** Restreindre les URI de redirection et les origines autorisées. | EXTEND 

**ASP-ID-INC-01-010** Appliquer le principe du moindre privilège aux clients d'administration. | EXTEND **ASP-ID-INC-01-011** Détecter les écarts entre la configuration effective et le référentiel validé. | BUILD **ASP-ID-INC-01-012** Automatiser les contrôles de conformité de la configuration Keycloak. | BUILD 

### **Règles de gestion** 

**RG-ID-INC-01-001** Aucun profil d'environnement ne doit être activé implicitement. 

**RG-ID-INC-01-002** La configuration commune doit contenir uniquement les invariants applicatifs. 

**RG-ID-INC-01-003** Les secrets ne doivent pas être versionnés dans Git. 

**RG-ID-INC-01-004** Une configuration critique absente doit empêcher le démarrage. 

**RG-ID-INC-01-005** Les communications de production doivent utiliser HTTPS. 

**RG-ID-INC-01-006** Les paramètres de sécurité ne doivent pas être désactivés pour faciliter les tests. 

**RG-ID-INC-01-007** Chaque client Keycloak doit disposer d'une responsabilité documentée. 

**RG-ID-INC-01-008** Les URI de redirection doivent être explicitement autorisées. 

**RG-ID-INC-01-009** Les origines CORS doivent être définies par liste d'autorisation. 

**RG-ID-INC-01-010** Toute modification du référentiel Keycloak doit être traçable. 

### **Critères d’acceptation** 

**CA-ID-INC-01-001** Profil absent | Échec du démarrage 

**CA-ID-INC-01-002** Paramètre critique absent | Échec explicite du démarrage 

**CA-ID-INC-01-003** Configuration locale valide | Démarrage réussi 

**CA-ID-INC-01-004** Configuration de production non sécurisée | Rejet 

**CA-ID-INC-01-005** URI de redirection non autorisée | Refus Keycloak 

**CA-ID-INC-01-006** Client technique sans permission | Accès refusé 

**CA-ID-INC-01-007** Secret présent dans un fichier versionné | Quality Gate en échec 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**CA-ID-INC-01-008** Configuration Keycloak divergente | Écart détecté et signalé 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **13 — Authentification OIDC** 

LOT-ID-02 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-02-001** Formaliser le contrat d'authentification OIDC entre Keycloak et ASPEN. | EXTEND 

**ASP-ID-INC-02-002** Imposer Authorization Code Flow avec PKCE S256 pour les parcours interactifs retenus. | VERIFY 

**ASP-ID-INC-02-003** Interdire les flux d'authentification non autorisés. | VERIFY 

**ASP-ID-INC-02-004** Vérifier les mécanismes de protection contre les attaques sur les parcours OIDC. | VERIFY 

**ASP-ID-INC-02-005** Garantir la séparation entre authentification et activation métier. | EXTEND 

**ASP-ID-INC-02-006** Harmoniser la gestion des sessions SSO. | EXTEND 

**ASP-ID-INC-02-007** Sécuriser le renouvellement des jetons. | VERIFY 

**ASP-ID-INC-02-008** Formaliser le parcours de déconnexion utilisateur. | EXTEND 

**ASP-ID-INC-02-009** Gérer les erreurs d'authentification et les interruptions de parcours. | EXTEND 

**ASP-ID-INC-02-010** Vérifier la compatibilité des parcours natifs Keycloak avec les politiques ASPEN. | INVESTIGATE 

### **Règles de gestion** 

**RG-ID-INC-02-001** Keycloak demeure l'unique fournisseur d'authentification. 

**RG-ID-INC-02-002** Identity Service ne doit pas recevoir ni vérifier les mots de passe utilisateur. 

**RG-ID-INC-02-003** Les parcours interactifs doivent utiliser les protections OIDC applicables, notamment PKCE, state et nonce. 

**RG-ID-INC-02-004** Implicit Flow et Direct Access Grants doivent être désactivés pour les clients ASPEN concernés. 

**RG-ID-INC-02-005** Un compte authentifié mais non activé ne doit pas obtenir un accès métier complet. 

**RG-ID-INC-02-006** Les refresh tokens doivent être gérés par Keycloak et le client OIDC autorisé. 

**RG-ID-INC-02-007** Identity Service ne doit pas persister les refresh tokens utilisateur. 

**RG-ID-INC-02-008** La déconnexion doit prendre en compte la session Keycloak et les restrictions de sécurité applicables. 

### **Critères d’acceptation** 

**CA-ID-INC-02-001** Authentification OIDC valide | Authentification réussie 

**CA-ID-INC-02-002** PKCE verifier incorrect | Refus 

**CA-ID-INC-02-003** Flux non autorisé | Refus 

**CA-ID-INC-02-004** Compte métier non activé | Accès métier restreint 

**CA-ID-INC-02-005** Renouvellement valide | Nouveau jeton 

**CA-ID-INC-02-006** Réutilisation interdite d'un refresh token | Refus 

**CA-ID-INC-02-007** Déconnexion utilisateur | Session invalidée selon la politique applicable 

**CA-ID-INC-02-008** Session expirée | Nouvelle authentification requise 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **14 — Validation JWT, claims et jetons** 

LOT-ID-03 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-03-001** Rendre obligatoire la validation de l'audience JWT dans tous les profils. | FIX 

**ASP-ID-INC-03-002** Renforcer la validation des claims obligatoires. | EXTEND 

**ASP-ID-INC-03-003** Restreindre les algorithmes cryptographiques autorisés. | EXTEND 

**ASP-ID-INC-03-004** Distinguer les jetons utilisateur, techniques et ID tokens. | EXTEND 

**ASP-ID-INC-03-005** Harmoniser la validation de l'émetteur et des identifiants de clés. | EXTEND 

**ASP-ID-INC-03-006** Sécuriser la récupération et la mise en cache des clés JWKS. | EXTEND 

**ASP-ID-INC-03-007** Distinguer un jeton invalide d'une indisponibilité des clés nécessaires à sa validation. | FIX 

**ASP-ID-INC-03-008** Formaliser la rotation planifiée des clés de signature. | BUILD 

**ASP-ID-INC-03-009** Prendre en charge le blocage des clés compromises. | EXTEND 

**ASP-ID-INC-03-010** Formaliser le catalogue des claims OIDC autorisés. | BUILD 

**ASP-ID-INC-03-011** Supprimer progressivement la dépendance aux permissions métier dynamiques contenues dans les jetons. | FIX 

**ASP-ID-INC-03-012** Automatiser les tests de conformité cryptographique et JWT. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-03-001** L'audience attendue est obligatoire dans tous les profils. 

**RG-ID-INC-03-002** Un jeton destiné exclusivement à un autre microservice doit être rejeté. 

**RG-ID-INC-03-003** Une configuration d'audience absente ou invalide doit empêcher le démarrage du service. 

**RG-ID-INC-03-004** Les jetons techniques restent soumis aux contrôles d'audience et de permissions. 

**RG-ID-INC-03-005** Les algorithmes non autorisés doivent être rejetés. 

**RG-ID-INC-03-006** Une clé inconnue doit déclencher une récupération JWKS contrôlée. 

**RG-ID-INC-03-007** Une indisponibilité JWKS ne doit pas entraîner une validation permissive. 

**RG-ID-INC-03-008** Une clé compromise doit être bloquée même si elle reste en cache. 

**RG-ID-INC-03-009** Les microservices ne doivent pas émettre de jetons concurrents à Keycloak. 

**RG-ID-INC-03-010** Les jetons bruts ne doivent pas être persistés dans Identity Service. 

**RG-ID-INC-03-011** Les permissions métier dynamiques ne doivent pas dépendre exclusivement des claims JWT. 

**RG-ID-INC-03-012** La date d'émission d'un jeton ne doit pas être assimilée à la date d'authentification de l'utilisateur. 

### **Critères d’acceptation** 

**CA-ID-INC-03-001** JWT valide et audience correcte | Poursuite des contrôles 

**CA-ID-INC-03-002** Audience incorrecte | HTTP 401 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-03-003** Audience absente | HTTP 401 

**CA-ID-INC-03-004** Émetteur incorrect | HTTP 401 **CA-ID-INC-03-005** Jeton expiré | HTTP 401 **CA-ID-INC-03-006** Signature invalide | HTTP 401 **CA-ID-INC-03-007** Algorithme interdit | HTTP 401 **CA-ID-INC-03-008** ID token présenté à une API | HTTP 401 

**CA-ID-INC-03-009** Clé inconnue et JWKS indispensable indisponible | HTTP 503 

**CA-ID-INC-03-010** Clé compromise connue | HTTP 401 

**CA-ID-INC-03-011** Rotation planifiée avec chevauchement valide | Continuité de validation 

**CA-ID-INC-03-012** Permissions JWT devenues obsolètes | Décision fondée sur les politiques actuelles 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **15 — Évaluation centralisée des accès** 

LOT-ID-04 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-04-001** Généraliser l'évaluation centralisée à toutes les requêtes protégées non exemptées. | EXTEND 

**ASP-ID-INC-04-002** Réutiliser l'infrastructure d'autorisation existante. | EXTEND 

**ASP-ID-INC-04-003** Enrichir le contrat de décision de sécurité. | EXTEND 

**ASP-ID-INC-04-004** Transmettre un contexte utilisateur et opérationnel vérifiable. | EXTEND 

**ASP-ID-INC-04-005** Appliquer strictement la politique Fail-Closed. | FIX / VERIFY 

**ASP-ID-INC-04-006** Distinguer les refus d'autorisation des indisponibilités techniques. | FIX 

**ASP-ID-INC-04-007** Prendre en compte la fraîcheur des informations indispensables à la décision. | EXTEND 

**ASP-ID-INC-04-008** Prendre en compte les révocations et restrictions de sécurité. | EXTEND 

**ASP-ID-INC-04-009** Préparer la prise en charge des challenges de réauthentification et Step-Up. | EXTEND 

**ASP-ID-INC-04-010** Préserver les autorisations métier locales. | VERIFY 

**ASP-ID-INC-04-011** Garantir la traçabilité des décisions de sécurité. | EXTEND 

**ASP-ID-INC-04-012** Automatiser les tests de refus, d'indisponibilité et de contournement. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-04-001** Toute requête protégée non exemptée doit être évaluée par Security Service. 

**RG-ID-INC-04-002** La validation locale du jeton doit précéder l'évaluation distante. 

**RG-ID-INC-04-003** Seule une décision ALLOW valide permet de poursuivre les contrôles métier. 

**RG-ID-INC-04-004** Une ancienne décision ALLOW ne doit jamais servir de fallback. 

**RG-ID-INC-04-005** Une réponse distante absente ou inexploitable doit bloquer l'accès. 

**RG-ID-INC-04-006** Une panne de Security Service ne doit pas être assimilée à un refus métier. 

**RG-ID-INC-04-007** Les restrictions de sécurité doivent être prises en compte avant les opérations protégées. 

**RG-ID-INC-04-008** Les informations indispensables à la décision doivent respecter les exigences de fraîcheur. 

**RG-ID-INC-04-009** Les opérations critiques doivent faire l'objet d'une nouvelle vérification lorsque nécessaire avant leur exécution irréversible. 

**RG-ID-INC-04-010** Les décisions de sécurité doivent être corrélables aux opérations métier. 

### **Critères d’acceptation** 

**CA-ID-INC-04-001** JWT valide, ALLOW et autorisation métier valide | Succès 

**CA-ID-INC-04-002** Décision DENY | Refus 

**CA-ID-INC-04-003** Security Service indisponible | HTTP 503 

**CA-ID-INC-04-004** Timeout distant | HTTP 503 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-04-005** Réponse vide ou malformée | HTTP 503 

**CA-ID-INC-04-006** Ancienne décision ALLOW disponible pendant une panne | Aucun accès accordé **CA-ID-INC-04-007** Jeton révoqué | Accès refusé 

**CA-ID-INC-04-008** ALLOW mais autorisation métier insuffisante | Refus 

**CA-ID-INC-04-009** Réauthentification requise | Challenge approprié 

**CA-ID-INC-04-010** Données indispensables de sécurité trop anciennes | Aucun accès permissif 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **16 — Classification et protection des endpoints** 

LOT-ID-05 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-05-001** Établir le catalogue exhaustif des endpoints existants. | BUILD 

**ASP-ID-INC-05-002** Attribuer une classification de sécurité à chaque opération REST. | BUILD 

**ASP-ID-INC-05-003** Appliquer une politique de refus par défaut. | FIX 

**ASP-ID-INC-05-004** Formaliser les permissions nécessaires à chaque endpoint. | EXTEND **ASP-ID-INC-05-005** Définir les exemptions à l'évaluation centralisée de manière individuelle. | EXTEND 

**ASP-ID-INC-05-006** Prévenir les boucles d'évaluation entre microservices. | EXTEND **ASP-ID-INC-05-007** Renforcer les filtres Spring Security existants. | FIX 

**ASP-ID-INC-05-008** Sécuriser les endpoints Actuator et d'infrastructure. | EXTEND **ASP-ID-INC-05-009** Vérifier la protection des endpoints administratifs et internes. | VERIFY 

**ASP-ID-INC-05-010** Bloquer en CI/CD l'introduction d'endpoints non classifiés. | BUILD 

### **Règles de gestion** 

**RG-ID-INC-05-001** Chaque endpoint doit disposer d'une classification explicite. 

**RG-ID-INC-05-002** Un endpoint non classifié doit être refusé par défaut. 

**RG-ID-INC-05-003** La classification doit porter sur la méthode HTTP et le chemin. **RG-ID-INC-05-004** Une exemption ne doit pas être accordée à un préfixe générique non maîtrisé. 

**RG-ID-INC-05-005** Les endpoints internes doivent vérifier les identités techniques autorisées. 

**RG-ID-INC-05-006** Les endpoints exemptés doivent maintenir les contrôles locaux. 

**RG-ID-INC-05-007** Les exemptions doivent être justifiées, documentées et testées. 

**RG-ID-INC-05-008** Les endpoints administratifs doivent vérifier les permissions spécifiques. 

**RG-ID-INC-05-009** Les endpoints d'infrastructure ne doivent pas exposer de secrets. 

**RG-ID-INC-05-010** Toute modification de classification doit faire l'objet d'un contrôle de conformité. 

### **Critères d’acceptation** 

**CA-ID-INC-05-001** Endpoint non classifié | Refus 

**CA-ID-INC-05-002** Endpoint utilisateur sans jeton | HTTP 401 

**CA-ID-INC-05-003** Endpoint administrateur avec utilisateur non autorisé | HTTP 403 

**CA-ID-INC-05-004** Endpoint interne avec client technique non autorisé | Refus 

**CA-ID-INC-05-005** Endpoint exempté avec jeton technique valide | Contrôles locaux appliqués **CA-ID-INC-05-006** Appel d'évaluation nécessitant une information interne | Absence de boucle récursive **CA-ID-INC-05-007** Nouvelle méthode HTTP non classifiée sur un chemin connu | Refus 

**CA-ID-INC-05-008** Accès non autorisé à Actuator | Refus 

**CA-ID-INC-05-009** Nouvelle route non déclarée dans le catalogue | Quality Gate en échec 

**CA-ID-INC-05-010** Endpoint protégé appelé sans permission métier | Refus 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **17 — Authentification et résilience interservices** 

LOT-ID-06 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-06-001** Introduire une authentification technique dédiée aux appels interservices. | EXTEND **ASP-ID-INC-06-002** Séparer les clients d'administration Keycloak des clients interservices. | FIX **ASP-ID-INC-06-003** Transmettre une preuve utilisateur vérifiable lorsque nécessaire. | EXTEND **ASP-ID-INC-06-004** Appliquer des permissions interservices granulaires. | EXTEND **ASP-ID-INC-06-005** Étudier Token Exchange pour les délégations applicables. | INVESTIGATE **ASP-ID-INC-06-006** Mutualiser la configuration des clients REST. | EXTEND **ASP-ID-INC-06-007** Harmoniser les timeouts et budgets temporels. | FIX 

**ASP-ID-INC-06-008** Introduire une politique de retry contrôlée. | EXTEND **ASP-ID-INC-06-009** Introduire un circuit breaker pour les dépendances critiques. | BUILD **ASP-ID-INC-06-010** Introduire des mécanismes d'isolation des appels concurrents. | BUILD 

**ASP-ID-INC-06-011** Standardiser la corrélation et la propagation des traces. | EXTEND 

**ASP-ID-INC-06-012** Automatiser les tests contractuels et de résilience interservices. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-06-001** Chaque microservice doit disposer d'une identité technique dédiée. 

**RG-ID-INC-06-002** Les jetons techniques doivent être émis par Keycloak. 

**RG-ID-INC-06-003** Les jetons techniques doivent respecter l'audience du destinataire. 

**RG-ID-INC-06-004** Les permissions techniques doivent respecter le moindre privilège. 

**RG-ID-INC-06-005** L'identité de l'acteur doit être distinguée de celle du service appelant. 

**RG-ID-INC-06-006** Une preuve utilisateur doit être vérifiable par le destinataire. 

**RG-ID-INC-06-007** Les jetons techniques peuvent être conservés temporairement en mémoire jusqu'à leur expiration sécurisée. 

**RG-ID-INC-06-008** Les jetons bruts ne doivent pas être journalisés. 

**RG-ID-INC-06-009** Chaque appel distant doit respecter un budget temporel maximal. 

**RG-ID-INC-06-010** Les retries doivent être limités aux situations compatibles. 

**RG-ID-INC-06-011** Aucun circuit breaker ne doit introduire un fallback permissif. 

**RG-ID-INC-06-012** Les échanges interservices doivent être corrélables. 

### **Critères d’acceptation** 

**CA-ID-INC-06-001** Client technique autorisé | Appel accepté 

**CA-ID-INC-06-002** Client technique non autorisé | Refus 

**CA-ID-INC-06-003** Audience technique incorrecte | Refus **CA-ID-INC-06-004** Permission technique absente | Refus **CA-ID-INC-06-005** Preuve utilisateur falsifiée | Refus 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-06-006** Preuve utilisateur obligatoire absente | Refus 

**CA-ID-INC-06-007** Timeout transitoire compatible avec retry | Nouvelle tentative contrôlée 

**CA-ID-INC-06-008** Décision DENY | Aucun retry 

**CA-ID-INC-06-009** Défaillances répétées de la dépendance | Ouverture du circuit selon configuration 

**CA-ID-INC-06-010** Circuit ouvert | HTTP 503 pour les accès protégés concernés 

**CA-ID-INC-06-011** Saturation des appels concurrents | Isolation et rejet contrôlé 

**CA-ID-INC-06-012** Requête traversant plusieurs services | Corrélation préservée 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **18 — Provisionnement des identités** 

LOT-ID-07 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-07-001** Préserver l'identifiant UUID ASPEN comme identifiant métier stable. | VERIFY 

**ASP-ID-INC-07-002** Formaliser l'association unique entre l'identité ASPEN et l'identité Keycloak. | EXTEND 

**ASP-ID-INC-07-003** Introduire un username indépendant de l'adresse électronique. | BUILD 

**ASP-ID-INC-07-004** Générer automatiquement un username initial disponible. | BUILD 

**ASP-ID-INC-07-005** Permettre la personnalisation initiale du username. | BUILD 

**ASP-ID-INC-07-006** Gérer les usernames réservés et les collisions. | BUILD 

**ASP-ID-INC-07-007** Renforcer le provisionnement minimal des utilisateurs. | EXTEND 

**ASP-ID-INC-07-008** Rendre le provisionnement idempotent. | EXTEND 

**ASP-ID-INC-07-009** Suivre les états intermédiaires du provisionnement. | EXTEND 

**ASP-ID-INC-07-010** Gérer les échecs partiels de création entre Identity et Keycloak. | EXTEND 

**ASP-ID-INC-07-011** Mettre en œuvre le parcours combiné de vérification email et d'initialisation du mot de passe. | EXTEND 

**ASP-ID-INC-07-012** Appliquer une durée de validité de 12 heures au parcours d'activation concerné. | EXTEND 

**ASP-ID-INC-07-013** Permettre le renvoi sécurisé d'une invitation ou d'un lien d'activation. | BUILD 

**ASP-ID-INC-07-014** Renforcer les conditions d'activation métier du compte. | EXTEND 

**ASP-ID-INC-07-015** Traiter les invitations destinées aux utilisateurs déjà existants sans créer de doublon. | EXTEND 

**ASP-ID-INC-07-016** Sécuriser l'attribution initiale du type de compte et des privilèges. | FIX 

### **Règles de gestion** 

**RG-ID-INC-07-001** L'UUID ASPEN doit rester stable durant tout le cycle de vie. 

**RG-ID-INC-07-002** Une identité Keycloak ne doit pas être associée à plusieurs identités ASPEN dans un même contexte. 

**RG-ID-INC-07-003** Le username doit être indépendant de l'email. 

**RG-ID-INC-07-004** Un username réservé doit être refusé. 

**RG-ID-INC-07-005** Les collisions concurrentes doivent être traitées sans doublon. 

**RG-ID-INC-07-006** Une demande répétée ne doit pas créer plusieurs comptes. 

**RG-ID-INC-07-007** Le provisionnement ne doit être confirmé qu'après confirmation de Keycloak. 

**RG-ID-INC-07-008** Identity Service ne doit pas générer ni stocker les mots de passe utilisateur. 

**RG-ID-INC-07-009** Le lien d'activation concerné doit expirer après 12 heures. 

**RG-ID-INC-07-010** Le renvoi d'un lien doit respecter les protections anti-abus. 

**RG-ID-INC-07-011** Une invitation destinée à un compte existant doit nécessiter une réauthentification avant son association. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-07-012** L'activation métier ne doit pas reposer uniquement sur l'existence d'un utilisateur Keycloak. 

**RG-ID-INC-07-013** Les privilèges administratifs ne doivent jamais résulter d'une valeur librement fournie par le demandeur. 

**RG-ID-INC-07-014** Toute création, activation ou anomalie de provisionnement doit être traçable. 

### **Critères d’acceptation** 

**CA-ID-INC-07-001** Création d'une identité avec UUID stable 

**CA-ID-INC-07-002** Génération d'un username valide 

**CA-ID-INC-07-003** Personnalisation initiale acceptée 

**CA-ID-INC-07-004** Username réservé refusé 

**CA-ID-INC-07-005** Collision concurrente correctement traitée 

**CA-ID-INC-07-006** Demande répétée sans création de doublon 

**CA-ID-INC-07-007** Indisponibilité Keycloak sans activation prématurée 

**CA-ID-INC-07-008** Reprise après un échec partiel 

**CA-ID-INC-07-009** Activation combinée email et mot de passe réussie 

**CA-ID-INC-07-010** Lien expiré refusé 

**CA-ID-INC-07-011** Renvoi sécurisé du lien 

**CA-ID-INC-07-012** Invitation d'un compte existant avec réauthentification 

**CA-ID-INC-07-013** Tentative d'attribution abusive de privilèges refusée 

**CA-ID-INC-07-014** Modification du username sans changement d'UUID 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **19 — Profil utilisateur et propriété des attributs** 

LOT-ID-08 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-08-001** Établir un catalogue versionné des attributs utilisateur. | BUILD 

**ASP-ID-INC-08-002** Définir une source d'autorité unique pour chaque attribut. | BUILD **ASP-ID-INC-08-003** Définir les règles de réplication sélective. | EXTEND **ASP-ID-INC-08-004** Harmoniser les validations Frontend, Identity, Keycloak et PostgreSQL. | EXTEND **ASP-ID-INC-08-005** Formaliser les permissions de consultation par attribut. | EXTEND **ASP-ID-INC-08-006** Formaliser les permissions de modification par attribut. | EXTEND **ASP-ID-INC-08-007** Distinguer visibilité et autorisation de modification. | VERIFY **ASP-ID-INC-08-008** Synchroniser les noms vers Keycloak lorsque nécessaire. | EXTEND **ASP-ID-INC-08-009** Renforcer la normalisation des coordonnées utilisateur. | EXTEND **ASP-ID-INC-08-010** Garantir la cohérence des coordonnées principales. | FIX **ASP-ID-INC-08-011** Distinguer les coordonnées vérifiées des coordonnées déclaratives. | EXTEND **ASP-ID-INC-08-012** Introduire les mécanismes nécessaires de contrôle de concurrence. | EXTEND **ASP-ID-INC-08-013** Rendre consultable l'état de synchronisation des attributs concernés. | BUILD **ASP-ID-INC-08-014** Préserver les modules Professional, Preferences et Storage. | VERIFY 

### **Règles de gestion** 

**RG-ID-INC-08-001** Chaque attribut doit posséder une source d'autorité unique. 

**RG-ID-INC-08-002** Les attributs répliqués ne doivent pas devenir des sources concurrentes. **RG-ID-INC-08-003** La modification d'un attribut doit respecter son propriétaire. **RG-ID-INC-08-004** La visibilité d'un attribut ne confère pas le droit de le modifier. **RG-ID-INC-08-005** Les validations doivent être cohérentes entre les couches. **RG-ID-INC-08-006** Les secrets d'authentification ne doivent jamais être répliqués. 

**RG-ID-INC-08-007** Les coordonnées vérifiées doivent être distinguées des coordonnées déclaratives. 

**RG-ID-INC-08-008** Une coordonnée principale doit respecter les contraintes d'unicité applicables. **RG-ID-INC-08-009** La modification concurrente ne doit pas provoquer d'écrasement silencieux. 

**RG-ID-INC-08-010** Les données professionnelles ne doivent pas être répliquées inutilement dans Keycloak. 

**RG-ID-INC-08-011** Les modifications sensibles doivent suivre les politiques de sécurité correspondantes. 

**RG-ID-INC-08-012** Les attributs synchronisés doivent disposer d'une traçabilité suffisante. 

### **Critères d’acceptation** 

**CA-ID-INC-08-001** Consultation du profil existant sans régression 

**CA-ID-INC-08-002** Modification autorisée d'un attribut métier 

**CA-ID-INC-08-003** Modification non autorisée refusée 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-08-004** Synchronisation des noms vers Keycloak 

**CA-ID-INC-08-005** Attribut non réplicable exclu des échanges 

**CA-ID-INC-08-006** Tentative de modification directe d'un attribut protégé refusée 

**CA-ID-INC-08-007** Numéro de téléphone invalide rejeté **CA-ID-INC-08-008** Conflit de coordonnées principales détecté **CA-ID-INC-08-009** Modification concurrente détectée 

**CA-ID-INC-08-010** État de synchronisation consultable 

**CA-ID-INC-08-011** Préférences et profil professionnel préservés 

**CA-ID-INC-08-012** Aucun secret présent dans les projections 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **20 — Synchronisation sortante et Outbox** 

LOT-ID-09 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-09-001** Évaluer la réutilisation d'account_operation comme support Outbox. | INVESTIGATE 

**ASP-ID-INC-09-002** Garantir l'atomicité entre la modification locale et l'intention de synchronisation. | EXTEND 

**ASP-ID-INC-09-003** Exécuter les appels distants après validation de la transaction locale. | FIX 

**ASP-ID-INC-09-004** Introduire une clé d'idempotence métier stable. | EXTEND 

**ASP-ID-INC-09-005** Définir le cycle de vie des opérations de synchronisation. | EXTEND 

**ASP-ID-INC-09-006** Mettre en œuvre un worker de traitement des opérations en attente. | EXTEND 

**ASP-ID-INC-09-007** Sécuriser le traitement concurrent par plusieurs instances. | EXTEND 

**ASP-ID-INC-09-008** Introduire des mécanismes de réservation et de récupération des opérations abandonnées. | EXTEND 

**ASP-ID-INC-09-009** Appliquer des reprises exponentielles avec jitter. | EXTEND 

**ASP-ID-INC-09-010** Distinguer les erreurs transitoires des erreurs définitives. | EXTEND 

**ASP-ID-INC-09-011** Traiter les résultats distants incertains. | EXTEND 

**ASP-ID-INC-09-012** Permettre la consultation administrative des opérations. | EXTEND 

**ASP-ID-INC-09-013** Permettre la reprise manuelle contrôlée. | EXTEND 

**ASP-ID-INC-09-014** Prévenir la propagation d'une version obsolète. | BUILD 

**ASP-ID-INC-09-015** Appliquer une politique de conservation et de minimisation des données. | EXTEND 

**ASP-ID-INC-09-016** Exposer les métriques et alertes de synchronisation. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-09-001** Une modification locale nécessitant une synchronisation doit persister son intention dans la même transaction. 

**RG-ID-INC-09-002** Aucun appel distant ne doit prolonger inutilement la transaction locale. 

**RG-ID-INC-09-003** Une opération doit disposer d'une clé d'idempotence stable. 

**RG-ID-INC-09-004** Une opération ne doit pas être exécutée simultanément par plusieurs workers légitimes. 

**RG-ID-INC-09-005** Un worker ayant perdu sa réservation ne doit pas confirmer le résultat d'une opération. 

**RG-ID-INC-09-006** Une opération abandonnée doit pouvoir être récupérée. 

**RG-ID-INC-09-007** Les erreurs transitoires doivent faire l'objet de reprises contrôlées. 

**RG-ID-INC-09-008** Les erreurs définitives ne doivent pas déclencher des reprises infinies. 

**RG-ID-INC-09-009** Un résultat distant incertain doit être vérifié avant répétition. 

**RG-ID-INC-09-010** Une version obsolète ne doit pas écraser une version plus récente. 

**RG-ID-INC-09-011** Une opération ne doit être terminée qu'après confirmation suffisante. 

**RG-ID-INC-09-012** Les reprises manuelles doivent être autorisées et auditées. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-09-013** Les payloads doivent être minimisés et protégés. 

**RG-ID-INC-09-014** Les opérations en échec doivent rester disponibles jusqu'à résolution ou traitement conforme. 

### **Critères d’acceptation** 

**CA-ID-INC-09-001** Modification et intention persistées atomiquement 

**CA-ID-INC-09-002** Rollback sans opération orpheline 

**CA-ID-INC-09-003** Indisponibilité Keycloak sans perte de l'intention 

**CA-ID-INC-09-004** Redémarrage sans perte des opérations 

**CA-ID-INC-09-005** Traitement concurrent sans duplication d'effet métier 

**CA-ID-INC-09-006** Récupération d'un lease expiré 

**CA-ID-INC-09-007** Reprise exponentielle conforme 

**CA-ID-INC-09-008** Arrêt des reprises après la limite 

**CA-ID-INC-09-009** Résultat distant incertain correctement traité 

**CA-ID-INC-09-010** Opération obsolète neutralisée 

**CA-ID-INC-09-011** Consultation administrative autorisée 

**CA-ID-INC-09-012** Reprise manuelle auditée 

**CA-ID-INC-09-013** Absence de secrets dans les payloads 

**CA-ID-INC-09-014** Métriques de backlog et d'échec disponibles 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **21 — Événements Keycloak et Inbox** 

LOT-ID-10 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-10-001** Établir le catalogue des événements Keycloak utiles à ASPEN. | BUILD 

**ASP-ID-INC-10-002** Définir un contrat événementiel versionné. | BUILD 

**ASP-ID-INC-10-003** Développer ou intégrer un Event Listener SPI compatible. | BUILD 

**ASP-ID-INC-10-004** Garantir que la publication ne précède pas la confirmation de la transaction source. | VERIFY 

**ASP-ID-INC-10-005** Éviter le blocage durable des parcours d'authentification par le listener. | VERIFY 

**ASP-ID-INC-10-006** Exposer une interface interne sécurisée de réception des événements. | BUILD 

**ASP-ID-INC-10-007** Persister les événements avant leur acquittement. | BUILD 

**ASP-ID-INC-10-008** Dédupliquer les événements reçus. | BUILD 

**ASP-ID-INC-10-009** Traiter les événements de manière asynchrone. | BUILD 

**ASP-ID-INC-10-010** Gérer les reprises et échecs du traitement Inbox. | BUILD 

**ASP-ID-INC-10-011** Étendre progressivement le polling Keycloak existant. | EXTEND 

**ASP-ID-INC-10-012** Persister les checkpoints du polling. | BUILD 

**ASP-ID-INC-10-013** Gérer les chevauchements de fenêtres et la pagination. | EXTEND 

**ASP-ID-INC-10-014** Traiter les événements reçus dans un ordre différent de leur production. | BUILD 

**ASP-ID-INC-10-015** Harmoniser la traçabilité et les métriques événementielles. | EXTEND 

**ASP-ID-INC-10-016** Permettre l'administration contrôlée des événements en échec. | BUILD 

### **Règles de gestion** 

**RG-ID-INC-10-001** Seules les identités techniques autorisées peuvent publier des événements. 

**RG-ID-INC-10-002** Chaque événement doit respecter un contrat versionné. 

**RG-ID-INC-10-003** Un événement ne doit être acquitté qu'après persistance durable. 

**RG-ID-INC-10-004** La livraison doit être conçue selon le modèle at-least-once. 

**RG-ID-INC-10-005** Le traitement doit être idempotent. 

**RG-ID-INC-10-006** Les doublons SPI et polling doivent être neutralisés. 

**RG-ID-INC-10-007** Aucun ordre global de livraison ne doit être supposé. 

**RG-ID-INC-10-008** Les événements obsolètes ne doivent pas écraser les données récentes. 

**RG-ID-INC-10-009** En l'absence de version fiable, la source d'autorité doit être consultée lorsque nécessaire. 

**RG-ID-INC-10-010** Le checkpoint ne doit progresser qu'après persistance des événements concernés. 

**RG-ID-INC-10-011** Le listener ne doit pas introduire de dépendance circulaire. 

**RG-ID-INC-10-012** Les événements ne doivent pas contenir de secrets d'authentification. 

**RG-ID-INC-10-013** Les événements en échec doivent être consultables et récupérables. 

**RG-ID-INC-10-014** Les événements ignorés doivent disposer d'un motif documenté. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

### **Critères d’acceptation** 

**CA-ID-INC-10-001** Événement valide reçu et persisté 

**CA-ID-INC-10-002** Client technique non autorisé refusé 

**CA-ID-INC-10-003** Contrat événementiel invalide rejeté 

**CA-ID-INC-10-004** Événement non acquitté en cas d'échec de persistance 

**CA-ID-INC-10-005** Doublon reçu sans duplication d'effet **CA-ID-INC-10-006** Doublon SPI et polling neutralisé 

**CA-ID-INC-10-007** Redémarrage sans perte des événements persistés 

**CA-ID-INC-10-008** Événement obsolète correctement traité 

**CA-ID-INC-10-009** Polling de secours opérationnel 

**CA-ID-INC-10-010** Pagination sans perte démontrée sur les scénarios retenus 

**CA-ID-INC-10-011** Checkpoint conservé après redémarrage **CA-ID-INC-10-012** Événement en échec repris 

**CA-ID-INC-10-013** Indisponibilité Identity sans blocage durable de l'authentification Keycloak 

**CA-ID-INC-10-014** Absence de secrets dans les événements 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **22 — Réconciliation et résolution des conflits** 

LOT-ID-11 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-11-001** Introduire un moteur de réconciliation incrémentale. | BUILD 

**ASP-ID-INC-11-002** Introduire une réconciliation complète planifiée. | BUILD **ASP-ID-INC-11-003** Permettre une réconciliation ciblée par identité. | BUILD **ASP-ID-INC-11-004** Comparer les attributs selon leur source d'autorité. | BUILD **ASP-ID-INC-11-005** Classifier les divergences selon leur criticité. | BUILD **ASP-ID-INC-11-006** Définir les politiques de résolution par attribut. | BUILD **ASP-ID-INC-11-007** Corriger automatiquement les divergences autorisées. | BUILD **ASP-ID-INC-11-008** Soumettre les conflits sensibles à une validation humaine. | BUILD **ASP-ID-INC-11-009** Escalader les conflits de sécurité vers Security Service. | BUILD **ASP-ID-INC-11-010** Bloquer les corrections automatiques dangereuses. | BUILD **ASP-ID-INC-11-011** Persister l'historique des exécutions. | BUILD **ASP-ID-INC-11-012** Persister les conflits détectés. | BUILD **ASP-ID-INC-11-013** Exposer les interfaces administratives de résolution. | BUILD 

**ASP-ID-INC-11-014** Garantir la traçabilité et la supervision des corrections. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-11-001** La réconciliation doit respecter la source d'autorité. 

**RG-ID-INC-11-002** Toute divergence doit être classifiée. **RG-ID-INC-11-003** Une correction automatique doit être explicitement autorisée. **RG-ID-INC-11-004** Les conflits critiques ne doivent pas être corrigés aveuglément. **RG-ID-INC-11-005** Les données doivent être relues avant une correction sensible. **RG-ID-INC-11-006** Une résolution obsolète doit être rejetée. **RG-ID-INC-11-007** Les conflits de sécurité doivent être escaladés selon la politique applicable. **RG-ID-INC-11-008** Les actions manuelles doivent être autorisées et justifiées. **RG-ID-INC-11-009** Une résolution ne doit pas réactiver implicitement un compte bloqué. **RG-ID-INC-11-010** Les conflits identiques ouverts doivent être dédupliqués. **RG-ID-INC-11-011** Les traitements doivent respecter les limites de charge des systèmes. 

**RG-ID-INC-11-012** Toute résolution doit être vérifiable et auditée. 

### **Critères d’acceptation** 

**CA-ID-INC-11-001** Divergence détectée lors d'une réconciliation 

**CA-ID-INC-11-002** Correction automatique d'un attribut autorisé **CA-ID-INC-11-003** Conflit sensible soumis à validation **CA-ID-INC-11-004** Conflit critique bloqué 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-11-005** Escalade vers Security Service 

**CA-ID-INC-11-006** Détection d'une correction devenue obsolète **CA-ID-INC-11-007** Déduplication des conflits ouverts **CA-ID-INC-11-008** Réconciliation ciblée réussie **CA-ID-INC-11-009** Exécution planifiée traçable **CA-ID-INC-11-010** Résolution administrative auditée 

**CA-ID-INC-11-011** Indisponibilité distante sans corruption des données 

**CA-ID-INC-11-012** Aucun rétablissement implicite d'un accès bloqué 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **23 — Sessions et révocations** 

LOT-ID-12 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-12-001** Préserver les capacités existantes du module Session. | VERIFY 

**ASP-ID-INC-12-002** Harmoniser l'identification des sessions Keycloak et ASPEN. | EXTEND 

**ASP-ID-INC-12-003** Renforcer la synchronisation des états de session. | EXTEND 

**ASP-ID-INC-12-004** Intégrer progressivement les événements Keycloak au module Session. | EXTEND 

**ASP-ID-INC-12-005** Distinguer session active, expirée, terminée et révoquée. | EXTEND 

**ASP-ID-INC-12-006** Préserver la consultation des sessions et de leur historique. | VERIFY 

**ASP-ID-INC-12-007** Renforcer la révocation d'une session individuelle. | EXTEND 

**ASP-ID-INC-12-008** Renforcer la révocation des autres sessions. | EXTEND 

**ASP-ID-INC-12-009** Prendre en charge la révocation globale autorisée. | EXTEND 

**ASP-ID-INC-12-010** Appliquer une restriction durable Security avant les révocations ASPEN concernées. | FIX 

**ASP-ID-INC-12-011** Traiter les révocations initiées directement dans Keycloak. | EXTEND 

**ASP-ID-INC-12-012** Définir les garanties de fraîcheur des informations de session et de révocation. | BUILD 

**ASP-ID-INC-12-013** Gérer les échecs partiels de révocation. | EXTEND 

**ASP-ID-INC-12-014** Harmoniser les permissions de consultation et de révocation. | EXTEND 

**ASP-ID-INC-12-015** Appliquer une politique configurable de conservation de l'historique. | EXTEND 

**ASP-ID-INC-12-016** Exposer les métriques de propagation et de cohérence des sessions. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-12-001** Keycloak doit rester propriétaire des sessions d'authentification. 

**RG-ID-INC-12-002** Les sessions ASPEN doivent être associées à des références Keycloak vérifiables. 

**RG-ID-INC-12-003** Une projection locale active ne constitue pas une preuve suffisante d'accès. 

**RG-ID-INC-12-004** Une révocation initiée depuis ASPEN doit respecter la politique Security First applicable. 

**RG-ID-INC-12-005** Une restriction confirmée ne doit pas être levée automatiquement après un échec Keycloak. 

**RG-ID-INC-12-006** Une révocation doit être idempotente. 

**RG-ID-INC-12-007** Les révocations natives Keycloak doivent être prises en compte selon les garanties validées. 

**RG-ID-INC-12-008** Un jeton révoqué doit être refusé même si sa signature reste valide. 

**RG-ID-INC-12-009** Les requêtes déjà en cours ne doivent pas être considérées comme automatiquement interrompues. 

**RG-ID-INC-12-010** Les opérations critiques doivent effectuer les vérifications supplémentaires nécessaires. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **RG-ID-INC-12-011** Un utilisateur ne doit consulter que les sessions autorisées. 

**RG-ID-INC-12-012** Les révocations administratives doivent être justifiées et auditées. 

**RG-ID-INC-12-013** Les adresses IP et métadonnées de session doivent respecter la politique de conservation. 

**RG-ID-INC-12-014** Aucun jeton utilisateur brut ne doit être conservé dans l'historique. 

### **Critères d’acceptation** 

**CA-ID-INC-12-001** Consultation des sessions existantes sans régression 

**CA-ID-INC-12-002** Identification correcte de la session courante 

**CA-ID-INC-12-003** Synchronisation d'une nouvelle session 

**CA-ID-INC-12-004** Prise en compte d'une session expirée **CA-ID-INC-12-005** Révocation d'une session individuelle **CA-ID-INC-12-006** Révocation des autres sessions **CA-ID-INC-12-007** Révocation globale autorisée 

**CA-ID-INC-12-008** Restriction durable avant révocation Keycloak 

**CA-ID-INC-12-009** Échec Keycloak sans levée de restriction **CA-ID-INC-12-010** Refus d'un JWT révoqué encore cryptographiquement valide **CA-ID-INC-12-011** Prise en compte d'une révocation native Keycloak 

**CA-ID-INC-12-012** Refus permissif impossible lorsque les données indispensables sont obsolètes 

**CA-ID-INC-12-013** Consultation non autorisée refusée 

**CA-ID-INC-12-014** Conservation et purge conformes 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **24 — Opérations sensibles, réauthentification et Step-Up** 

LOT-ID-13 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-13-001** Établir un catalogue versionné des opérations sensibles. | BUILD 

**ASP-ID-INC-13-002** Classifier les opérations selon leur criticité. | BUILD 

**ASP-ID-INC-13-003** Enrichir le contrat de décision Security pour prendre en charge les challenges. | EXTEND 

**ASP-ID-INC-13-004** Exploiter les informations d'assurance et de fraîcheur de l'authentification. | EXTEND 

**ASP-ID-INC-13-005** Prendre en charge la réauthentification native Keycloak. | BUILD **ASP-ID-INC-13-006** Prendre en charge les parcours Step-Up. | BUILD **ASP-ID-INC-13-007** Associer les preuves critiques à l'opération concernée. | BUILD 

**ASP-ID-INC-13-008** Prévenir la réutilisation frauduleuse des preuves d'autorisation. | BUILD 

**ASP-ID-INC-13-009** Réévaluer l'autorisation après un challenge réussi. | BUILD 

**ASP-ID-INC-13-010** Corriger le remplacement prématuré de l'adresse électronique. | FIX 

**ASP-ID-INC-13-011** Découpler le changement d'email du changement de username. | FIX **ASP-ID-INC-13-012** Vérifier la nouvelle adresse avant son remplacement définitif. | EXTEND **ASP-ID-INC-13-013** Garantir l'idempotence des demandes de modification sensible. | FIX **ASP-ID-INC-13-014** Gérer l'expiration et l'annulation des demandes. | EXTEND 

**ASP-ID-INC-13-015** Notifier l'utilisateur lors d'une modification sensible. | EXTEND 

**ASP-ID-INC-13-016** Réévaluer les sessions après une modification sensible. | EXTEND 

**ASP-ID-INC-13-017** Encadrer les opérations sensibles effectuées par les administrateurs. | EXTEND 

**ASP-ID-INC-13-018** Prévenir les contournements via les interfaces natives Keycloak. | BUILD 

**ASP-ID-INC-13-019** Gérer les échecs partiels des opérations sensibles. | EXTEND 

**ASP-ID-INC-13-020** Auditer les challenges, décisions et résultats des opérations sensibles. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-13-001** Toute opération sensible doit être classifiée. 

**RG-ID-INC-13-002** Une opération non classifiée ne doit pas bénéficier d'une politique permissive implicite. 

**RG-ID-INC-13-003** Security Service doit déterminer les exigences de protection applicables. 

**RG-ID-INC-13-004** Keycloak doit exécuter les mécanismes d'authentification. 

**RG-ID-INC-13-005** Identity Service ne doit pas vérifier directement les mots de passe ou OTP. 

**RG-ID-INC-13-006** Un jeton valide ne constitue pas une preuve suffisante pour toute opération sensible. 

**RG-ID-INC-13-007** La fraîcheur doit être déterminée à partir d'informations fiables. 

**RG-ID-INC-13-008** Une opération MEDIUM doit respecter la fraîcheur maximale de 30 minutes. 

**RG-ID-INC-13-009** Une opération HIGH doit respecter la fraîcheur maximale de 5 minutes. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-13-010** Une opération CRITICAL doit respecter la fraîcheur maximale de 2 minutes et les exigences renforcées. 

**RG-ID-INC-13-011** Une preuve critique doit être liée à son opération. 

**RG-ID-INC-13-012** Une preuve consommée ne doit pas être réutilisable. 

**RG-ID-INC-13-013** Un challenge réussi doit être suivi d'une nouvelle évaluation. 

**RG-ID-INC-13-014** L'ancien email doit rester valide jusqu'à la confirmation du nouveau. 

**RG-ID-INC-13-015** Un changement d'email ne doit pas modifier automatiquement le username. 

**RG-ID-INC-13-016** L'unicité du nouvel email doit être vérifiée avant confirmation. 

**RG-ID-INC-13-017** L'acteur administratif doit être distingué de l'identité cible. 

**RG-ID-INC-13-018** Les interfaces natives ne doivent pas permettre de contourner les politiques obligatoires. 

**RG-ID-INC-13-019** Les échecs partiels doivent être récupérables sans affaiblissement de la sécurité. 

**RG-ID-INC-13-020** Les opérations sensibles doivent être auditées sans stockage de secrets. 

### **Critères d’acceptation** 

**CA-ID-INC-13-001** Classification correcte d'une opération 

**CA-ID-INC-13-002** Opération non classifiée refusée 

**CA-ID-INC-13-003** Opération standard autorisée 

**CA-ID-INC-13-004** Authentification trop ancienne détectée 

**CA-ID-INC-13-005** Réauthentification native réussie 

**CA-ID-INC-13-006** Step-Up obligatoire correctement déclenché 

**CA-ID-INC-13-007** Niveau d'assurance insuffisant refusé **CA-ID-INC-13-008** Preuve destinée à une autre opération refusée 

**CA-ID-INC-13-009** Réutilisation d'une preuve refusée 

**CA-ID-INC-13-010** Réévaluation après challenge réussie 

**CA-ID-INC-13-011** Ancien email préservé avant confirmation **CA-ID-INC-13-012** Nouvel email non vérifié refusé **CA-ID-INC-13-013** Collision d'email concurrente traitée **CA-ID-INC-13-014** Username préservé après changement d'email **CA-ID-INC-13-015** Demande répétée traitée sans duplication 

**CA-ID-INC-13-016** Demande expirée refusée **CA-ID-INC-13-017** Notification de sécurité envoyée **CA-ID-INC-13-018** Sessions réévaluées selon la politique **CA-ID-INC-13-019** Contournement par interface native empêché **CA-ID-INC-13-020** Opération administrative correctement auditée 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **25 — Récupération des comptes** 

LOT-ID-14 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-14-001** Privilégier la réinitialisation native du mot de passe Keycloak. | EXTEND 

**ASP-ID-INC-14-002** Appliquer une validité de 15 minutes aux liens de réinitialisation. | EXTEND 

**ASP-ID-INC-14-003** Prévenir l'énumération des comptes. | BUILD 

**ASP-ID-INC-14-004** Limiter les demandes abusives de récupération. | BUILD 

**ASP-ID-INC-14-005** Préserver les facteurs MFA lors d'une réinitialisation standard. | VERIFY 

**ASP-ID-INC-14-006** Prendre en charge les moyens alternatifs préenregistrés. | BUILD 

**ASP-ID-INC-14-007** Introduire un processus de récupération assistée. | BUILD 

**ASP-ID-INC-14-008** Introduire un processus de récupération critique. | BUILD 

**ASP-ID-INC-14-009** Classifier les demandes selon leur niveau de récupération. | BUILD 

**ASP-ID-INC-14-010** Persister les demandes exceptionnelles. | BUILD 

**ASP-ID-INC-14-011** Appliquer une validité de 72 heures aux demandes exceptionnelles. | BUILD 

**ASP-ID-INC-14-012** Gérer les preuves de possession et d'identité autorisées. | BUILD 

**ASP-ID-INC-14-013** Introduire une double approbation indépendante pour les récupérations critiques. | BUILD 

**ASP-ID-INC-14-014** Distinguer les acteurs de revue, d'approbation et d'exécution. | BUILD 

**ASP-ID-INC-14-015** Introduire un contexte temporaire restreint de récupération. | BUILD 

**ASP-ID-INC-14-016** Confier les modifications d'identifiants à Keycloak. | EXTEND 

**ASP-ID-INC-14-017** Révoquer les sessions concernées après récupération selon la politique. | EXTEND 

**ASP-ID-INC-14-018** Appliquer une protection post-récupération critique de 24 heures. | BUILD 

**ASP-ID-INC-14-019** Notifier les utilisateurs des opérations de récupération. | BUILD 

**ASP-ID-INC-14-020** Gérer les échecs partiels et reprises du processus. | BUILD 

**ASP-ID-INC-14-021** Exposer les interfaces administratives de traitement. | BUILD 

**ASP-ID-INC-14-022** Auditer et appliquer les politiques de conservation des données de récupération. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-14-001** Les mécanismes natifs doivent être privilégiés. 

**RG-ID-INC-14-002** Les réponses publiques ne doivent pas révéler l'existence d'un compte. 

**RG-ID-INC-14-003** Les liens de réinitialisation doivent expirer après 15 minutes. 

**RG-ID-INC-14-004** Les demandes exceptionnelles doivent expirer après 72 heures. 

**RG-ID-INC-14-005** Les demandes répétées doivent être limitées. 

**RG-ID-INC-14-006** Une récupération standard ne doit pas désactiver automatiquement le MFA. 

**RG-ID-INC-14-007** Un moyen alternatif doit avoir été préalablement enregistré et validé. 

**RG-ID-INC-14-008** Une récupération doit être classifiée selon son niveau. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-14-009** Une récupération critique doit nécessiter une double approbation. 

**RG-ID-INC-14-010** Les approbateurs doivent être distincts. **RG-ID-INC-14-011** Les approbations doivent être liées à une version précise de la demande. **RG-ID-INC-14-012** Une demande expirée ne doit pas être exécutée. **RG-ID-INC-14-013** Un UUID de demande ne doit pas constituer une preuve d'accès. 

**RG-ID-INC-14-014** Le contexte de récupération doit être temporaire et restreint. **RG-ID-INC-14-015** Identity Service ne doit pas définir directement les secrets d'authentification. **RG-ID-INC-14-016** Une récupération ne doit être terminée qu'après confirmation de Keycloak. **RG-ID-INC-14-017** Les sessions doivent être traitées selon la politique de révocation applicable. **RG-ID-INC-14-018** La protection post-récupération critique doit durer 24 heures. **RG-ID-INC-14-019** Une récupération ne doit pas rétablir automatiquement des privilèges révoqués. 

**RG-ID-INC-14-020** Les preuves doivent être minimisées et protégées. 

**RG-ID-INC-14-021** Les opérations administratives doivent être justifiées et auditées. 

**RG-ID-INC-14-022** Les secrets et jetons bruts ne doivent pas être conservés dans l'historique. 

### **Critères d’acceptation** 

**CA-ID-INC-14-001** Réinitialisation native réussie 

**CA-ID-INC-14-002** Lien expiré refusé 

**CA-ID-INC-14-003** Réutilisation d'un lien consommé refusée 

**CA-ID-INC-14-004** Énumération des comptes empêchée 

**CA-ID-INC-14-005** Demandes abusives limitées 

**CA-ID-INC-14-006** Facteurs MFA préservés après réinitialisation **CA-ID-INC-14-007** Moyen alternatif préenregistré accepté **CA-ID-INC-14-008** Moyen alternatif non enregistré refusé **CA-ID-INC-14-009** Demande exceptionnelle persistée **CA-ID-INC-14-010** Demande expirée après 72 heures refusée **CA-ID-INC-14-011** Récupération assistée correctement revue **CA-ID-INC-14-012** Récupération critique avec deux approbateurs **CA-ID-INC-14-013** Double approbation par le même acteur refusée **CA-ID-INC-14-014** Approbation obsolète invalidée **CA-ID-INC-14-015** Accès avec simple UUID refusé 

**CA-ID-INC-14-016** Contexte de récupération limité aux opérations autorisées **CA-ID-INC-14-017** Échec Keycloak sans confirmation prématurée **CA-ID-INC-14-018** Sessions révoquées conformément à la politique **CA-ID-INC-14-019** Protection post-récupération appliquée **CA-ID-INC-14-020** Fin contrôlée de la protection après 24 heures **CA-ID-INC-14-021** Notification de récupération disponible Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**CA-ID-INC-14-022** Historique exempt de secrets 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **26 — Authentification multifacteur** 

LOT-ID-15 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-15-001** Établir un catalogue versionné des facteurs MFA autorisés. | BUILD 

**ASP-ID-INC-15-002** Intégrer le facteur TOTP natif Keycloak. | BUILD **ASP-ID-INC-15-003** Prendre en charge les codes de récupération natifs compatibles. | BUILD **ASP-ID-INC-15-004** Préparer la prise en charge de WebAuthn. | BUILD **ASP-ID-INC-15-005** Préparer la prise en charge des passkeys compatibles. | BUILD 

**ASP-ID-INC-15-006** Permettre l'association de plusieurs facteurs autorisés. | BUILD 

**ASP-ID-INC-15-007** Permettre la consultation des facteurs enregistrés. | BUILD 

**ASP-ID-INC-15-008** Permettre la personnalisation du libellé métier d'un facteur. | BUILD 

**ASP-ID-INC-15-009** Permettre la sélection d'un facteur préféré lorsque compatible. | BUILD 

**ASP-ID-INC-15-010** Imposer le MFA aux utilisateurs privilégiés. | BUILD 

**ASP-ID-INC-15-011** Appliquer des exigences contextuelles de MFA. | BUILD 

**ASP-ID-INC-15-012** Restreindre les accès privilégiés tant que l'enrôlement requis est incomplet. | BUILD 

**ASP-ID-INC-15-013** Sécuriser le parcours d'enrôlement. | BUILD 

**ASP-ID-INC-15-014** Confirmer l'activation après validation Keycloak. | BUILD 

**ASP-ID-INC-15-015** Synchroniser les métadonnées des facteurs. | BUILD 

**ASP-ID-INC-15-016** Sécuriser la suppression d'un facteur. | BUILD 

**ASP-ID-INC-15-017** Empêcher la suppression du dernier facteur obligatoire sans alternative conforme. | BUILD 

**ASP-ID-INC-15-018** Gérer les facteurs compromis. | BUILD 

**ASP-ID-INC-15-019** Sécuriser la régénération des codes de récupération. | BUILD 

**ASP-ID-INC-15-020** Intégrer les événements MFA à l'Inbox et à la réconciliation. | EXTEND 

**ASP-ID-INC-15-021** Exposer les interfaces administratives autorisées. | BUILD 

**ASP-ID-INC-15-022** Prévenir les contournements par les interfaces natives. | BUILD 

**ASP-ID-INC-15-023** Notifier les modifications des facteurs. | BUILD 

**ASP-ID-INC-15-024** Auditer les opérations MFA sans conserver les secrets. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-15-001** Keycloak doit rester responsable de la validation des facteurs. 

**RG-ID-INC-15-002** Identity Service ne doit pas stocker les secrets MFA. **RG-ID-INC-15-003** Seuls les facteurs autorisés doivent être proposés. **RG-ID-INC-15-004** Le MFA doit être obligatoire pour les utilisateurs privilégiés. **RG-ID-INC-15-005** La politique la plus restrictive applicable doit être respectée. **RG-ID-INC-15-006** Une identité technique doit suivre une politique distincte. 

**RG-ID-INC-15-007** Un accès privilégié doit être restreint si le MFA obligatoire est absent. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-15-008** L'enrôlement doit être soumis à une évaluation Security. 

**RG-ID-INC-15-009** Un facteur ne doit être déclaré actif qu'après confirmation Keycloak. 

**RG-ID-INC-15-010** Plusieurs facteurs doivent être supportés lorsque compatibles. **RG-ID-INC-15-011** Le facteur préféré ne doit pas contourner les politiques d'assurance. **RG-ID-INC-15-012** La suppression d'un facteur doit être traitée comme critique. **RG-ID-INC-15-013** Le dernier facteur obligatoire ne doit pas être supprimé sans alternative conforme, hors procédure de compromission. 

**RG-ID-INC-15-014** Un facteur compromis doit pouvoir être révoqué rapidement. **RG-ID-INC-15-015** La révocation doit entraîner les restrictions nécessaires. **RG-ID-INC-15-016** Les codes de récupération doivent être à usage unique. **RG-ID-INC-15-017** La régénération doit invalider les anciens codes. 

**RG-ID-INC-15-018** Les codes ne doivent pas apparaître dans les journaux. **RG-ID-INC-15-019** Les métadonnées locales ne constituent pas une preuve d'authentification. **RG-ID-INC-15-020** Une connexion Google ne doit pas être automatiquement assimilée à un MFA ASPEN. **RG-ID-INC-15-021** Les modifications natives doivent être synchronisées. **RG-ID-INC-15-022** Les interfaces natives ne doivent pas contourner les protections obligatoires. **RG-ID-INC-15-023** Les modifications MFA doivent être notifiées. 

**RG-ID-INC-15-024** Les opérations MFA doivent être auditées. 

### **Critères d’acceptation** 

**CA-ID-INC-15-001** Enrôlement TOTP réussi 

**CA-ID-INC-15-002** Code TOTP incorrect refusé 

**CA-ID-INC-15-003** Code expiré refusé **CA-ID-INC-15-004** Réutilisation interdite selon la politique **CA-ID-INC-15-005** Aucun secret transmis à Identity **CA-ID-INC-15-006** MFA facultatif pour un utilisateur standard **CA-ID-INC-15-007** MFA obligatoire pour un Owner **CA-ID-INC-15-008** Accès privilégié restreint avant enrôlement **CA-ID-INC-15-009** Politique contextuelle correctement appliquée **CA-ID-INC-15-010** Plusieurs facteurs compatibles associés **CA-ID-INC-15-011** Libellé métier modifiable **CA-ID-INC-15-012** Préférence sans diminution du niveau d'assurance **CA-ID-INC-15-013** Suppression après challenge critique **CA-ID-INC-15-014** Suppression non autorisée du dernier facteur refusée **CA-ID-INC-15-015** Facteur compromis révoqué **CA-ID-INC-15-016** Compte restreint après perte du dernier facteur **CA-ID-INC-15-017** Code de récupération consommé une seule fois 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-15-018** Anciens codes invalidés après régénération 

**CA-ID-INC-15-019** Événement MFA correctement synchronisé **CA-ID-INC-15-020** Divergence MFA détectée par réconciliation **CA-ID-INC-15-021** Contournement natif empêché 

**CA-ID-INC-15-022** Enrôlement WebAuthn compatible en phase avancée 

**CA-ID-INC-15-023** Passkey compatible en phase avancée 

**CA-ID-INC-15-024** Audit et notification sans secret 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **27 — Fédération d'identités** 

LOT-ID-16 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-16-001** Utiliser Keycloak comme Identity Broker. | BUILD 

**ASP-ID-INC-16-002** Intégrer Google comme premier fournisseur externe. | BUILD **ASP-ID-INC-16-003** Établir un catalogue versionné des fournisseurs autorisés. | BUILD **ASP-ID-INC-16-004** Prendre en charge la création autorisée d'un compte via Google. | BUILD **ASP-ID-INC-16-005** Prendre en charge l'association à un compte ASPEN existant. | BUILD **ASP-ID-INC-16-006** Sécuriser le First Broker Login Flow. | BUILD **ASP-ID-INC-16-007** Identifier les identités externes par une référence stable. | BUILD **ASP-ID-INC-16-008** Prévenir les doublons lors du premier accès fédéré. | BUILD **ASP-ID-INC-16-009** Interdire l'association automatique fondée uniquement sur l'email. | BUILD **ASP-ID-INC-16-010** Vérifier la possession du compte existant avant association. | BUILD **ASP-ID-INC-16-011** Permettre l'association de plusieurs identités fédérées compatibles. | BUILD **ASP-ID-INC-16-012** Permettre la consultation des identités associées. | BUILD **ASP-ID-INC-16-013** Sécuriser l'association d'une nouvelle identité externe. | BUILD **ASP-ID-INC-16-014** Sécuriser la dissociation d'une identité externe. | BUILD **ASP-ID-INC-16-015** Préserver au moins un moyen de connexion utilisable. | BUILD **ASP-ID-INC-16-016** Appliquer une synchronisation sélective des attributs externes. | BUILD **ASP-ID-INC-16-017** Empêcher l'attribution automatique de privilèges externes. | BUILD **ASP-ID-INC-16-018** Exclure les jetons externes du stockage Identity. | VERIFY **ASP-ID-INC-16-019** Intégrer les événements de fédération à l'Inbox. | EXTEND **ASP-ID-INC-16-020** Gérer les identités externes compromises. | BUILD **ASP-ID-INC-16-021** Exposer les interfaces administratives autorisées. | BUILD 

**ASP-ID-INC-16-022** Auditer et notifier les associations et dissociations. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-16-001** Keycloak doit rester le fournisseur de jetons ASPEN. **RG-ID-INC-16-002** La fédération doit utiliser le mécanisme Identity Brokering. **RG-ID-INC-16-003** Seuls les fournisseurs autorisés doivent être utilisables. **RG-ID-INC-16-004** Une identité ASPEN doit conserver un UUID unique. **RG-ID-INC-16-005** Une identité externe doit être identifiée par une référence stable. **RG-ID-INC-16-006** Une correspondance d'email seule ne doit pas autoriser une association. **RG-ID-INC-16-007** La possession du compte existant doit être vérifiée. **RG-ID-INC-16-008** La création fédérée doit respecter la politique d'inscription. **RG-ID-INC-16-009** Une invitation doit respecter les règles d'association existantes. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-16-010** Une connexion fédérée ne doit pas lever une suspension. 

**RG-ID-INC-16-011** L'association doit respecter la politique HIGH. **RG-ID-INC-16-012** La dissociation doit respecter la politique CRITICAL. **RG-ID-INC-16-013** Un moyen de connexion utilisable doit subsister après dissociation ordinaire. **RG-ID-INC-16-014** Plusieurs identités externes doivent être supportées lorsque compatibles. **RG-ID-INC-16-015** Les attributs externes doivent respecter les règles de propriété. **RG-ID-INC-16-016** Aucun rôle externe ne doit conférer automatiquement un privilège ASPEN. **RG-ID-INC-16-017** Les jetons externes ne doivent pas être stockés dans Identity. **RG-ID-INC-16-018** Les événements de fédération doivent être synchronisés. **RG-ID-INC-16-019** Les identités compromises doivent faire l'objet d'un traitement Security. **RG-ID-INC-16-020** Aucune fusion automatique de comptes ne doit être effectuée. **RG-ID-INC-16-021** Les interfaces natives ne doivent pas contourner les règles d'association. **RG-ID-INC-16-022** Les associations et dissociations doivent être auditées et notifiées. 

### **Critères d’acceptation** 

**CA-ID-INC-16-001** Connexion Google via Keycloak réussie **CA-ID-INC-16-002** Jeton Google direct refusé par Identity **CA-ID-INC-16-003** Création fédérée autorisée réussie **CA-ID-INC-16-004** Création fédérée interdite refusée **CA-ID-INC-16-005** Connexion répétée sans création de doublon 

**CA-ID-INC-16-006** Collision d'email détectée **CA-ID-INC-16-007** Association fondée uniquement sur l'email refusée **CA-ID-INC-16-008** Association après preuve de possession réussie **CA-ID-INC-16-009** Invitation fédérée correctement traitée **CA-ID-INC-16-010** Compte suspendu maintenu restreint **CA-ID-INC-16-011** Association après challenge HIGH **CA-ID-INC-16-012** Dissociation après challenge CRITICAL **CA-ID-INC-16-013** Dissociation du dernier moyen utilisable refusée **CA-ID-INC-16-014** Plusieurs identités compatibles associées **CA-ID-INC-16-015** Attribut métier préservé lors d'une connexion externe **CA-ID-INC-16-016** Rôle externe sans attribution de privilège ASPEN **CA-ID-INC-16-017** Absence de jetons externes dans Identity **CA-ID-INC-16-018** Événement d'association correctement synchronisé **CA-ID-INC-16-019** Identité compromise traitée **CA-ID-INC-16-020** Fusion automatique de comptes empêchée **CA-ID-INC-16-021** Contournement natif empêché **CA-ID-INC-16-022** Audit et notification disponibles 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **28 — Cycle de vie, suppression et restauration** 

LOT-ID-17 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-17-001** Séparer les trois dimensions d'état du compte. | EXTEND 

**ASP-ID-INC-17-002** Établir un catalogue versionné des états. | BUILD **ASP-ID-INC-17-003** Définir les transitions métier autorisées. | EXTEND **ASP-ID-INC-17-004** Refuser les transitions non autorisées. | EXTEND **ASP-ID-INC-17-005** Appliquer les règles de propriété des états. | EXTEND **ASP-ID-INC-17-006** Déterminer les préconditions d'accès à partir des états disponibles. | EXTEND **ASP-ID-INC-17-007** Gérer les transitions concurrentes et les reprises obsolètes. | FIX 

**ASP-ID-INC-17-008** Migrer progressivement les états historiques. | FIX **ASP-ID-INC-17-009** Mutualiser les conditions d'activation des différents parcours de création. | EXTEND **ASP-ID-INC-17-010** Vérifier les conditions obligatoires avant activation. | EXTEND **ASP-ID-INC-17-011** Préserver les parcours d'activation par invitation. | VERIFY 

**ASP-ID-INC-17-012** Intégrer l'activation des comptes fédérés. | EXTEND **ASP-ID-INC-17-013** Restreindre les accès des comptes en attente d'activation. | EXTEND **ASP-ID-INC-17-014** Garantir l'idempotence et l'audit de l'activation. | EXTEND **ASP-ID-INC-17-015** Distinguer suspension administrative et restriction de sécurité. | EXTEND **ASP-ID-INC-17-016** Appliquer une restriction Security durable avant les opérations distantes de blocage. | FIX **ASP-ID-INC-17-017** Désactiver l'authentification Keycloak selon la politique applicable. | EXTEND 

**ASP-ID-INC-17-018** Révoquer les sessions concernées. | EXTEND **ASP-ID-INC-17-019** Introduire la désactivation volontaire sécurisée. | BUILD **ASP-ID-INC-17-020** Préserver les données métier lors d'une désactivation. | EXTEND **ASP-ID-INC-17-021** Contrôler les conséquences organisationnelles de la désactivation. | BUILD **ASP-ID-INC-17-022** Gérer les échecs partiels de suspension et de désactivation. | FIX **ASP-ID-INC-17-023** Introduire un parcours restreint de réactivation. | BUILD **ASP-ID-INC-17-024** Vérifier l'identité et les conditions de réactivation. | EXTEND **ASP-ID-INC-17-025** Réévaluer les restrictions Security avant réactivation. | EXTEND **ASP-ID-INC-17-026** Empêcher le rétablissement automatique des privilèges révoqués. | BUILD **ASP-ID-INC-17-027** Détecter l'inactivité selon des seuils configurables. | BUILD **ASP-ID-INC-17-028** Notifier l'utilisateur sans désactivation automatique. | BUILD **ASP-ID-INC-17-029** Introduire un parcours de demande de suppression volontaire. | BUILD **ASP-ID-INC-17-030** Soumettre la suppression aux protections CRITICAL. | EXTEND **ASP-ID-INC-17-031** Exiger une confirmation explicite de la demande. | BUILD **ASP-ID-INC-17-032** Vérifier les responsabilités organisationnelles de l'utilisateur. | BUILD 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**ASP-ID-INC-17-033** Bloquer la suppression ordinaire d'un Owner sans transfert préalable. | BUILD 

**ASP-ID-INC-17-034** Empêcher l'attribution de nouvelles responsabilités Owner pendant une suppression acceptée. | BUILD 

**ASP-ID-INC-17-035** Encadrer les situations exceptionnelles de continuité organisationnelle. | BUILD 

**ASP-ID-INC-17-036** Persister la demande de suppression et ses préconditions. | BUILD 

**ASP-ID-INC-17-037** Appliquer une période ordinaire de restauration de 30 jours. | EXTEND 

**ASP-ID-INC-17-038** Empêcher la duplication des demandes de suppression actives. | BUILD 

**ASP-ID-INC-17-039** Introduire une Saga persistante de suppression. | BUILD 

**ASP-ID-INC-17-040** Réévaluer les préconditions avant l'exécution irréversible. | BUILD 

**ASP-ID-INC-17-041** Garantir l'idempotence des étapes distribuées. | BUILD 

**ASP-ID-INC-17-042** Gérer les échecs partiels et les reprises. | BUILD 

**ASP-ID-INC-17-043** Supprimer les credentials et l'utilisateur Keycloak selon le parcours autorisé. | EXTEND 

**ASP-ID-INC-17-044** Orchestrer le traitement des données auprès de leurs propriétaires. | BUILD 

**ASP-ID-INC-17-045** Suivre les confirmations par système et catégorie de données. | BUILD 

**ASP-ID-INC-17-046** Empêcher la compensation d'une étape irréversible. | BUILD 

**ASP-ID-INC-17-047** Confirmer la suppression uniquement après satisfaction des conditions obligatoires. | BUILD 

**ASP-ID-INC-17-048** Prévenir la réapparition des comptes supprimés après restauration d'une sauvegarde. | BUILD 

**ASP-ID-INC-17-049** Introduire un parcours restreint de restauration. | BUILD 

**ASP-ID-INC-17-050** Vérifier la possession du compte avant restauration. | BUILD 

**ASP-ID-INC-17-051** Refuser toute restauration hors délai ordinaire autorisé. | EXTEND 

**ASP-ID-INC-17-052** Empêcher la restauration après le début d'une opération irréversible. | BUILD 

**ASP-ID-INC-17-053** Restaurer uniquement un état antérieur encore autorisé. | BUILD 

**ASP-ID-INC-17-054** Réévaluer les sessions, restrictions et privilèges après restauration. | EXTEND 

**ASP-ID-INC-17-055** Établir une politique de traitement par catégorie de données. | BUILD 

**ASP-ID-INC-17-056** Distinguer effacement, anonymisation et conservation justifiée. | BUILD 

**ASP-ID-INC-17-057** Encadrer les demandes légales d'effacement indépendamment du délai ordinaire. | BUILD 

**ASP-ID-INC-17-058** Auditer les transitions et opérations administratives. | EXTEND 

**ASP-ID-INC-17-059** Notifier les événements importants du cycle de vie. | EXTEND 

**ASP-ID-INC-17-060** Superviser et réconcilier les divergences du cycle de vie. | EXTEND 

### **Règles de gestion** 

**RG-ID-INC-17-001** Les trois dimensions d'état doivent rester distinctes. 

**RG-ID-INC-17-002** Chaque état doit posséder une source d'autorité unique. 

**RG-ID-INC-17-003** Toute transition doit appartenir au référentiel autorisé. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-17-004** Les transitions concurrentes doivent être contrôlées. 

**RG-ID-INC-17-005** Une reprise doit réévaluer les préconditions actuelles. **RG-ID-INC-17-006** Un état technique inconnu ne doit pas produire une autorisation implicite. **RG-ID-INC-17-007** Les états historiques doivent être migrés selon leur signification réelle. **RG-ID-INC-17-008** L'activation doit respecter toutes les conditions obligatoires. **RG-ID-INC-17-009** Un compte non provisionné ne doit pas devenir actif. **RG-ID-INC-17-010** Les actions d'activation doivent être idempotentes. **RG-ID-INC-17-011** Une suspension globale doit être distincte d'une suspension organisationnelle. **RG-ID-INC-17-012** Une suspension administrative doit être autorisée et justifiée. **RG-ID-INC-17-013** La restriction Security doit précéder les opérations distantes de blocage. **RG-ID-INC-17-014** Une restriction confirmée doit rester effective en cas d'échec partiel. **RG-ID-INC-17-015** Les sessions concernées doivent être révoquées. **RG-ID-INC-17-016** La désactivation volontaire doit être soumise à une protection adaptée. **RG-ID-INC-17-017** La désactivation ne doit pas entraîner un effacement automatique. **RG-ID-INC-17-018** La désactivation d'un Owner doit préserver la continuité organisationnelle. **RG-ID-INC-17-019** Une suspension de sécurité ne doit pas être bloquée par un rôle Owner. **RG-ID-INC-17-020** La réactivation doit nécessiter une preuve de possession. **RG-ID-INC-17-021** Le contexte de réactivation doit être restreint. **RG-ID-INC-17-022** Les restrictions indépendantes doivent être conservées. **RG-ID-INC-17-023** Les privilèges révoqués ne doivent pas être restaurés automatiquement. **RG-ID-INC-17-024** L'inactivité seule ne doit entraîner aucune désactivation automatique. **RG-ID-INC-17-025** Les notifications d'inactivité doivent être configurables et dédupliquées. **RG-ID-INC-17-026** La suppression volontaire doit être classifiée CRITICAL. **RG-ID-INC-17-027** L'authentification renforcée doit respecter la fraîcheur maximale de deux minutes. **RG-ID-INC-17-028** La preuve critique doit être liée à la demande. **RG-ID-INC-17-029** La confirmation de suppression doit être explicite. **RG-ID-INC-17-030** Les responsabilités Owner doivent être vérifiées. **RG-ID-INC-17-031** La suppression ordinaire d'un Owner doit nécessiter un transfert conforme. **RG-ID-INC-17-032** Identity Service ne doit pas transférer directement les propriétés organisationnelles. **RG-ID-INC-17-033** Une réservation doit prévenir les nouvelles attributions incompatibles. **RG-ID-INC-17-034** Les préconditions doivent être revérifiées avant irréversibilité. **RG-ID-INC-17-035** Une seule demande active doit être autorisée par compte. **RG-ID-INC-17-036** Les organisations et projets ne doivent pas être supprimés automatiquement. **RG-ID-INC-17-037** La période ordinaire de restauration doit être de 30 jours. **RG-ID-INC-17-038** Le délai doit commencer à l'acceptation effective. **RG-ID-INC-17-039** Les reprises techniques ne doivent pas prolonger automatiquement le délai. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-17-040** La période ordinaire ne doit pas faire obstacle aux obligations légales. 

**RG-ID-INC-17-041** La Saga doit être persistante. **RG-ID-INC-17-042** Chaque étape distribuée doit être idempotente. **RG-ID-INC-17-043** Les résultats distants incertains doivent être vérifiés. **RG-ID-INC-17-044** Les étapes irréversibles ne doivent pas être compensées artificiellement. 

**RG-ID-INC-17-045** Un échec partiel ne doit pas lever les restrictions de sécurité. 

**RG-ID-INC-17-046** Une suppression ne doit être confirmée qu'après les confirmations obligatoires. 

**RG-ID-INC-17-047** La restauration doit utiliser un contexte restreint. **RG-ID-INC-17-048** La possession du compte doit être vérifiée. 

**RG-ID-INC-17-049** La restauration ordinaire doit être refusée à partir de l'échéance. 

**RG-ID-INC-17-050** La restauration doit être interdite après irréversibilité. 

**RG-ID-INC-17-051** La restauration et la suppression irréversible doivent être mutuellement exclusives. 

**RG-ID-INC-17-052** L'état restauré doit être réévalué. 

**RG-ID-INC-17-053** Les réservations de gouvernance doivent être libérées de manière contrôlée. 

**RG-ID-INC-17-054** Le statut métier DELETED doit être terminal. 

**RG-ID-INC-17-055** Le traitement des données doit être défini par catégorie. 

**RG-ID-INC-17-056** Toute conservation doit être nécessaire, limitée et justifiée. 

**RG-ID-INC-17-057** La pseudonymisation ne doit pas être assimilée automatiquement à l'anonymisation. 

**RG-ID-INC-17-058** Les transitions et opérations doivent être auditées. 

**RG-ID-INC-17-059** Les événements importants doivent être notifiés sans divulgation de secrets. 

**RG-ID-INC-17-060** Une restauration de sauvegarde ne doit pas réintroduire un compte définitivement supprimé. 

### **Critères d’acceptation** 

**CA-ID-INC-17-001** Trois dimensions d'état correctement représentées 

**CA-ID-INC-17-002** Transition métier autorisée exécutée 

**CA-ID-INC-17-003** Transition interdite refusée **CA-ID-INC-17-004** Transition concurrente détectée 

**CA-ID-INC-17-005** Reprise obsolète refusée ou réévaluée 

**CA-ID-INC-17-006** État technique inconnu traité sans autorisation permissive 

**CA-ID-INC-17-007** États historiques correctement migrés 

**CA-ID-INC-17-008** Activation nominale réussie **CA-ID-INC-17-009** Activation sans email vérifié refusée lorsque requis **CA-ID-INC-17-010** Activation répétée sans duplication **CA-ID-INC-17-011** Suspension administrative autorisée **CA-ID-INC-17-012** Suspension sans permission refusée **CA-ID-INC-17-013** Suspension organisationnelle sans blocage global automatique 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-17-014** Restriction Security confirmée avant désactivation Keycloak **CA-ID-INC-17-015** Jeton encore valide refusé après restriction effective **CA-ID-INC-17-016** Restriction maintenue après échec Keycloak **CA-ID-INC-17-017** Sessions correctement révoquées **CA-ID-INC-17-018** Désactivation volontaire réussie **CA-ID-INC-17-019** Données métier conservées après désactivation **CA-ID-INC-17-020** Continuité organisationnelle contrôlée **CA-ID-INC-17-021** Réactivation après preuve de possession **CA-ID-INC-17-022** Réactivation non autorisée refusée **CA-ID-INC-17-023** Restriction Security indépendante préservée **CA-ID-INC-17-024** Accès métier refusé depuis un contexte restreint **CA-ID-INC-17-025** Privilèges révoqués non réattribués **CA-ID-INC-17-026** Inactivité correctement détectée **CA-ID-INC-17-027** Notifications d'inactivité dédupliquées **CA-ID-INC-17-028** Absence de désactivation automatique liée à l'inactivité **CA-ID-INC-17-029** Suppression sans challenge critique refusée **CA-ID-INC-17-030** Preuve critique réutilisée refusée **CA-ID-INC-17-031** Suppression sans confirmation explicite refusée **CA-ID-INC-17-032** Suppression ordinaire d'un Owner sans transfert bloquée **CA-ID-INC-17-033** Suppression après transfert confirmé autorisée **CA-ID-INC-17-034** Nouvelle attribution Owner incompatible empêchée **CA-ID-INC-17-035** Indisponibilité Project Management correctement traitée **CA-ID-INC-17-036** Demande de suppression concurrente dédupliquée **CA-ID-INC-17-037** Échéance ordinaire correctement calculée **CA-ID-INC-17-038** Organisations et projets préservés **CA-ID-INC-17-039** Compte en attente de suppression inaccessible aux API ordinaires **CA-ID-INC-17-040** Nouvelle vérification avant traitement irréversible **CA-ID-INC-17-041** Saga persistée et reprise après redémarrage **CA-ID-INC-17-042** Étape répétée sans duplication des effets **CA-ID-INC-17-043** Timeout distant avec résultat incertain correctement traité **CA-ID-INC-17-044** Échec partiel sans confirmation prématurée **CA-ID-INC-17-045** Reprise administrative autorisée **CA-ID-INC-17-046** Absence de compensation après irréversibilité **CA-ID-INC-17-047** Suppression définitive Keycloak confirmée **CA-ID-INC-17-048** Toutes les confirmations obligatoires consolidées **CA-ID-INC-17-049** Restauration avant échéance réussie 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-17-050** Restauration à l'échéance refusée **CA-ID-INC-17-051** Restauration après irréversibilité refusée **CA-ID-INC-17-052** Concurrence restauration/suppression correctement arbitrée **CA-ID-INC-17-053** État antérieur autorisé correctement restauré **CA-ID-INC-17-054** Compte définitivement supprimé non restaurable **CA-ID-INC-17-055** Effacement des catégories concernées démontré **CA-ID-INC-17-056** Anonymisation vérifiée selon la politique **CA-ID-INC-17-057** Conservation justifiée et traçable **CA-ID-INC-17-058** Audit des opérations sans secrets **CA-ID-INC-17-059** Notifications de cycle de vie disponibles 

**CA-ID-INC-17-060** Absence de réapparition après restauration de sauvegarde 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **29 — Harmonisation des interfaces et contrats** 

LOT-ID-18 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-18-001** Établir un inventaire exhaustif des interfaces réellement exposées. | VERIFY 

**ASP-ID-INC-18-002** Rapprocher les interfaces existantes et incrémentales. | VERIFY **ASP-ID-INC-18-003** Identifier les interfaces redondantes ou incompatibles. | FIX **ASP-ID-INC-18-004** Appliquer la nomenclature canonique identities. | EXTEND 

**ASP-ID-INC-18-005** Distinguer les interfaces publiques, administratives, internes et d'infrastructure. | EXTEND 

**ASP-ID-INC-18-006** Associer chaque interface à un propriétaire et à ses consommateurs. | BUILD **ASP-ID-INC-18-007** Appliquer le versionnement REST par URI. | EXTEND **ASP-ID-INC-18-008** Définir les règles de compatibilité ascendante. | BUILD **ASP-ID-INC-18-009** Préserver les consommateurs des interfaces existantes. | VERIFY **ASP-ID-INC-18-010** Introduire des adaptateurs de compatibilité lorsque nécessaires. | EXTEND **ASP-ID-INC-18-011** Encadrer la dépréciation et le retrait des interfaces. | BUILD **ASP-ID-INC-18-012** Détecter automatiquement les ruptures de contrats. | BUILD **ASP-ID-INC-18-013** Séparer les DTO d'entrée, de sortie et les entités persistantes. | EXTEND **ASP-ID-INC-18-014** Mutualiser les conventions de validation. | EXTEND **ASP-ID-INC-18-015** Standardiser les types, formats et conventions JSON. | EXTEND **ASP-ID-INC-18-016** Prévenir l'exposition excessive des attributs utilisateurs. | FIX **ASP-ID-INC-18-017** Harmoniser la pagination, le tri et les filtres. | EXTEND **ASP-ID-INC-18-018** Définir explicitement les sémantiques de modification partielle. | BUILD **ASP-ID-INC-18-019** Introduire progressivement le format RFC 9457. | EXTEND **ASP-ID-INC-18-020** Préserver la compatibilité avec les erreurs historiques. | EXTEND **ASP-ID-INC-18-021** Établir un catalogue stable des codes d'erreur. | BUILD **ASP-ID-INC-18-022** Harmoniser les statuts HTTP et les challenges d'authentification. | FIX **ASP-ID-INC-18-023** Normaliser les erreurs provenant des dépendances externes. | EXTEND **ASP-ID-INC-18-024** Empêcher la divulgation de secrets et détails techniques internes. | FIX **ASP-ID-INC-18-025** Associer chaque interface à sa classification de sécurité. | EXTEND **ASP-ID-INC-18-026** Définir les audiences et catégories de jetons acceptées. | EXTEND **ASP-ID-INC-18-027** Associer les permissions et portées applicables. | EXTEND **ASP-ID-INC-18-028** Harmoniser l'authentification technique interservices. | EXTEND **ASP-ID-INC-18-029** Encadrer la transmission et la validation de la preuve utilisateur. | FIX **ASP-ID-INC-18-030** Contrôler les exemptions à l'évaluation Security centralisée. | VERIFY **ASP-ID-INC-18-031** Réutiliser le contrat existant de décision d'accès. | EXTEND **ASP-ID-INC-18-032** Prendre en charge les décisions Security structurées. | EXTEND 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**ASP-ID-INC-18-033** Normaliser les contextes d'acteur, de cible et de ressource. | EXTEND **ASP-ID-INC-18-034** Formaliser les contrats de restriction et de révocation. | BUILD **ASP-ID-INC-18-035** Formaliser les contrats d'opérations sensibles et de challenges. | BUILD **ASP-ID-INC-18-036** Garantir l'intégration fail-closed sans récursion. | VERIFY **ASP-ID-INC-18-037** Versionner les contrats d'intégration Keycloak. | EXTEND **ASP-ID-INC-18-038** Encapsuler les représentations natives Keycloak. | EXTEND **ASP-ID-INC-18-039** Vérifier les permissions du client d'administration Keycloak. | VERIFY **ASP-ID-INC-18-040** Formaliser les contrats de consultation des identités par Project Management. | EXTEND **ASP-ID-INC-18-041** Formaliser les contrats de gouvernance Owner et de continuité. | BUILD **ASP-ID-INC-18-042** Formaliser les confirmations distribuées de traitement des données. | BUILD **ASP-ID-INC-18-043** Identifier les interfaces consommées par le Frontend existant. | VERIFY **ASP-ID-INC-18-044** Préserver les parcours utilisateur et administratifs existants. | VERIFY **ASP-ID-INC-18-045** Documenter les nouveaux parcours OIDC et les challenges. | EXTEND **ASP-ID-INC-18-046** Harmoniser la gestion des erreurs et des opérations asynchrones. | EXTEND **ASP-ID-INC-18-047** Encadrer les parcours restreints de récupération et de restauration. | BUILD **ASP-ID-INC-18-048** Fournir des contrats TypeScript compatibles avec OpenAPI. | BUILD **ASP-ID-INC-18-049** Consolider les schémas événementiels versionnés. | EXTEND **ASP-ID-INC-18-050** Harmoniser les enveloppes d'événements. | EXTEND **ASP-ID-INC-18-051** Mutualiser les conventions d'idempotence. | EXTEND **ASP-ID-INC-18-052** Mutualiser les politiques de résilience interservices. | EXTEND **ASP-ID-INC-18-053** Propager les identifiants de corrélation et de traçage. | EXTEND **ASP-ID-INC-18-054** Normaliser les contrats de suivi des opérations asynchrones. | BUILD **ASP-ID-INC-18-055** Maintenir un référentiel OpenAPI versionné. | EXTEND **ASP-ID-INC-18-056** Organiser les contrats selon leur producteur. | BUILD **ASP-ID-INC-18-057** Mettre en place les tests de conformité producteur. | BUILD **ASP-ID-INC-18-058** Mettre en place les tests de compatibilité consommateur. | BUILD **ASP-ID-INC-18-059** Intégrer les contrôles contractuels aux Quality Gates. | BUILD **ASP-ID-INC-18-060** Maintenir la traçabilité bidirectionnelle des contrats. | BUILD 

### **Règles de gestion** 

**RG-ID-INC-18-001** Toute interface exposée doit être inventoriée. **RG-ID-INC-18-002** Toute interface doit posséder un producteur identifié. **RG-ID-INC-18-003** Les consommateurs connus doivent être documentés. **RG-ID-INC-18-004** Les interfaces équivalentes doivent être mutualisées. **RG-ID-INC-18-005** La nomenclature canonique doit être respectée. **RG-ID-INC-18-006** Toute interface doit être versionnée. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-18-007** Une rupture de contrat doit être explicitement autorisée. **RG-ID-INC-18-008** Une interface historique ne doit pas être retirée sans analyse d'impact. **RG-ID-INC-18-009** Toute dépréciation doit être documentée. **RG-ID-INC-18-010** La compatibilité ne doit pas maintenir un contournement de sécurité. **RG-ID-INC-18-011** Les entités persistantes ne doivent pas être exposées directement. **RG-ID-INC-18-012** Les attributs exposés doivent être explicitement autorisés. **RG-ID-INC-18-013** Les identifiants externes doivent être traités comme opaques. **RG-ID-INC-18-014** Les dates d'événements doivent être exprimées en UTC. **RG-ID-INC-18-015** Les champs modifiables doivent être explicitement définis. **RG-ID-INC-18-016** Les modifications partielles doivent distinguer absence et nullité. **RG-ID-INC-18-017** Les tailles de pagination doivent être limitées. **RG-ID-INC-18-018** Les champs de tri et de filtrage doivent être autorisés. **RG-ID-INC-18-019** Les erreurs doivent utiliser un catalogue stable. **RG-ID-INC-18-020** Les erreurs ne doivent divulguer aucun secret. **RG-ID-INC-18-021** Toute interface non classifiée doit être refusée. **RG-ID-INC-18-022** Les catégories USER et SERVICE doivent être distinguées. **RG-ID-INC-18-023** Les audiences doivent être systématiquement vérifiées. **RG-ID-INC-18-024** Un jeton technique doit être limité à son audience. **RG-ID-INC-18-025** Les jetons doivent être émis par Keycloak. **RG-ID-INC-18-026** Les permissions métier ne doivent pas être déduites de claims non autorisés. **RG-ID-INC-18-027** Les appels délégués doivent transmettre une preuve utilisateur vérifiable. **RG-ID-INC-18-028** L'acteur technique doit être distingué de l'acteur utilisateur. **RG-ID-INC-18-029** Les jetons ne doivent pas être persistés ou journalisés. **RG-ID-INC-18-030** Les exemptions Security doivent être explicites et limitées. **RG-ID-INC-18-031** Le contrat Security existant doit être réutilisé en priorité. **RG-ID-INC-18-032** Une décision inconnue ne doit jamais autoriser l'accès. **RG-ID-INC-18-033** Une indisponibilité Security doit produire un blocage fail-closed. **RG-ID-INC-18-034** Les challenges doivent être distingués des refus définitifs. **RG-ID-INC-18-035** Les représentations Keycloak doivent être encapsulées. **RG-ID-INC-18-036** Les opérations Keycloak doivent utiliser des permissions minimales. **RG-ID-INC-18-037** Les projections destinées à Project Management doivent être minimisées. **RG-ID-INC-18-038** Identity ne doit pas modifier directement les données Project Management. **RG-ID-INC-18-039** Les confirmations externes doivent être vérifiables. **RG-ID-INC-18-040** Les contrats externes doivent être approuvés par leurs producteurs. **RG-ID-INC-18-041** Les événements doivent posséder un schéma versionné. **RG-ID-INC-18-042** Les événements équivalents doivent être dédupliqués. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-18-043** Les événements ne doivent pas transporter de secrets. 

**RG-ID-INC-18-044** Les opérations distribuées doivent être corrélées. **RG-ID-INC-18-045** Les opérations rejouables doivent être idempotentes. **RG-ID-INC-18-046** Les résultats distants incertains doivent être vérifiés. **RG-ID-INC-18-047** Les reprises doivent respecter la deadline globale. **RG-ID-INC-18-048** Les erreurs métier ne doivent pas déclencher de reprises techniques inutiles. 

**RG-ID-INC-18-049** Les mécanismes de résilience doivent être mutualisés. **RG-ID-INC-18-050** Une ancienne décision ALLOW ne doit pas servir de secours. **RG-ID-INC-18-051** Les contrats doivent être versionnés dans Git. **RG-ID-INC-18-052** Le producteur doit rester propriétaire du contrat. **RG-ID-INC-18-053** Le consommateur doit référencer une version identifiable. 

**RG-ID-INC-18-054** Les descriptions OpenAPI doivent correspondre aux interfaces exposées. **RG-ID-INC-18-055** Les types Frontend doivent rester compatibles avec les contrats. 

**RG-ID-INC-18-056** Les tests producteur doivent être obligatoires. **RG-ID-INC-18-057** Les tests consommateur doivent être obligatoires pour les contrats critiques. 

**RG-ID-INC-18-058** Une rupture non approuvée doit bloquer la livraison. 

**RG-ID-INC-18-059** Les contrats doivent être reliés aux exigences et aux tests. 

**RG-ID-INC-18-060** Une dépendance externe non validée doit rester explicitement ouverte. 

### **Critères d’acceptation** 

**CA-ID-INC-18-001** Inventaire REST exhaustif établi 

**CA-ID-INC-18-002** Interfaces existantes et candidates rapprochées 

**CA-ID-INC-18-003** Interfaces redondantes identifiées 

**CA-ID-INC-18-004** Nomenclature canonique appliquée 

**CA-ID-INC-18-005** Classification disponible pour chaque interface **CA-ID-INC-18-006** Producteurs et consommateurs identifiés 

**CA-ID-INC-18-007** Versionnement URI conforme **CA-ID-INC-18-008** Modification compatible acceptée **CA-ID-INC-18-009** Consommateur historique préservé **CA-ID-INC-18-010** Rupture non autorisée détectée **CA-ID-INC-18-011** Aucune exposition directe d'entité JPA **CA-ID-INC-18-012** Validation des entrées conforme **CA-ID-INC-18-013** Formats JSON conformes **CA-ID-INC-18-014** Attributs sensibles exclus **CA-ID-INC-18-015** Pagination classique opérationnelle **CA-ID-INC-18-016** Pagination par curseur opérationnelle 

**CA-ID-INC-18-017** Sémantique PATCH correctement appliquée 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**CA-ID-INC-18-018** Erreurs RFC 9457 conformes 

**CA-ID-INC-18-019** Compatibilité du format historique vérifiée **CA-ID-INC-18-020** Erreurs exemptes de secrets **CA-ID-INC-18-021** Endpoint non classifié refusé **CA-ID-INC-18-022** JWT USER valide accepté sous conditions **CA-ID-INC-18-023** JWT SERVICE valide accepté sous conditions **CA-ID-INC-18-024** Mauvaise audience refusée **CA-ID-INC-18-025** Mauvaise catégorie de jeton refusée **CA-ID-INC-18-026** Appel technique sans permission refusé **CA-ID-INC-18-027** Appel délégué avec double validation réussi **CA-ID-INC-18-028** Preuve utilisateur invalide refusée **CA-ID-INC-18-029** Exemption interne non autorisée refusée **CA-ID-INC-18-030** Aucun jeton brut présent dans les journaux **CA-ID-INC-18-031** Contrat Security existant correctement réutilisé **CA-ID-INC-18-032** Décision ALLOW correctement interprétée **CA-ID-INC-18-033** Décision DENY correctement interprétée **CA-ID-INC-18-034** Challenge Step-Up correctement transmis **CA-ID-INC-18-035** Décision inconnue bloquée **CA-ID-INC-18-036** Indisponibilité Security traitée en 503 **CA-ID-INC-18-037** Contrats Keycloak validés sur une instance réelle **CA-ID-INC-18-038** Permissions Keycloak minimales démontrées **CA-ID-INC-18-039** Projection Identity consommable par Project Management **CA-ID-INC-18-040** Contrat de gouvernance Owner validé **CA-ID-INC-18-041** Enveloppe événementielle conforme **CA-ID-INC-18-042** Version incompatible détectée **CA-ID-INC-18-043** Événement dupliqué traité sans effet supplémentaire **CA-ID-INC-18-044** Corrélation propagée de bout en bout **CA-ID-INC-18-045** Clé d'idempotence correctement interprétée **CA-ID-INC-18-046** Résultat distant incertain correctement traité **CA-ID-INC-18-047** Deadline globale respectée **CA-ID-INC-18-048** Circuit Breaker opérationnel **CA-ID-INC-18-049** Bulkhead opérationnel **CA-ID-INC-18-050** Absence de fallback permissif **CA-ID-INC-18-051** Référentiel OpenAPI disponible **CA-ID-INC-18-052** Contrats versionnés dans Git **CA-ID-INC-18-053** Types TypeScript compatibles Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-18-054** Parcours Frontend existants préservés 

**CA-ID-INC-18-055** Challenges correctement traités par le Frontend 

**CA-ID-INC-18-056** Opérations asynchrones correctement suivies 

**CA-ID-INC-18-057** Tests producteur réussis 

**CA-ID-INC-18-058** Tests consommateur réussis 

**CA-ID-INC-18-059** Quality Gates contractuels bloquants 

**CA-ID-INC-18-060** Traçabilité bidirectionnelle démontrée 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **30 — Modèle de données et stratégie de migration** 

Extrait de référence : Texte collé(1).txt, lignes 641–653. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

10. Réconciliation du modèle de données 

Conformément à la stratégie d'évolution hybride validée à l'étape 10.4, nous ne devons introduire que les structures réellement nécessaires. 

Référence | Entité candidate | Orientation 

MD-KC-011 | identity_account_recovery_requests | Nouvelle table 

MD-KC-012 | identity_account_recovery_reviews | Nouvelle table MD-KC-013 | identity_authentication_factors | Nouvelle table MD-KC-014 | identity_federated_identities | Nouvelle table MD-KC-017 | identity_sensitive_operations | Conditionnelle 

Nouvelles tables candidates4 

Table conditionnelle1 

#### 10.1. Modèle relationnel conceptuel 

Relations conceptuelles. Les liens en pointillés peuvent représenter des références logiques ou des relations d'orchestration plutôt que des clés étrangères physiques. 

Les opérations distantes liées à ces nouveaux modules devront réutiliser l'infrastructure de synchronisation issue d'account_operation, sous réserve de sa compatibilité. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **31 — Tests, audit, qualité et observabilité** 

LOT-ID-19 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-19-001** Établir une baseline reproductible du service existant. | VERIFY **ASP-ID-INC-19-002** Vérifier la compatibilité des versions Java, Maven et Spring Boot. | VERIFY **ASP-ID-INC-19-003** Exécuter l'ensemble des tests historiques applicables. | VERIFY **ASP-ID-INC-19-004** Documenter les anomalies préexistantes. | BUILD **ASP-ID-INC-19-005** Établir une baseline de couverture du code. | BUILD **ASP-ID-INC-19-006** Versionner les rapports de référence et les conditions d'exécution. | BUILD **ASP-ID-INC-19-007** Compléter les tests unitaires des règles métier. | EXTEND **ASP-ID-INC-19-008** Couvrir les transitions d'état des comptes et opérations. | EXTEND **ASP-ID-INC-19-009** Tester les décisions de sécurité et leurs cas limites. | EXTEND **ASP-ID-INC-19-010** Introduire des seuils JaCoCo bloquants. | EXTEND **ASP-ID-INC-19-011** Maintenir les contrôles de formatage Spotless. | VERIFY **ASP-ID-INC-19-012** Introduire des tests d'architecture et de dépendances modulaires. | BUILD **ASP-ID-INC-19-013** Étendre les tests PostgreSQL avec Testcontainers. | EXTEND **ASP-ID-INC-19-014** Vérifier les migrations Flyway sur des données historiques représentatives. | EXTEND **ASP-ID-INC-19-015** Tester les transactions Outbox et Inbox. | BUILD **ASP-ID-INC-19-016** Introduire des tests d'intégration avec Keycloak réel. | BUILD **ASP-ID-INC-19-017** Vérifier les intégrations Security et Project Management. | EXTEND **ASP-ID-INC-19-018** Tester la concurrence, les reprises et l'idempotence. | BUILD **ASP-ID-INC-19-019** Vérifier systématiquement la validation locale des JWT. | EXTEND **ASP-ID-INC-19-020** Tester les contrôles d'accès et les exemptions internes. | EXTEND **ASP-ID-INC-19-021** Vérifier le comportement fail-closed. | EXTEND **ASP-ID-INC-19-022** Tester les mécanismes de réauthentification et Step-Up. | BUILD **ASP-ID-INC-19-023** Tester les parcours de récupération, MFA et fédération. | BUILD **ASP-ID-INC-19-024** Vérifier l'absence de contournements natifs connus. | BUILD **ASP-ID-INC-19-025** Relier les tests aux exigences incrémentales. | BUILD **ASP-ID-INC-19-026** Maintenir les scénarios de non-régression historiques. | EXTEND **ASP-ID-INC-19-027** Automatiser les parcours critiques de bout en bout. | BUILD **ASP-ID-INC-19-028** Sélectionner les tests de régression selon les impacts. | BUILD **ASP-ID-INC-19-029** Isoler les données et environnements de test. | EXTEND **ASP-ID-INC-19-030** Produire des rapports de validation exploitables. | BUILD **ASP-ID-INC-19-031** Réutiliser le module Audit existant. | EXTEND **ASP-ID-INC-19-032** Formaliser le catalogue des opérations auditables. | BUILD **ASP-ID-INC-19-033** Renforcer l'intégrité append-only des entrées d'audit. | EXTEND Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **ASP-ID-INC-19-034** Auditer les opérations sensibles et administratives. | EXTEND **ASP-ID-INC-19-035** Préserver les traces d'échec malgré les annulations transactionnelles. | VERIFY **ASP-ID-INC-19-036** Corréler les audits Identity, Security et Keycloak. | EXTEND **ASP-ID-INC-19-037** Définir les données autorisées pour chaque catégorie d'audit. | BUILD **ASP-ID-INC-19-038** Renforcer les mécanismes de suppression des secrets. | EXTEND **ASP-ID-INC-19-039** Appliquer une politique de conservation par catégorie. | EXTEND **ASP-ID-INC-19-040** Introduire une purge contrôlée et auditable. | BUILD **ASP-ID-INC-19-041** Restreindre l'accès aux journaux et historiques. | EXTEND **ASP-ID-INC-19-042** Vérifier la conformité des traitements de conservation et d'effacement. | VERIFY **ASP-ID-INC-19-043** Préserver les métriques Micrometer existantes. | VERIFY **ASP-ID-INC-19-044** Mesurer les latences et erreurs des API. | EXTEND **ASP-ID-INC-19-045** Mesurer les décisions et indisponibilités Security. | EXTEND **ASP-ID-INC-19-046** Mesurer les retards de synchronisation et réconciliation. | BUILD **ASP-ID-INC-19-047** Mesurer les retards de propagation des révocations. | BUILD **ASP-ID-INC-19-048** Contrôler la cardinalité des métriques. | EXTEND **ASP-ID-INC-19-049** Standardiser la journalisation structurée. | EXTEND **ASP-ID-INC-19-050** Propager les identifiants de corrélation. | EXTEND **ASP-ID-INC-19-051** Introduire le traçage distribué OpenTelemetry. | BUILD **ASP-ID-INC-19-052** Propager le contexte W3C Trace Context. | BUILD **ASP-ID-INC-19-053** Corréler les journaux, métriques et traces. | BUILD **ASP-ID-INC-19-054** Empêcher l'enregistrement de données sensibles dans les traces. | EXTEND **ASP-ID-INC-19-055** Configurer la collecte sécurisée Prometheus. | BUILD **ASP-ID-INC-19-056** Construire les tableaux de bord Grafana. | BUILD **ASP-ID-INC-19-057** Définir les seuils d'alerte opérationnels. | BUILD **ASP-ID-INC-19-058** Détecter les violations des objectifs de service. | BUILD **ASP-ID-INC-19-059** Superviser les dépendances externes et traitements asynchrones. | EXTEND 

**ASP-ID-INC-19-060** Documenter les procédures de diagnostic et de traitement des incidents. | BUILD 

### **Règles de gestion** 

**RG-ID-INC-19-001** La baseline doit être reproductible. 

**RG-ID-INC-19-002** Les versions doivent être compatibles. 

**RG-ID-INC-19-003** Les tests historiques doivent être évalués. **RG-ID-INC-19-004** Les anomalies initiales doivent être identifiées. **RG-ID-INC-19-005** La couverture doit être mesurée. **RG-ID-INC-19-006** Les conditions d'exécution doivent être traçables. **RG-ID-INC-19-007** Les règles métier doivent être testées. **RG-ID-INC-19-008** Les transitions interdites doivent être refusées. Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-19-009** Les cas limites de sécurité doivent être couverts. 

**RG-ID-INC-19-010** Les seuils de couverture doivent être bloquants. **RG-ID-INC-19-011** Le formatage doit être contrôlé. **RG-ID-INC-19-012** Les dépendances modulaires doivent être maîtrisées. **RG-ID-INC-19-013** Les comportements PostgreSQL doivent être testés réellement. **RG-ID-INC-19-014** Les migrations doivent préserver les données. **RG-ID-INC-19-015** Les transactions asynchrones doivent être atomiques localement. **RG-ID-INC-19-016** Les mécanismes natifs Keycloak doivent être vérifiés. **RG-ID-INC-19-017** Les intégrations critiques doivent être validées. **RG-ID-INC-19-018** Les opérations concurrentes doivent préserver l'intégrité. **RG-ID-INC-19-019** Les jetons invalides doivent être refusés. **RG-ID-INC-19-020** Les exemptions doivent être limitées. **RG-ID-INC-19-021** Les pannes Security doivent bloquer les accès protégés. **RG-ID-INC-19-022** Les opérations sensibles doivent respecter leur assurance. **RG-ID-INC-19-023** Les mécanismes avancés doivent être testés. **RG-ID-INC-19-024** Les contournements natifs doivent être empêchés. **RG-ID-INC-19-025** Chaque test doit être traçable. **RG-ID-INC-19-026** Les capacités historiques doivent être préservées. **RG-ID-INC-19-027** Les parcours critiques doivent être testés de bout en bout. **RG-ID-INC-19-028** Les impacts doivent déterminer la régression. **RG-ID-INC-19-029** Les données de test doivent être isolées. **RG-ID-INC-19-030** Les résultats doivent être exploitables. **RG-ID-INC-19-031** Le module Audit existant doit être réutilisé. **RG-ID-INC-19-032** Les événements auditables doivent être catalogués. **RG-ID-INC-19-033** Les entrées d'audit doivent être protégées. **RG-ID-INC-19-034** Les opérations sensibles doivent être auditées. **RG-ID-INC-19-035** Les échecs doivent rester auditables. **RG-ID-INC-19-036** Les audits distribués doivent être corrélés. **RG-ID-INC-19-037** Les données d'audit doivent être minimisées. **RG-ID-INC-19-038** Les secrets doivent être exclus. **RG-ID-INC-19-039** La rétention doit dépendre des catégories. **RG-ID-INC-19-040** Les purges doivent être contrôlées. **RG-ID-INC-19-041** Les historiques doivent être protégés. **RG-ID-INC-19-042** Les traitements doivent respecter les obligations applicables. **RG-ID-INC-19-043** Les métriques historiques utiles doivent être conservées. **RG-ID-INC-19-044** Les latences et erreurs doivent être mesurées. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-19-045** Les décisions Security doivent être observables. 

**RG-ID-INC-19-046** Les retards de synchronisation doivent être mesurés. **RG-ID-INC-19-047** Les retards de révocation doivent être mesurés. **RG-ID-INC-19-048** La cardinalité doit être maîtrisée. **RG-ID-INC-19-049** Les journaux doivent être structurés. **RG-ID-INC-19-050** La corrélation doit être propagée. **RG-ID-INC-19-051** Les opérations distribuées doivent être traçables. **RG-ID-INC-19-052** Le contexte de traçage doit être standardisé. **RG-ID-INC-19-053** Les signaux d'observabilité doivent être rapprochables. **RG-ID-INC-19-054** Les traces ne doivent contenir aucun secret. **RG-ID-INC-19-055** La collecte Prometheus doit être sécurisée. 

**RG-ID-INC-19-056** Les tableaux de bord doivent être exploitables. **RG-ID-INC-19-057** Les anomalies critiques doivent déclencher des alertes. **RG-ID-INC-19-058** Les violations de SLO doivent être détectables. **RG-ID-INC-19-059** Les dépendances doivent être supervisées. 

**RG-ID-INC-19-060** Les incidents doivent disposer de procédures. 

### **Critères d’acceptation** 

**CA-ID-INC-19-001** Compilation de référence réussie. **CA-ID-INC-19-002** Matrice de compatibilité vérifiée. **CA-ID-INC-19-003** Rapport d'exécution disponible. **CA-ID-INC-19-004** Registre de baseline disponible. **CA-ID-INC-19-005** Rapport JaCoCo généré. **CA-ID-INC-19-006** Versions et commit identifiés. **CA-ID-INC-19-007** Tests unitaires réussis. **CA-ID-INC-19-008** Tests négatifs réussis. **CA-ID-INC-19-009** Scénarios critiques validés. **CA-ID-INC-19-010** Pipeline en échec sous le seuil. **CA-ID-INC-19-011** Spotless réussi. **CA-ID-INC-19-012** Tests d'architecture réussis. **CA-ID-INC-19-013** Tests Testcontainers réussis. **CA-ID-INC-19-014** Mise à niveau validée. **CA-ID-INC-19-015** Tests Outbox et Inbox réussis. **CA-ID-INC-19-016** Tests Keycloak réel réussis. **CA-ID-INC-19-017** Tests interservices réussis. **CA-ID-INC-19-018** Tests de concurrence réussis. **CA-ID-INC-19-019** Tests JWT réussis. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-19-020** Accès non autorisés refusés. 

**CA-ID-INC-19-021** Fail-closed démontré. **CA-ID-INC-19-022** Challenges vérifiés. **CA-ID-INC-19-023** Récupération, MFA et fédération validées. **CA-ID-INC-19-024** Tests de contournement réussis. **CA-ID-INC-19-025** Liens exigences-tests disponibles. **CA-ID-INC-19-026** Non-régression démontrée. **CA-ID-INC-19-027** E2E applicables réussis. **CA-ID-INC-19-028** Sélection de tests justifiée. **CA-ID-INC-19-029** Absence de données réelles non autorisées. **CA-ID-INC-19-030** Rapports structurés disponibles. **CA-ID-INC-19-031** Absence de duplication injustifiée. **CA-ID-INC-19-032** Catalogue approuvé. **CA-ID-INC-19-033** Modification ordinaire refusée. **CA-ID-INC-19-034** Traces obligatoires présentes. **CA-ID-INC-19-035** Audit conservé après rollback. **CA-ID-INC-19-036** Corrélation vérifiée. **CA-ID-INC-19-037** Schémas et allowlists validés. **CA-ID-INC-19-038** Tests de filtrage réussis. **CA-ID-INC-19-039** Politiques appliquées. **CA-ID-INC-19-040** Tests de purge réussis. **CA-ID-INC-19-041** Accès illégitime refusé. **CA-ID-INC-19-042** Contrôles documentés et approuvés. **CA-ID-INC-19-043** Compatibilité de collecte vérifiée. **CA-ID-INC-19-044** Métriques disponibles. **CA-ID-INC-19-045** Indicateurs disponibles. **CA-ID-INC-19-046** Backlog et âge observables. **CA-ID-INC-19-047** Indicateur de propagation disponible. **CA-ID-INC-19-048** Aucun label interdit. **CA-ID-INC-19-049** Format validé. **CA-ID-INC-19-050** Identifiant retrouvé de bout en bout. **CA-ID-INC-19-051** Traces exploitables disponibles. **CA-ID-INC-19-052** Propagation W3C vérifiée. **CA-ID-INC-19-053** Diagnostic corrélé démontré. **CA-ID-INC-19-054** Contrôles de confidentialité réussis. **CA-ID-INC-19-055** Collecte autorisée et accès illégitime refusé. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-19-056** Tableaux de bord validés. 

**CA-ID-INC-19-057** Alertes de test reçues. **CA-ID-INC-19-058** Calcul et alerte vérifiés. **CA-ID-INC-19-059** Panne simulée détectée. **CA-ID-INC-19-060** Runbooks validés. 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **32 — Industrialisation et continuité opérationnelle** 

LOT-ID-20 • Source : Texte collé(1).txt • Statut : spécifications historiques, conformité non démontrée. 

### **Exigences incrémentales** 

**ASP-ID-INC-20-001** Imposer l'activation explicite d'un profil Spring. | FIX **ASP-ID-INC-20-002** Séparer les configurations local, test, staging et prod. | EXTEND **ASP-ID-INC-20-003** Externaliser les paramètres dépendant des environnements. | EXTEND **ASP-ID-INC-20-004** Valider les paramètres indispensables au démarrage. | EXTEND **ASP-ID-INC-20-005** Supprimer les valeurs de production implicites dangereuses. | FIX **ASP-ID-INC-20-006** Documenter les variables d'environnement et leurs contraintes. | BUILD **ASP-ID-INC-20-007** Interdire les secrets dans le code et les contrats. | VERIFY **ASP-ID-INC-20-008** Utiliser des secrets isolés par environnement. | EXTEND **ASP-ID-INC-20-009** Sécuriser les identifiants techniques interservices. | EXTEND **ASP-ID-INC-20-010** Formaliser la rotation des secrets techniques. | BUILD **ASP-ID-INC-20-011** Détecter automatiquement les secrets accidentellement versionnés. | BUILD **ASP-ID-INC-20-012** Prévoir la révocation des secrets compromis. | BUILD **ASP-ID-INC-20-013** Introduire un pipeline GitHub Actions reproductible. | BUILD **ASP-ID-INC-20-014** Exécuter les contrôles de compilation et formatage. | BUILD **ASP-ID-INC-20-015** Exécuter les tests unitaires et d'intégration applicables. | BUILD **ASP-ID-INC-20-016** Intégrer les seuils de couverture bloquants. | BUILD **ASP-ID-INC-20-017** Intégrer les validations contractuelles. | BUILD **ASP-ID-INC-20-018** Bloquer les fusions non conformes. | BUILD **ASP-ID-INC-20-019** Analyser les dépendances Maven. | BUILD **ASP-ID-INC-20-020** Détecter les vulnérabilités du code et des configurations. | BUILD **ASP-ID-INC-20-021** Analyser les images conteneurisées. | BUILD **ASP-ID-INC-20-022** Générer une nomenclature logicielle SBOM. | BUILD **ASP-ID-INC-20-023** Gouverner les exceptions temporaires de sécurité. | BUILD **ASP-ID-INC-20-024** Assurer la traçabilité des artefacts livrés. | BUILD **ASP-ID-INC-20-025** Produire une image Docker d'Identity Service. | BUILD **ASP-ID-INC-20-026** Optimiser et sécuriser l'image d'exécution. | BUILD **ASP-ID-INC-20-027** Exécuter le conteneur avec des privilèges minimaux. | BUILD **ASP-ID-INC-20-028** Compléter l'environnement Docker Compose intégré. | EXTEND **ASP-ID-INC-20-029** Configurer les contrôles de santé et de disponibilité. | EXTEND **ASP-ID-INC-20-030** Garantir un arrêt gracieux du service. | VERIFY **ASP-ID-INC-20-031** Versionner les artefacts et configurations de livraison. | BUILD **ASP-ID-INC-20-032** Définir une procédure de déploiement reproductible. | BUILD **ASP-ID-INC-20-033** Exécuter les migrations de manière contrôlée. | EXTEND Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**ASP-ID-INC-20-034** Exécuter les smoke tests après déploiement. | BUILD **ASP-ID-INC-20-035** Définir une stratégie de rollback compatible avec les données. | BUILD **ASP-ID-INC-20-036** Protéger les déploiements de production par des validations explicites. | BUILD **ASP-ID-INC-20-037** Formaliser les objectifs de performance des opérations critiques. | BUILD **ASP-ID-INC-20-038** Établir une baseline de latence et de débit. | BUILD **ASP-ID-INC-20-039** Exécuter les tests de charge représentatifs du MVP. | BUILD **ASP-ID-INC-20-040** Optimiser les requêtes PostgreSQL critiques. | VERIFY **ASP-ID-INC-20-041** Dimensionner les pools de connexions et workers. | EXTEND **ASP-ID-INC-20-042** Vérifier la stabilité sous charge prolongée. | BUILD **ASP-ID-INC-20-043** Mesurer la disponibilité réelle des parcours protégés. | BUILD **ASP-ID-INC-20-044** Définir les budgets d'erreur et objectifs de service. | BUILD **ASP-ID-INC-20-045** Vérifier la résilience aux pannes des dépendances. | BUILD **ASP-ID-INC-20-046** Garantir le redémarrage contrôlé des traitements asynchrones. | EXTEND **ASP-ID-INC-20-047** Préparer la compatibilité avec plusieurs instances applicatives. | EXTEND **ASP-ID-INC-20-048** Préserver le fail-closed lors des incidents et redémarrages. | VERIFY **ASP-ID-INC-20-049** Formaliser les objectifs RPO et RTO par composant. | BUILD **ASP-ID-INC-20-050** Mettre en place des sauvegardes PostgreSQL automatisées. | BUILD **ASP-ID-INC-20-051** Prévoir la restauration à un instant donné par PITR. | BUILD **ASP-ID-INC-20-052** Chiffrer et isoler les sauvegardes. | BUILD **ASP-ID-INC-20-053** Exécuter des exercices réguliers de restauration. | BUILD **ASP-ID-INC-20-054** Empêcher la résurrection des comptes supprimés et accès révoqués. | BUILD **ASP-ID-INC-20-055** Documenter les procédures d'installation et d'exploitation. | BUILD **ASP-ID-INC-20-056** Formaliser les procédures de gestion des incidents. | BUILD **ASP-ID-INC-20-057** Formaliser les procédures de mise à jour des dépendances. | BUILD **ASP-ID-INC-20-058** Documenter les procédures de reprise après sinistre. | BUILD **ASP-ID-INC-20-059** Maintenir un registre des risques et dettes techniques. | BUILD **ASP-ID-INC-20-060** Associer chaque livraison aux preuves de conformité applicables. | BUILD 

### **Règles de gestion** 

**RG-ID-INC-20-001** Le profil doit être explicite. 

**RG-ID-INC-20-002** Les environnements doivent être séparés. **RG-ID-INC-20-003** Les paramètres variables doivent être externalisés. **RG-ID-INC-20-004** Les paramètres critiques doivent être validés. **RG-ID-INC-20-005** Les valeurs implicites dangereuses sont interdites. **RG-ID-INC-20-006** Les variables doivent être documentées. **RG-ID-INC-20-007** Les secrets ne doivent pas être versionnés. **RG-ID-INC-20-008** Les secrets doivent être isolés par environnement. Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-20-009** Les identifiants techniques doivent être protégés. **RG-ID-INC-20-010** Les secrets doivent être renouvelables. **RG-ID-INC-20-011** Les fuites de secrets doivent être détectées. **RG-ID-INC-20-012** Les secrets compromis doivent être révocables. **RG-ID-INC-20-013** Le pipeline doit être reproductible. **RG-ID-INC-20-014** Compilation et formatage doivent être contrôlés. **RG-ID-INC-20-015** Les tests applicables doivent être exécutés. **RG-ID-INC-20-016** La couverture doit conditionner la livraison. **RG-ID-INC-20-017** Les contrats doivent être validés. **RG-ID-INC-20-018** Les fusions non conformes doivent être interdites. **RG-ID-INC-20-019** Les dépendances doivent être analysées. **RG-ID-INC-20-020** Le code et les configurations doivent être analysés. **RG-ID-INC-20-021** Les images doivent être analysées. **RG-ID-INC-20-022** Une SBOM doit accompagner les livraisons. **RG-ID-INC-20-023** Les exceptions doivent être limitées. **RG-ID-INC-20-024** Les artefacts doivent être traçables. **RG-ID-INC-20-025** Une image Docker doit être disponible. **RG-ID-INC-20-026** L'image doit être sécurisée. **RG-ID-INC-20-027** Les privilèges doivent être minimaux. **RG-ID-INC-20-028** L'environnement intégré doit être reproductible. **RG-ID-INC-20-029** Les contrôles de santé doivent être fiables. **RG-ID-INC-20-030** L'arrêt doit être gracieux. **RG-ID-INC-20-031** Les versions doivent être identifiables. **RG-ID-INC-20-032** Le déploiement doit être reproductible. **RG-ID-INC-20-033** Les migrations doivent être contrôlées. **RG-ID-INC-20-034** Chaque déploiement doit être vérifié. **RG-ID-INC-20-035** Le retour arrière doit préserver l'intégrité. **RG-ID-INC-20-036** La production doit être protégée. **RG-ID-INC-20-037** Les objectifs de performance doivent être mesurables. **RG-ID-INC-20-038** Une baseline de performance doit exister. **RG-ID-INC-20-039** La charge MVP doit être supportée. **RG-ID-INC-20-040** Les requêtes critiques doivent être évaluées. **RG-ID-INC-20-041** Les pools doivent être dimensionnés. **RG-ID-INC-20-042** Le service doit rester stable sous charge. **RG-ID-INC-20-043** La disponibilité doit être mesurée. **RG-ID-INC-20-044** Le budget d'erreur doit être défini. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**RG-ID-INC-20-045** Les pannes doivent être maîtrisées. 

**RG-ID-INC-20-046** Les traitements interrompus doivent être récupérables. **RG-ID-INC-20-047** Plusieurs instances ne doivent pas créer d'incohérences. **RG-ID-INC-20-048** Le fail-closed doit survivre aux incidents. **RG-ID-INC-20-049** Les objectifs de reprise doivent être définis. **RG-ID-INC-20-050** Les sauvegardes doivent être automatisées. **RG-ID-INC-20-051** La restauration PITR doit être possible. **RG-ID-INC-20-052** Les sauvegardes doivent être protégées. **RG-ID-INC-20-053** Les restaurations doivent être exercées. **RG-ID-INC-20-054** La résurrection des accès doit être empêchée. **RG-ID-INC-20-055** L'installation doit être documentée. 

**RG-ID-INC-20-056** Les incidents doivent être gouvernés. 

**RG-ID-INC-20-057** Les dépendances doivent être maintenues. **RG-ID-INC-20-058** La reprise après sinistre doit être documentée. 

**RG-ID-INC-20-059** Les risques doivent être suivis. 

**RG-ID-INC-20-060** Les livraisons doivent être justifiées par des preuves. 

### **Critères d’acceptation** 

**CA-ID-INC-20-001** Démarrage sans profil refusé. 

**CA-ID-INC-20-002** Configurations isolées. 

**CA-ID-INC-20-003** Configuration injectée correctement. 

**CA-ID-INC-20-004** Configuration invalide refusée. **CA-ID-INC-20-005** Contrôle de configuration réussi. **CA-ID-INC-20-006** Catalogue disponible. 

**CA-ID-INC-20-007** Analyse sans secret détecté. **CA-ID-INC-20-008** Isolation démontrée. 

**CA-ID-INC-20-009** Contrôles réussis. **CA-ID-INC-20-010** Rotation testée. **CA-ID-INC-20-011** Pipeline bloqué par un secret de test. **CA-ID-INC-20-012** Procédure validée. **CA-ID-INC-20-013** Exécution CI réussie. **CA-ID-INC-20-014** Contrôles réussis. **CA-ID-INC-20-015** Rapports CI disponibles. **CA-ID-INC-20-016** Seuil insuffisant bloqué. **CA-ID-INC-20-017** Rupture non autorisée bloquée. **CA-ID-INC-20-018** Protection GitHub vérifiée. 

**CA-ID-INC-20-019** Rapport disponible. Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

**CA-ID-INC-20-020** Contrôles de sécurité réussis. 

**CA-ID-INC-20-021** Rapport de scan disponible. 

**CA-ID-INC-20-022** SBOM générée. **CA-ID-INC-20-023** Registre d'exceptions contrôlé. **CA-ID-INC-20-024** Commit et image associés. 

**CA-ID-INC-20-025** Image construite et démarrée. 

**CA-ID-INC-20-026** Contrôles de durcissement réussis. 

**CA-ID-INC-20-027** Exécution non-root démontrée. **CA-ID-INC-20-028** Docker Compose opérationnel. **CA-ID-INC-20-029** Probes testées. 

**CA-ID-INC-20-030** Traitements repris sans incohérence. 

**CA-ID-INC-20-031** Artefacts versionnés. 

**CA-ID-INC-20-032** Procédure exécutée avec succès. 

**CA-ID-INC-20-033** Migration validée. 

**CA-ID-INC-20-034** Smoke tests réussis. 

**CA-ID-INC-20-035** Exercice de rollback réussi. 

**CA-ID-INC-20-036** Approbation obligatoire vérifiée. 

**CA-ID-INC-20-037** Catalogue SLO disponible. 

**CA-ID-INC-20-038** Rapport de mesure disponible. **CA-ID-INC-20-039** Test nominal réussi. **CA-ID-INC-20-040** Analyse PostgreSQL disponible. **CA-ID-INC-20-041** Absence de saturation nominale. 

**CA-ID-INC-20-042** Test prolongé réussi. 

**CA-ID-INC-20-043** SLI calculable. 

**CA-ID-INC-20-044** Suivi opérationnel disponible. 

**CA-ID-INC-20-045** Tests de résilience réussis. 

**CA-ID-INC-20-046** Reprise démontrée. 

**CA-ID-INC-20-047** Tests multi-instance réussis. **CA-ID-INC-20-048** Aucun accès permissif observé. **CA-ID-INC-20-049** RPO/RTO approuvés. **CA-ID-INC-20-050** Sauvegarde réussie. 

**CA-ID-INC-20-051** Restauration vérifiée. 

**CA-ID-INC-20-052** Chiffrement et accès vérifiés. 

**CA-ID-INC-20-053** Rapport de restauration disponible. **CA-ID-INC-20-054** Tests anti-résurrection réussis. 

**CA-ID-INC-20-055** Installation reproductible. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW **CA-ID-INC-20-056** Procédures validées. 

**CA-ID-INC-20-057** Procédure de mise à jour disponible. **CA-ID-INC-20-058** Exercice complet validé. 

**CA-ID-INC-20-059** Registre actualisé. 

**CA-ID-INC-20-060** Dossier de conformité disponible. 

### **Validation et non-régression** 

Inspecter les composants existants, conserver les contrats compatibles, documenter les écarts et exécuter les tests applicables avant livraison. Les correspondances individuelles et les preuves restent à établir dans le référentiel. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **33 — Priorisation et planification des incréments** 

Extrait de référence : Texte collé(1).txt, lignes 15345–15470. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

Technique | flyway, outbox, inbox, rest 

Qualité | security-critical, non-regression Dépendance | external-dependency, contract-first 

Investigation | poc, spike 

#### 12. Backlog directeur de réalisation 

Je propose un premier découpage en 80 unités de travail directrices, regroupées dans les huit incréments. 

Ces unités ne constituent pas encore 80 tickets Jira définitifs. Certaines pourront être subdivisées après inspection du code et estimation. 

#### 12.1. INC-01 — Sécurité 

Référence | Travail | Priorité 

WP-ID-001 | Établir la baseline technique et de sécurité | P0 WP-ID-002 | Versionner la gouvernance Keycloak | P0 WP-ID-003 | Sécuriser les configurations et clients OIDC | P0 WP-ID-004 | Renforcer la validation JWT locale | P0 WP-ID-005 | Normaliser les audiences et catégories de jetons | P0 WP-ID-006 | Faire évoluer le contrat de décision Security | P0 WP-ID-007 | Généraliser l'évaluation centralisée | P0 WP-ID-008 | Implémenter l'authentification interservices hybride | P0 WP-ID-009 | Mutualiser la résilience fail-closed | P0 WP-ID-010 | Classifier et sécuriser les endpoints | P0 WP-ID-011 | Sécuriser les exemptions et prévenir les récursions | P0 WP-ID-012 | Valider les fondations de sécurité | P0 12.2. INC-02 — Identité et profil 

Référence | Travail | Priorité 

WP-ID-013 | Consolider le catalogue des attributs | P0 WP-ID-014 | Formaliser la propriété et les permissions | P0 WP-ID-015 | Faire évoluer le modèle user_identity | P1 WP-ID-016 | Introduire le username indépendant | P1 WP-ID-017 | Renforcer le provisionnement idempotent | P1 WP-ID-018 | Compléter l'activation et la vérification | P1 WP-ID-019 | Harmoniser la validation des profils | P1 WP-ID-020 | Préserver les modules et données existants | P0 WP-ID-021 | Valider les migrations et le provisionnement | P1 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

12.3. INC-03 — Synchronisation 

Référence | Travail | Priorité 

WP-ID-022 | Évaluer et étendre account_operation | P0 WP-ID-023 | Implémenter l'atomicité Outbox | P0 WP-ID-024 | Introduire l'Inbox persistante | P0 WP-ID-025 | Normaliser les événements Keycloak | P1 WP-ID-026 | Développer l'Event Listener SPI | P1 WP-ID-027 | Étendre le polling natif | P1 WP-ID-028 | Implémenter la déduplication | P0 WP-ID-029 | Mutualiser les reprises et workers | P1 WP-ID-030 | Introduire la réconciliation | P1 WP-ID-031 | Étendre les projections de sessions | P1 WP-ID-032 | Implémenter la révocation Security First | P0 WP-ID-033 | Valider la concurrence et les pannes | P1 

12.4. INC-04 — Protection avancée 

Référence | Travail | Priorité 

WP-ID-034 | Formaliser les opérations sensibles | P1 WP-ID-035 | Implémenter les challenges de sécurité | P1 WP-ID-036 | Intégrer la réauthentification Keycloak | P1 WP-ID-037 | Intégrer le Step-Up | P1 WP-ID-038 | Sécuriser les preuves critiques | P1 WP-ID-039 | Corriger le changement d'email | P1 WP-ID-040 | Intégrer la récupération native | P1 WP-ID-041 | Introduire la récupération assistée | P2 WP-ID-042 | Appliquer la protection post-récupération | P1 WP-ID-043 | Appliquer le MFA des comptes privilégiés | P1 WP-ID-044 | Gérer les facteurs et leur révocation | P1 WP-ID-045 | Intégrer les facteurs supplémentaires | P2 WP-ID-046 | Intégrer Google et le linking sécurisé | P1 WP-ID-047 | Prévenir les contournements natifs | P0 

Les contrôles critiques de WP-ID-047 devront être traités avant l'activation des parcours concernés, et non systématiquement en dernier. 

12.5. INC-05 — Cycle de vie 

Référence | Travail | Priorité 

WP-ID-048 | Étendre le modèle d'états des comptes | P0 WP-ID-049 | Renforcer les transitions et la concurrence | P0 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW WP-ID-050 | Appliquer les restrictions Security First | P0 

WP-ID-051 | Compléter la désactivation et la réactivation | P1 WP-ID-052 | Introduire les notifications d'inactivité | P2 WP-ID-053 | Intégrer la gouvernance Owner | P1 WP-ID-054 | Implémenter la Saga de suppression | P1 WP-ID-055 | Implémenter la restauration sécurisée | P1 WP-ID-056 | Appliquer les politiques d'effacement | P1 WP-ID-057 | Valider les opérations irréversibles | P1 

12.6. INC-06 — Contrats 

Référence | Travail | Priorité 

WP-ID-058 | Consolider les contrats existants | P0 WP-ID-059 | Harmoniser les DTO et validations | P1 WP-ID-060 | Introduire progressivement RFC 9457 | P1 WP-ID-061 | Harmoniser les interfaces internes | P0 WP-ID-062 | Versionner les schémas événementiels | P1 WP-ID-063 | Préserver la compatibilité Frontend | P1 WP-ID-064 | Automatiser les tests contractuels | P0 

12.7. INC-07 — Qualité et observabilité 

Référence | Travail | Priorité 

WP-ID-065 | Consolider le patrimoine de tests | P0 WP-ID-066 | Introduire les seuils de couverture | P0 WP-ID-067 | Renforcer les tests réels et E2E | P1 WP-ID-068 | Renforcer l'intégrité du module Audit | P1 WP-ID-069 | Appliquer les politiques de conservation | P1 WP-ID-070 | Étendre les métriques et traces | P1 WP-ID-071 | Construire la supervision et les alertes | P1 WP-ID-072 | Consolider les preuves de validation | P1 

12.8. INC-08 — Industrialisation 

Référence | Travail | Priorité 

WP-ID-073 | Sécuriser les profils et secrets | P0 WP-ID-074 | Introduire GitHub Actions et Quality Gates | P0 WP-ID-075 | Sécuriser la chaîne logicielle | P1 WP-ID-076 | Conteneuriser le service | P1 WP-ID-077 | Formaliser les déploiements et migrations | P1 WP-ID-078 | Mesurer la performance et la disponibilité | P1 WP-ID-079 | Implémenter les sauvegardes et PITR | P1 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW WP-ID-080 | Valider la restauration et l'anti-résurrection | P1 

#### 12.9. Répartition du backlog directeur 

0481216INC-01INC-02INC-03INC-04INC-05INC-06INC-07INC-08 

Priorité | Unités de travail 

P0 | 30 P1 | 47 P2 | 3 P3 | 0 

Total | 80 

Cette répartition concerne les unités directrices, et non la priorité individuelle des 488 exigences. Les extensions P3 seront détaillées dans le backlog ultérieur. 

13. Planification prévisionnelle des sprints 

#### 13.1. Hypothèses 

En l'absence de vélocité mesurée, de résultats de compilation et d'estimations détaillées, il serait prématuré de fixer une date définitive de livraison. 

Je propose néanmoins un scénario de planification de référence sur 16 sprints de deux semaines, à utiliser comme hypothèse initiale. Ce scénario concerne principalement Identity Service. Les travaux complémentaires nécessaires dans Security Service et Project Management Service devront être intégrés à ta capacité globale. 

#### 13.2. Roadmap prévisionnelle 

Roadmap indicative — 16 sprints 

Chantier 

1 2 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **34 — Gouvernance du développement assisté par IA** 

Extrait de référence : Texte collé(1).txt, lignes 5960–5990. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

Je propose d'intégrer au début du PRD un ensemble d'instructions normatives destinées aux agents de développement. 

Référence | Instruction 

DEV-AI-01 | Inspecter le code existant avant toute implémentation. 

DEV-AI-02 | Identifier les classes, services, repositories et migrations réutilisables. 

DEV-AI-03 | Ne pas recréer une fonctionnalité existante sans justification. 

DEV-AI-04 | Respecter l'organisation actuelle des modules. 

DEV-AI-05 | Ne pas modifier les migrations Flyway déjà appliquées. 

DEV-AI-06 | Ne pas supprimer un endpoint existant sans stratégie de compatibilité. 

DEV-AI-07 | Ne pas introduire de dépendance technique sans justification. 

DEV-AI-08 | Ne pas contourner les contrôles de sécurité pour faire passer les tests. 

DEV-AI-09 | Ne pas stocker de secrets dans le code ou les configurations versionnées. 

DEV-AI-10 | Ne pas accéder directement aux bases des autres microservices. 

DEV-AI-11 | Ne pas inventer les contrats d'un autre microservice. 

DEV-AI-12 | Ne pas introduire de mécanisme concurrent à Keycloak pour les credentials. 

DEV-AI-13 | Respecter les décisions architecturales validées. 

DEV-AI-14 | Traiter les paramètres TBD comme des points ouverts. 

DEV-AI-15 | Ajouter les tests associés à chaque évolution. 

DEV-AI-16 | Exécuter les tests de non-régression pertinents. 

DEV-AI-17 | Maintenir la documentation OpenAPI à jour. 

DEV-AI-18 | Signaler les contradictions entre le PRD et le code. 

DEV-AI-19 | Produire des modifications limitées au périmètre de l'incrément. 

DEV-AI-20 | Ne pas déclarer une fonctionnalité terminée sans preuve de validation. 

13.1. Workflow d'implémentation 

1. Analyser l'exigence 

Identifier les objectifs, règles et critères d'acceptation. 

2. Inspecter l'existant 

Identifier les composants réutilisables et les risques de régression. 

3. Établir le plan de modification 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **35 — Stratégie de validation et conditions de livraison** 

Extrait de référence : Texte collé(1).txt, lignes 17000–17124. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

Gouvernance des versions | Globale | Fragmentée | Coordonnée 

Contrats techniques | Intégrés | Séparés | Versionnés 

Préservation du patrimoine | Documentaire | Par module | Différentielle 

Contrôles de publication | Globaux | Par document | Transversaux 

Distribution | Fichier unique | Plusieurs fichiers | Package complet 

Je recommande l'option C — Référentiel documentaire hybride, normatif, traçable et exploitable. 

Elle répond à notre objectif de produire un PRD suffisamment détaillé pour piloter le développement restant, tout en facilitant son utilisation dans IntelliJ, GitHub, Jira et les outils de développement assisté par IA. 

Validation du référentiel documentaire 

Option A — Document monolithique 

Option B — Documentation entièrement modulaire 

Option C — Référentiel hybride, normatif, traçable et exploitable (recommandée) 

20 paramètres complémentaires proposés 

1. Architecture documentaire 

PRD principal et annexes spécialisées 

HYBRID_STRUCTURED 

2. Document principal 

Document Word normatif et modifiable 

DOCX_NORMATIVE 

3. Diffusion 

Version PDF complémentaire 

PDF_COMPANION 

#### 4. Annexes 

Catalogues et registres spécialisés 

SPECIALIZED_REFERENTIALS 

#### 5. Identification 

Identifiants stables et alias historiques 

STABLE_WITH_ALIASES 

#### 6. Traçabilité 

Rapprochement individuel exhaustif 

BIDIRECTIONAL_EXHAUSTIVE 

#### 7. Autorité documentaire 

Hiérarchie des sources normatives 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

NORMATIVE_HIERARCHY 

#### 8. Qualification 

Obligations, candidats et informations distingués 

EXPLICIT_CONTENT_STATUS 

#### 9. Patrimoine 

Baseline et préservation du service existant 

DIFFERENTIAL_BASELINE 

10. Modèle de données Dictionnaire de données incrémental 

INCREMENTAL_DICTIONARY 

11. Diagrammes Diagrammes autonomes et modifiables 

STANDALONE_PLANTUML 

12. Contrats 

Contrats versionnés par leurs producteurs 

PRODUCER_OWNED_VERSIONED 

13. Décisions 

Registre des décisions architecturales 

ADR_REGISTER 

14. Paramètres 

Séparation des valeurs validées et candidates 

VALIDATED_CANDIDATE_SEPARATION 

15. POC 

Registre canonique et traçable 

CANONICAL_TRACEABLE_REGISTER 

16. Validation 

Validation fondée sur des preuves 

EVIDENCE_BASED 

17. Versionnement 

Versions de référence contrôlées 

CONTROLLED_BASELINE 

18. Développement IA Instructions IA normatives 

NORMATIVE_AGENT_GUIDANCE 

19. Publication 

Contrôles documentaires bloquants 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

DOCUMENTARY_BLOCKING_GATES 

20. Distribution 

Package ZIP complet 

FULL_PACKAGE 

Valider l'option C et passer à l'étape 12 

34. Conclusion générale de l'étape 11 11.1 — Structure et conventions du PRD 

#### Validée 

11.2 — Préservation du patrimoine 

Validée 

11.3 — Fondations de sécurité 

#### Validée 

11.4 — Identité et synchronisation 

#### Validée 

11.5 — Protection avancée des comptes 

Validée 

11.6 — Cycle de vie des comptes 

#### Validée 

11.7 — Interfaces et contrats 

Validée 

11.8 — Qualité et industrialisation 

#### Validée 

11.9 — Consolidation et planification 

Validée 

11.10 — Référentiel documentaire définitif 

Formalisée, en attente de validation 

Étape 12 — Production du PRD final 

#### Prochaine étape 

Après validation de cette dernière sous-étape, nous pourrons passer à la production effective du référentiel documentaire. 

Le livrable principal devra être un PRD incrémental détaillé, autonome, normatif et directement exploitable pour la réalisation technique d'ASPEN Identity Service, accompagné des annexes nécessaires. 

Il devra respecter notre orientation fondamentale depuis le début de l'analyse différentielle : 

Préserver ce qui fonctionne, corriger ce qui est défaillant, compléter ce qui est incomplet, développer ce qui manque et démontrer la conformité de chaque évolution. 

Je valide l'option C pour l'étape 11.10 : référentiel documentaire hybride, normatif, traçable et exploitable. Paramètres : Architecture documentaire = HYBRID_STRUCTURED, Document principal = 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

DOCX_NORMATIVE, Diffusion = PDF_COMPANION, Annexes = SPECIALIZED_REFERENTIALS, Identification = STABLE_WITH_ALIASES, Traçabilité = BIDIRECTIONAL_EXHAUSTIVE, Autorité documentaire = NORMATIVE_HIERARCHY, Qualification = EXPLICIT_CONTENT_STATUS, Patrimoine = DIFFERENTIAL_BASELINE, Modèle de données = INCREMENTAL_DICTIONARY, Diagrammes = STANDALONE_PLANTUML, Contrats = PRODUCER_OWNED_VERSIONED, Décisions = ADR_REGISTER, Paramètres = VALIDATED_CANDIDATE_SEPARATION, POC = CANONICAL_TRACEABLE_REGISTER, Validation = EVIDENCE_BASED, Versionnement = CONTROLLED_BASELINE, Développement IA = NORMATIVE_AGENT_GUIDANCE, Publication = DOCUMENTARY_BLOCKING_GATES, Distribution = FULL_PACKAGE. Je valide les huit parties et 36 chapitres du PRD, les 20 sections normalisées par lot, les 20 annexes, l'arborescence du package documentaire, les sept niveaux d'autorité, les six qualifications du contenu, les 15 feuilles de traçabilité, les 12 relations de traçabilité, les 28 diagrammes candidats, les 30 ADR directeurs, les 16 incohérences à examiner, les 20 familles de POC, les six fichiers d'instructions IA, les 10 étapes de gestion des changements, les 20 Quality Gates documentaires, les 20 principes structurants, les 30 règles documentaires, les 25 critères d'acceptation, les 20 conditions de Definition of Done documentaire, les 20 orientations AD-DOC-01 à AD-DOC-20 et les huit opérations de production finale, sous réserve de la récupération des sources historiques, de la déduplication individuelle exhaustive, de la cohérence des références, de l'inspection des dépendances externes et des validations applicables. Je valide la clôture de l'étape 11 de préparation documentaire. Passons à l'étape 12 : production du PRD incrémental final d'ASPEN Identity Service, au format Word, accompagné des annexes et du package documentaire complet. 

Référentiel incrémental • 15 décembre 2026 

ASPEN  /  IDENTITY SERVICE  /  DRAFT_FOR_REVIEW 

## **36 — Dépendances, risques, POC et points ouverts** 

Extrait de référence : Texte collé(1).txt, lignes 1018–1034. Les propositions contenues dans cet extrait ne sont pas automatiquement des paramètres définitifs. 

16. POC prioritaires 

Référence | Objectif 

POC-AD-ADV-01 | Vérifier les claims auth_time, acr et amr réellement disponibles 

POC-AD-ADV-02 | Vérifier les parcours OIDC de réauthentification POC-AD-ADV-03 | Vérifier le Step-up Authentication natif 

POC-AD-ADV-04 | Vérifier le changement d'email sans remplacement prématuré 

POC-AD-ADV-05 | Vérifier les restrictions de l'Account Console 

POC-AD-ADV-06 | Vérifier les liens de récupération et leur expiration 

POC-AD-ADV-07 | Vérifier la gestion native des codes de récupération 

POC-AD-ADV-08 | Vérifier l'enrôlement de plusieurs facteurs POC-AD-ADV-09 | Vérifier WebAuthn et passkeys POC-AD-ADV-10 | Vérifier le First Broker Login Flow Google 

POC-AD-ADV-11 | Vérifier la liaison sécurisée en cas de collision d'email 

POC-AD-ADV-12 | Vérifier plusieurs identités du même fournisseur 

Ces douze références constituent des rapprochements avec les POC précédemment définis. Elles ne représentent pas nécessairement douze expérimentations supplémentaires. 

Aucun de ces POC n'a été exécuté pendant cette analyse. 

Référentiel incrémental • 15 décembre 2026 


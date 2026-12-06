# Bonnes pratiques de développement backend 

Guide de référence pour concevoir, développer et exploiter des services backend fiables, sécurisés et maintenables. Chaque pratique est accompagnée de sa justification (le « pourquoi »), et des exemples sont donnés pour les projets Java Spring Boot. 

## 1. Architecture et organisation du code 

### **Principes** 

- **Séparation des responsabilités** : chaque couche a un rôle unique (contrôleur → service → repository). Les contrôleurs ne contiennent pas de logique métier ; les services ne connaissent pas HTTP. 

- **Organisation par module (par fonctionnalité)** plutôt que par type technique : un package par module métier contenant ses entités, DTO, contrôleurs, services, repositories et mappers. Les éléments transverses (configs, enums, exceptions) vivent dans des packages communs. 

- **Programmer contre des interfaces** : exposer une interface de service et une implémentation, pour faciliter les tests et le remplacement d'une implémentation. 

- **Ne jamais exposer les entités** : utiliser des DTO de requête et de réponse, avec un mapper dédié. 

**Pourquoi** : un code découpé par module reste lisible quand le projet grossit, limite le couplage et permet de faire évoluer ou d'extraire un module (vers un microservice par exemple) sans tout casser. Les DTO protègent le contrat d'API des changements du modèle de données. 

### **Exemple de structure** 

```
com.exemple.projet
├── configs/
├── enums/
├── common/exceptions/
└── utilisateur/
    ├── entities/
    ├── repository/
    ├── dto/ (request, response)
    ├── mapper/
    ├── service/ (interface + impl)
    └── controller/ (web, api)
```

Page 1 of 7 

## 2. Conception d'API REST 

- **Ressources au pluriel et noms, pas de verbes** : `GET /api/v1/utilisateurs/{id}` plutôt que `/getUtilisateur` . 

- **Utiliser correctement les verbes HTTP** : GET (lecture, sans effet de bord), POST (création), PUT (remplacement), PATCH (modification partielle), DELETE (suppression). 

- **Codes de statut cohérents** : 200, 201 (création), 204 (sans contenu), 400 (requête invalide), 401 (non authentifié), 403 (non autorisé), 404, 409 (conflit), 422, 500. 

- **Versionner l'API** ( `/api/v1/...` ) pour pouvoir évoluer sans casser les clients existants. 

- **Pagination, tri et filtrage** sur toutes les collections : ne jamais retourner une liste non bornée. 

- **Format d'erreur uniforme** : un même schéma JSON pour toutes les erreurs (code, message, détails, horodatage, identifiant de corrélation). 

- **Idempotence** : PUT et DELETE doivent pouvoir être rejoués sans effet supplémentaire ; prévoir une clé d'idempotence pour les POST sensibles (paiements). 

- **Documenter avec OpenAPI/Swagger** , généré à partir du code et tenu à jour. 

**Pourquoi** : une API prévisible réduit le temps d'intégration des clients, limite les malentendus entre équipes et évite les ruptures de compatibilité. 

## 3. Validation et gestion des erreurs 

- **Valider toutes les entrées en bordure du système** (Bean Validation : `@NotNull` , `@Size` , `@Email` , etc.) et ne jamais faire confiance au client. 

- **Gestion centralisée des exceptions** ( `@ControllerAdvice` / 

- `@RestControllerAdvice` ) qui traduit les exceptions métier en réponses HTTP 

- propres. 

- **Exceptions métier explicites** ( `RessourceIntrouvableException` , `ConflitMetierException` ) plutôt que des exceptions génériques. 

- **Ne jamais exposer de détails internes** (stack trace, requêtes SQL, noms de classes) dans les réponses d'erreur. 

**Échouer vite** : vérifier les préconditions au début des méthodes. 

**Pourquoi** : la validation à l'entrée protège l'intégrité des données et la sécurité ; la gestion centralisée évite la duplication et garantit des réponses homogènes. 

Page 2 of 7 

## 4. Sécurité 

- **Authentification et autorisation** : standards éprouvés (OAuth 2.0, OpenID Connect, JWT, Keycloak) ; ne jamais écrire sa propre cryptographie. 

- **Principe du moindre privilège** : contrôle d'accès par rôles ou permissions, vérifié côté serveur sur chaque endpoint ( `@PreAuthorize` ). 

- **JWT** : durée de vie courte pour le jeton d'accès, refresh token à rotation, signature vérifiée, algorithme explicitement imposé, aucune donnée sensible dans le payload. 

- **Mots de passe** : hachage avec un algorithme adaptatif (BCrypt, Argon2), jamais de stockage en clair ni de chiffrement réversible. 

- **Secrets hors du code** : variables d'environnement, gestionnaire de secrets (Vault, secrets Kubernetes) ; jamais de secret dans Git. 

- **HTTPS partout** (TLS), en-têtes de sécurité (HSTS, X-Content-Type-Options), CORS restreint aux origines nécessaires. 

- **Protection contre les attaques courantes (OWASP Top 10)** : injection SQL (requêtes paramétrées), XSS, CSRF selon le cas, SSRF, mauvaise configuration, composants vulnérables. 

- **Limitation de débit (rate limiting)** et protection contre la force brute sur les endpoints d'authentification. 

- **Audit des dépendances** régulier (OWASP Dependency-Check, Dependabot). 

**Pourquoi** : la sécurité se corrige très mal après coup. Les failles viennent le plus souvent de mauvaises configurations et d'entrées non validées, pas de cryptographie cassée. 

## 5. Base de données et persistance 

- **Migrations versionnées** (Flyway ou Liquibase) : le schéma évolue par scripts, jamais par modification manuelle en production. 

- **Transactions** : les placer au niveau de la couche service, les garder courtes, et bien définir ce qui doit être atomique. 

- **Éviter le problème N+1** : utiliser des jointures ( `JOIN FETCH` ), des entity graphs ou des projections ; surveiller les requêtes générées. 

- **Index** sur les colonnes utilisées en filtre, jointure et tri ; vérifier avec `EXPLAIN` . 

- **Pool de connexions** correctement dimensionné (HikariCP) ; ne pas laisser de connexions ouvertes. 

- **Contraintes d'intégrité en base** (clés étrangères, unicité, non nul) en plus de la validation applicative. 

- **Suppression logique** (soft delete) quand l'historique est nécessaire ; **audit** des créations/modifications (qui, quand). 

Page 3 of 7 

- **Verrouillage optimiste** ( `@Version` ) pour gérer les modifications concurrentes. **Sauvegardes testées** : une sauvegarde jamais restaurée n'est pas une sauvegarde. 

**Pourquoi** : la base de données est presque toujours le premier goulot d'étranglement et l'élément le plus difficile à corriger une fois en production. 

## 6. Qualité du code 

- **Nommage clair et cohérent** : les noms expriment l'intention ; éviter les abréviations obscures. 

- **Principes SOLID, DRY, KISS** : petites classes et méthodes, une seule raison de changer, pas de sur-ingénierie. 

- **Injection de dépendances par constructeur** (immuable, testable) plutôt que par champ. 

- **Immutabilité** quand c'est possible (records Java pour les DTO). 

- **Pas de logique métier dans les entités anémiques ou les contrôleurs** : elle appartient à la couche service ou au domaine. 

- **Analyse statique et formatage automatique** (Checkstyle, SonarQube, Spotless) intégrés au pipeline. 

- **Revue de code systématique** via pull requests, avec une checklist partagée. 

- **Gérer les** **`null` explicitement** ( `Optional` en retour, validations) pour éviter les `NullPointerException` . 

**Pourquoi** : on lit le code beaucoup plus souvent qu'on ne l'écrit. La cohérence réduit le coût de maintenance et le temps d'intégration des nouveaux développeurs. 

## 7. Tests 

- **Pyramide de tests** : beaucoup de tests unitaires rapides, un nombre raisonnable de tests d'intégration, peu de tests de bout en bout. 

- **Tests unitaires** : JUnit 5 et Mockito, qui isolent la logique métier. 

- **Tests d'intégration** avec une vraie base via **Testcontainers** plutôt qu'une base en mémoire différente de la production. 

- **Tests de contrat d'API** (MockMvc, RestAssured, Spring Cloud Contract) pour verrouiller le comportement exposé. 

- **Tests indépendants et déterministes** : pas d'ordre d'exécution imposé, pas de dépendance à l'horloge ou au réseau. 

- **Couverture comme indicateur, pas comme objectif** : tester les cas limites et les chemins d'erreur plutôt que viser un pourcentage. 

Page 4 of 7 

**Écrire un test qui reproduit chaque bug corrigé** pour éviter les régressions. 

**Pourquoi** : des tests fiables permettent de refactorer et de livrer souvent sans peur. Un test lent ou instable finit par être ignoré. 

## 8. Performance et scalabilité 

- **Mesurer avant d'optimiser** : profiler et s'appuyer sur des métriques (Prometheus, Grafana) plutôt que sur des intuitions. 

- **Cache** (Redis, Caffeine) pour les données lues souvent et rarement modifiées, avec une stratégie d'invalidation explicite et des TTL. 

- **Pagination et requêtes ciblées** : ne charger que les colonnes et les lignes nécessaires. **Traitements asynchrones** (files de messages, `@Async` , Kafka/RabbitMQ) pour les tâches longues ou non critiques. 

- **Services sans état (stateless)** pour permettre la montée en charge horizontale ; l'état va dans la base, le cache ou le jeton. 

- **Timeouts, retries avec backoff et circuit breakers** (Resilience4j) sur tous les appels externes. 

- **Compression et mise en cache HTTP** (ETag, Cache-Control) pour les réponses volumineuses. 

- **Tests de charge** (k6, Gatling, JMeter) avant les pics prévus. 

**Pourquoi** : l'optimisation prématurée complexifie le code sans bénéfice ; les mesures indiquent où se trouve réellement le problème. La résilience évite qu'une panne locale devienne une panne générale. 

## 9. Observabilité : logs, métriques, traces 

- **Logs structurés (JSON)** avec niveaux appropriés (ERROR, WARN, INFO, DEBUG) et **identifiant de corrélation** propagé entre services. 

- **Ne jamais journaliser de données sensibles** (mots de passe, jetons, données personnelles, numéros de carte). 

- **Métriques** : latence (percentiles p95/p99), débit, taux d'erreur, saturation (CPU, mémoire, pool de connexions) ; Spring Boot Actuator + Micrometer. 

- **Traçage distribué** (OpenTelemetry) pour suivre une requête à travers plusieurs services. 

- **Endpoints de santé** (liveness et readiness) pour l'orchestrateur. 

- **Alertes sur les symptômes** (taux d'erreur, latence) plutôt que sur les causes, avec des seuils qui évitent la fatigue d'alerte. 

Page 5 of 7 

**Pourquoi** : on ne peut pas corriger ce qu'on ne voit pas. Une bonne observabilité réduit fortement le temps de diagnostic en production. 

## 10. Configuration et environnements 

- **Externaliser la configuration** (principe des 12 facteurs) : même artefact pour tous les environnements, seule la configuration change. 

- **Profils par environnement** (dev, test, staging, prod) et **parité** entre eux. 

- **Valeurs par défaut sûres** et validation de la configuration au démarrage (échec rapide si une variable obligatoire manque). 

- **Feature flags** pour activer progressivement une fonctionnalité. 

## 11. CI/CD et déploiement 

- **Intégration continue** : à chaque commit, compilation, tests, analyse statique et scan de sécurité. 

- **Pipeline reproductible** : build unique, artefact immuable (image Docker) promu d'environnement en environnement. 

- **Conteneurisation** avec images minimales, utilisateur non root, versions figées. **Déploiements progressifs** (blue/green, canary, rolling) avec retour arrière rapide. **Infrastructure as code** (Terraform, Helm) versionnée dans Git. 

- **Gestion de versions Git** : branches courtes, commits atomiques avec messages explicites (Conventional Commits), pull requests relues. 

**Pourquoi** : livrer souvent, en petites étapes automatisées, réduit le risque de chaque livraison et accélère les retours. 

## 12. Documentation 

- **README à jour** : objectif, prérequis, lancement local, variables de configuration, commandes de test. 

- **Documentation d'architecture** : structure des modules, décisions importantes (ADR : Architecture Decision Records) et leur justification. 

- **API documentée** via OpenAPI, avec exemples de requêtes et de réponses. 

- **Commentaires qui expliquent le pourquoi** , pas le quoi : le code bien nommé explique déjà ce qu'il fait. 

- **Procédures d'exploitation (runbooks)** pour les incidents courants. 

Page 6 of 7 

## 13. Checklist rapide avant mise en production 

- Toutes les entrées sont validées et les erreurs gérées de façon uniforme 

- Authentification et autorisation vérifiées sur chaque endpoint 

- Aucun secret dans le code ou l'historique Git 

- Migrations de base testées et réversibles si possible 

- Index et requêtes critiques vérifiés (pas de N+1) 

- Tests unitaires et d'intégration au vert dans la CI 

- Logs, métriques et endpoints de santé en place 

- Timeouts et gestion des pannes des dépendances externes configurés 

- Sauvegarde et procédure de restauration validées 

- Documentation et procédure de retour arrière à jour 

## 14. Pour aller plus loin 

- OWASP Top 10 et OWASP ASVS (sécurité des applications) 

- The Twelve-Factor App (applications cloud natives) 

- _Clean Code_ et _Clean Architecture_ de Robert C. Martin 

- Documentation officielle Spring Boot (Actuator, Security, Data JPA) 

- Google SRE Book (fiabilité et observabilité) 

Page 7 of 7 


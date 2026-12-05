# Architecture des projets Java Spring Boot

Documentation de référence de l'organisation du code : structure par module,

responsabilités de chaque couche, règles de dépendance et conventions de nommage.

- 1. Principe général

Le projet est organisé par module fonctionnel (et non par couche technique). Chaque module est un package autonome nommé nom_module, qui regroupe tout ce qui lui est propre : accès aux données, logique métier, exposition web/API et conversions.

À côté des modules, des packages communs à tout le projet : configs et enums.

## Pourquoi ce choix ?

- Tout ce qui concerne une fonctionnalité se trouve au même endroit : on ouvre un seul package pour comprendre ou modifier un module.

- Les modules restent faiblement couplés : un module peut être retiré ou extrait en service séparé sans toucher aux autres.

- Le projet reste lisible quand il grossit (une organisation par couche donne des packages controllers ou services de plusieurs dizaines de classes).

- 2. Arborescence

Chaque nouveau module reprend exactement la même structure interne.

- 3. Packages communs

## 3.1 configs

Contient toute la configuration transversale du projet :

- sécurité (Spring Security, CORS, JWT le cas échéant) ;

- configuration web (MVC, convertisseurs, ressources statiques) ;


- documentation d'API (OpenAPI/Swagger) ;

- beans partagés, propriétés typées (@ConfigurationProperties), configuration de la persistance, de la planification, de l'asynchrone, etc.

Règle : une classe de configuration ne contient aucune logique métier et n'appartient à

aucun module.

## 3.2 enums

Contient les énumérations partagées par plusieurs modules (statuts, rôles, types, etc.). Règle : une énumération utilisée par un seul module peut rester dans ce module (par exemple dans entities). Dès qu'un second module en a besoin, elle est déplacée dans

enums.

## 4. Structure d'un module

## 4.1 entities

Classes annotées @Entity, qui représentent les tables de la base de données.

- Elles décrivent la persistance (colonnes, relations, contraintes) et rien d'autre.

- Elles ne sont jamais exposées directement aux clients (web ou API) : on passe par les DTOs.

## 4.2 repository

Interfaces Spring Data (JpaRepository, etc.) pour l'accès aux données.

- Elles contiennent les requêtes dérivées ou @Query propres au module.

- Elles ne sont appelées que par les services du module.

## 4.3 dtos

Objets de transfert de données, séparés en deux sous-packages :

- request : ce que le client envoie (création, modification, filtres). Porte les annotations de validation (@NotNull, @Size, @Valid...).

- response : ce que le serveur renvoie. N'expose que les champs utiles (jamais de mot de passe, d'identifiant interne sensible, etc.).

Séparer request et response permet de faire évoluer chaque sens indépendamment et

d'éviter les fuites de données.

## 4.4 controllers

Deux familles de contrôleurs, selon le type de consommateur :

- web : contrôleurs @Controller qui renvoient des vues (pages, formulaires, Thymeleaf, etc.).

- api : contrôleurs @RestController qui renvoient du JSON, sous un préfixe du type /api/....

Les contrôleurs ne contiennent aucune logique métier : ils reçoivent la requête, valident, appellent le service, puis retournent le résultat. Ils manipulent des DTOs, pas des entités.

## 4.5 mapper

Interface chargée de convertir entités ↔ DTOs (request vers entité, entité vers response).


- Écrite sous forme d'interface : l'implémentation est générée (par exemple avec MapStruct) plutôt qu'écrite à la main.

- Centralise les conversions : ni les contrôleurs ni les services ne font de copie champ par champ.

## 4.6 services

Contient la logique métier, avec une séparation contrat / implémentation :

- Interface service (ProduitService) : le contrat, c'est-à-dire la liste des opérations métier du module.

- Classe provider (ProduitServiceProvider, dans services/providers) : l'implémentation de l'interface, annotée @Service.

Les contrôleurs dépendent de l'interface, jamais de la classe provider. Cela facilite les tests (mock de l'interface), le remplacement d'une implémentation et le respect du principe d'inversion de dépendance.

C'est dans le provider que l'on place les transactions (@Transactional), les règles métier et l'orchestration entre repository et mapper.

## 5. Flux d'une requête

```
Client
│ requête (JSON ou formulaire)
Controller (web | api) ← valide le DTO request
│
Service (interface)
│
ServiceProvider ← logique métier, @Transactional
│
│ └── Mapper ← DTO ↔ entité
Repository ← accès base de données
│
Base de données
```

Le retour suit le chemin inverse : entité → mapper → DTO response → contrôleur → client.

## 6. Règles de dépendance

| Couche | Peut utiliser | Ne doit pas utiliser |
| --- | --- | --- |
| Controller | Service (interface), DTOs | Repository, entités directement |
| ServicePro | Repository, Mapper, entités, DTOs, | Controller |
| vider | enums |   |
| Mapper | Entités, DTOs | Service, Repository |
| Repository | Entités | Service, Controller, DTOs |


| Couche | Peut utiliser | Ne doit pas utiliser |
| --- | --- | --- |
| configs / | Rien du métier des modules | Les classes des modules (sauf |
| enums |   | besoin technique justifié) |

Règle d'or : les dépendances vont toujours du haut vers le bas (controller → service → repository), jamais en sens inverse.

Communication entre modules : un module ne doit pas appeler le repository d'un autre module. S'il a besoin de ses données, il passe par l'interface service de l'autre module.

## 7. Conventions de nommage

Pour un module produit :

| Élément | Convention | Exemple |
| --- | --- | --- |
| Package du | minuscules, singulier | produit |
| module |   |   |
| Entité | nom métier, singulier | Produit |
| Repository | <Entité>Repository | ProduitRepository |
| DTO request | <Entité><Action>Request | ProduitCreateRequest, |
|   |   | ProduitUpdateRequest |
| DTO | <Entité>Response | ProduitResponse |
| response |   |   |
| Mapper | <Entité>Mapper | ProduitMapper |
| Interface | <Entité>Service | ProduitService |
| service |   |   |
| Provider | <Entité>ServiceProvider | ProduitServiceProvider |
| Contrôleur | <Entité>Controller (package | ProduitController |
| web | web) |   |
| Contrôleur | <Entité>RestController | ProduitRestController |
| API | (package api) |   |
| Enum | nom métier, singulier | StatutCommande |
| commune |   |   |

Les deux contrôleurs ont des noms différents pour éviter les conflits de noms de beans Spring.


## 8. Squelette de code d'un module

```
// produit/services/ProduitService.java
public interface ProduitService {
ProduitResponse creer(ProduitCreateRequest request);
ProduitResponse trouverParId(Long id);
List<ProduitResponse> lister();
void supprimer(Long id);
}
// produit/services/providers/ProduitServiceProvider.java
@Service
@RequiredArgsConstructor
public class ProduitServiceProvider implements ProduitService {
private final ProduitRepository produitRepository;
private final ProduitMapper produitMapper;
@Override
@Transactional
public ProduitResponse creer(ProduitCreateRequest request) {
Produit produit = produitMapper.toEntity(request);
return produitMapper.toResponse(produitRepository.save(produit));
}
// autres méthodes...
}
// produit/mapper/ProduitMapper.java
@Mapper(componentModel = "spring")
public interface ProduitMapper {
Produit toEntity(ProduitCreateRequest request);
ProduitResponse toResponse(Produit produit);
}
// produit/controllers/api/ProduitRestController.java
@RestController
@RequestMapping("/api/produits")
@RequiredArgsConstructor
public class ProduitRestController {
private final ProduitService produitService;
@PostMapping
public ResponseEntity<ProduitResponse> creer(@Valid @RequestBody
ProduitCreateRequest request) {
return
ResponseEntity.status(HttpStatus.CREATED).body(produitService.creer(request));
}
}
```

## 9. Ajouter un nouveau module : checklist

- 1. Créer le package nom_module à la racine du projet.


- 2. Créer les sous-packages : entities, repository, dtos/request, dtos/response, controllers/web, controllers/api, mapper, services, services/providers.

- 3. Définir l'entité et le repository.

- 4. Définir les DTOs request et response.

- 5. Écrire l'interface mapper.

- 6. Écrire l'interface service puis son provider.

- 7. Écrire les contrôleurs (web et/ou api selon le besoin).

- 8. Ajouter dans enums les énumérations partagées avec d'autres modules.

- 9. Ajouter dans configs la configuration qui concerne le module (par exemple les règles de sécurité de ses routes).

## 10. Points d'attention

- Ne jamais renvoyer une entité JPA depuis un contrôleur : toujours un DTO response.

- Garder les contrôleurs fins : pas de logique métier, pas d'accès direct au repository.

- Placer @Transactional sur les méthodes du provider, pas sur les contrôleurs.

- Valider les entrées dans les DTOs request avec @Valid.

- Gérer les erreurs de manière centralisée (par exemple un @RestControllerAdvice placé dans configs).

- Ne pas créer de dépendances circulaires entre modules : si deux modules s'appellent mutuellement, revoir le découpage.

ASPEN | PRODUCT REQUIREMENTS DOCUMENT 

# **ASPEN** 

## **INTÉGRATION DE KEYCLOAK AU BACKEND ASPEN** 

_Validation JWT, JWKS et administration contrôlée depuis Identity Service_ 

_Version 1.0 — Base de travail à valider_ 

_8 décembre 2026_ 

ASPEN — PRD v1.0 

ASPEN | PRODUCT REQUIREMENTS DOCUMENT 

### **Fiche de contrôle** 

Produit : ASPEN — plateforme web de gestion et simulation de projets Statut : base de travail à valider avant implémentation Référence : PRD ASPEN — Intégration de Keycloak v1.0 et décisions d’architecture consolidées. 

### **1. Résumé exécutif** 

Ce PRD définit l’intégration de Keycloak aux trois microservices ASPEN : Identity, Security et Project Management. Les trois API valident localement les access tokens émis par le realm aspen. Identity Service utilise en complément un client technique à privilèges minimaux pour l’Admin REST API. Keycloak authentifie ; Identity gère le compte ASPEN ; Security décide des autorisations métier. 

### **2. Responsabilités et frontières** 

- Identity ServiceValide JWT ; gère identité et statut ASPEN ; provisioning/synchronisation autorisés via Admin REST API avec Client Credentials. 

- Security ServiceValide JWT ; utilise le contexte d’identité pour évaluer rôles, permissions et politiques ; ne fournit pas l’authentification. 

- Project Management ServiceValide JWT ; applique les contrôles métier locaux et demande à Security les décisions d’autorisation. 

- KeycloakÉmet OIDC/JWT, publie discovery/JWKS et fournit Admin REST API. 

- PostgreSQL KeycloakBase isolée utilisée exclusivement par Keycloak ; aucun accès SQL des microservices. 

### **3. Objectifs** 

- Contrat commun de validation JWT pour les trois services. 

- Validation locale à partir des métadonnées OIDC/JWKS, sans introspection distante à chaque requête. 

- Vérifier signature, issuer, audience, expiration et claims nécessaires. 

- Autoriser l’administration Keycloak par Identity Service avec privilèges minimaux. 

- Faire respecter le statut ASPEN côté backend. 

- Préserver la séparation authentification / identité applicative / autorisation métier. 

### **4. Hors périmètre** 

- Serveur d’authentification ASPEN ou stockage des mots de passe dans les bases ASPEN. 

- Acceptation directe des tokens Google par les APIs. 

- Accès SQL à PostgreSQL Keycloak depuis les microservices. 

- Gestion des permissions métier détaillées par Keycloak. 

- Utilisation des tokens Google pour accéder aux services ASPEN. 

ASPEN — PRD v1.0 

ASPEN | PRODUCT REQUIREMENTS DOCUMENT 

### **5. Contrat commun de validation JWT** 

- IssuerDoit correspondre exactement à l’issuer du realm aspen de l’environnement. 

- SignatureVérifiée à partir des clés publiques publiées par JWKS. 

- AudienceDoit correspondre à l’audience prévue pour l’API cible ; les valeurs exactes restent à arbitrer. 

- ExpirationTout token expiré est rejeté. 

- ClaimsLes claims d’identité nécessaires sont extraits selon un mapping commun documenté. 

- JWKS/rotationClés mises en cache et renouvelées ; une signature non vérifiable est rejetée. 

- RéponseToken absent/invalide/expiré ou mauvaise audience : 401 ; absence de droit métier : refus selon contrat API. 

### **6. Intégration par microservice** 

#### **Identity Service** 

- Configurer Spring Security Resource Server et validation JWT locale. 

- Consommer discovery/JWKS du realm aspen. 

- Gérer le statut du compte ASPEN et bloquer les comptes non actifs. 

- Utiliser un client technique dédié Client Credentials pour Admin REST API avec privilèges minimaux. 

- Rendre provisioning/synchronisation idempotents, audités et récupérables. 

- Ne jamais stocker mot de passe utilisateur, token Google ou secret en clair. 

#### **Security Service** 

- Valider localement chaque JWT. 

- Utiliser l’identité authentifiée comme contexte d’évaluation. 

- Ne pas confondre rôles/scopes techniques Keycloak et permissions métier ASPEN. 

- Appliquer refus par défaut et fail closed si une décision obligatoire n’est pas disponible. 

#### **Project Management Service** 

- Valider localement chaque JWT. 

- Extraire le sujet utilisateur selon le claim commun retenu. 

- Demander à Security les décisions ALLOW/DENY contextualisées avant opérations protégées. 

- Ne pas accéder à la base Keycloak ni administrer les utilisateurs Keycloak. 

- Ne pas considérer un JWT valide comme une autorisation métier suffisante. 

### **7. Flux backend** 

#### **Requête API utilisateur** 

- Le frontend transmet l’access token Keycloak en Bearer à l’API cible. 

- L’API valide localement signature, issuer, audience et expiration avec discovery/JWKS. 

- Le service identifie le sujet et vérifie le statut ASPEN requis. 

- Le service demande à Security Service la décision d’autorisation lorsque nécessaire. 

ASPEN — PRD v1.0 

ASPEN | PRODUCT REQUIREMENTS DOCUMENT 

- L’opération métier n’est exécutée qu’après validation des contrôles requis. 

#### **Administration par Identity** 

- Identity Service s’authentifie comme client technique via Client Credentials. 

- Il obtient un token technique limité au périmètre autorisé. 

- Il appelle Admin REST API pour l’opération prévue. 

- Il journalise l’opération sans secret/token complet et applique idempotence, reprise et compensation. 

### **8. Exigences fonctionnelles** 

- KCB-001 — MustLes trois microservices valident localement les access tokens émis par Keycloak. 

- KCB-002 — MustChaque API vérifie la signature avec les clés publiques JWKS. 

- KCB-003 — MustChaque API vérifie issuer, audience et expiration. 

- KCB-004 — MustUn mapping commun et documenté des claims d’identité est utilisé. 

- KCB-005 — MustIdentity utilise un client technique dédié pour Admin REST API. 

- KCB-006 — MustL’authentification du client technique utilise Client Credentials. 

- KCB-007 — MustLes privilèges Admin REST respectent le moindre privilège. 

- KCB-008 — MustLes opérations d’administration sont auditées et idempotentes. 

- KCB-009 — MustIdentity bloque les comptes ASPEN non actifs côté backend. 

- KCB-010 — MustAucun microservice n’accède directement à PostgreSQL Keycloak. 

- KCB-011 — MustLes tokens Google ne sont pas acceptés comme access tokens des APIs ASPEN. 

- KCB-012 — MustLes erreurs JWT/JWKS sont traitées de manière sûre ; token non vérifiable rejeté. 

- KCB-013 — MustAucun secret ou token complet dans les logs. 

- KCB-014 — MustLes opérations nécessitant Security échouent en fail closed si sa décision est indisponible ou non fiable. 

### **9. Exigences techniques et qualité** 

- Java JDK 25, Spring Boot, Maven, Spring Security Resource Server, REST/JSON. 

- Paramètres issuer/JWKS/audience distincts par environnement. 

- Réutiliser les fondations de sécurité déjà présentes dans Identity Service. 

- Documenter claims, audiences, scopes et rôles techniques sans les confondre avec les permissions métier. 

- Tester tokens valides/invalides, expiration, mauvaise audience, rotation JWKS, indisponibilité et Client Credentials. 

- Journaliser les opérations administratives avec correlation ID sans données sensibles. 

### **10. Critères d’acceptation** 

- Les trois APIs acceptent un JWT valide du realm aspen et rejettent token invalide, expiré ou mauvaise audience. 

- Cache et rotation JWKS sont testés. 

- Identity n’effectue que les opérations Admin REST autorisées. 

ASPEN — PRD v1.0 

ASPEN | PRODUCT REQUIREMENTS DOCUMENT 

- Un compte ASPEN non actif ne peut accéder aux opérations protégées. 

- Security reste l’autorité des décisions d’autorisation métier. 

- Project Management n’autorise pas une opération sur la seule validité du JWT. 

- Aucun microservice ne se connecte à la base Keycloak. 

- Aucun secret/token complet n’apparaît dans les logs. 

### **11. Livrables** 

- Configuration Resource Server JWT dans les trois microservices. 

- Contrat commun issuer, audience et mapping claims. 

- Client technique Identity et configuration Admin REST minimale. 

- Tests unitaires, intégration et sécurité. 

- Documentation variables de configuration, erreurs, rotation JWKS et reprise. 

### **12. Points ouverts** 

- Audiences exactes attendues par les trois API. 

- Mapping final des claims (sub, email, username, roles/scopes) et identifiant ASPEN de référence. 

- Rôles Admin REST nécessaires au client Identity. 

- Politique de cache JWKS et tolérance à l’indisponibilité. 

- Contrôle du statut ASPEN sur les endpoints et opérations protégées. 

- Durées access/refresh token et révocation. 

- Réception et sécurisation des événements Keycloak pour le suivi des sessions. 

ASPEN — PRD v1.0 


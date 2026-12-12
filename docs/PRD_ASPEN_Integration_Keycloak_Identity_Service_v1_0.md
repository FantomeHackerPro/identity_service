

## ASPEN — DOCUMENT DE SPÉCIFICATION FONCTIONNELLE
Document de travail — à valider avec les contrats d’API et les environnements
## ASPEN
## INTÉGRATION KEYCLOAK — IDENTITY SERVICE
Intégration Keycloak ciblée sur un microservice ASPEN
PRD-ASPEN-KC-ID-001 | Version 1.0 | 10 décembre 2026

## ASPEN — DOCUMENT DE SPÉCIFICATION FONCTIONNELLE
Document de travail — à valider avec les contrats d’API et les environnements
- Objet et fondement
Ce document définit l’intégration du realm Keycloak aspen au Identity Service. Il a été élaboré après inspection
du dépôt livré dans l’archive correspondante, et distingue les éléments déjà présents des travaux à finaliser.
Règle d’architecture commune : Keycloak authentifie et émet les JWT ; chaque API ASPEN agit comme OAuth2
Resource Server et valide localement le token à partir du JWKS. Les rôles Keycloak ne remplacent pas les
permissions métier ASPEN.
- État constaté dans le dépôt
application.yaml configure spring.security.oauth2.resourceserver.jwt.issuer-uri et jwk-set-uri via
KEYCLOAK_ISSUER_URI et KEYCLOAK_JWK_SET_URI ; l’audience est portée par
aspen.security.jwt.audience / KEYCLOAK_AUDIENCE.
Le dépôt contient un module Keycloak Admin avec KeycloakAdminService et son provider, ainsi qu’un
workflow de création asynchrone/idempotent d’identité et une liaison par attribut aspenIdentityId.
Le compte technique Admin est configuré par KEYCLOAK_ADMIN_CLIENT_ID et
KEYCLOAK_ADMIN_CLIENT_SECRET ; le workflow documente Client Credentials, cache du token technique
et privilèges realm-management minimaux.
Identity expose aussi un client SecurityDecisionService et le contrat documenté POST /api/v1/authorize ; les
opérations sensibles exigent une décision de Security.
Le contrat jwt-validation-contract.md fixe une proposition d’audience aspen-identity-api, mais la marque
encore À VALIDER.
## 3. Objectifs
Accepter uniquement les access tokens signés par le realm ASPEN attendu.
Valider signature, issuer, audience, expiration et claims obligatoires.
Gérer les erreurs d’authentification de manière uniforme et sans fuite d’information.
Ne jamais accéder directement à la base PostgreSQL de Keycloak.
Documenter les paramètres et tests par environnement.
- Contrat JWT commun ASPEN
Issuer : URL exacte du realm, configurable par environnement.
JWKS : endpoint /protocol/openid-connect/certs du realm ; cache et rotation des clés à prendre en charge.
Audience : audience propre au service, distincte pour éviter qu’un token destiné à une API soit accepté par
une autre.
Claims de base : sub obligatoire ; sid utile à Identity pour les sessions ; email et preferred_username pour
les usages d’affichage.
L’identifiant métier ASPEN est user_identity.id (UUID) ; sub est l’identifiant Keycloak et doit être résolu par
Identity lorsque le service a besoin de l’identifiant ASPEN.
Les rôles realm_access.roles et scopes Keycloak ne sont pas la source des autorisations métier.

## ASPEN — DOCUMENT DE SPÉCIFICATION FONCTIONNELLE
Document de travail — à valider avec les contrats d’API et les environnements
- Flux d’intégration
Le client React obtient un JWT auprès de Keycloak. Identity valide localement ce JWT. Pour les opérations qui
nécessitent un compte ASPEN, Identity résout le sub Keycloak vers l’identité locale et vérifie le statut. Pour le
provisioning ou la gestion de session, Identity obtient séparément un token technique Client Credentials et
appelle l’Admin REST API de Keycloak. Les décisions d’accès sensibles sont demandées à Security Service.
- Exigences fonctionnelles
IDPrioritéExigence
KC-ID-001Must
Valider localement chaque JWT
entrant via issuer, JWKS,
signature, expiration et audience
aspen-identity-api.
KC-ID-002Must
Rejeter tout token Google direct ou
token émis par un issuer autre
que le realm ASPEN.
KC-ID-003Must
Résoudre sub vers
user_identity.keycloak_user_id
puis vers l’UUID ASPEN
user_identity.id lorsque
l’identifiant métier est requis.
KC-ID-004Must
Appliquer le statut local du
compte ASPEN ; un compte non
ACTIVE ne peut exécuter les
opérations protégées.
KC-ID-005Must
Utiliser un client technique
distinct en Client Credentials pour
les appels Admin REST API.
KC-ID-006Must
Limiter les privilèges du service
account aux opérations
réellement utilisées : recherche,
création, email verification,
activation/désactivation et
révocation de sessions.
KC-ID-007Must
Créer les utilisateurs Keycloak
sans mot de passe transmis ou
stocké par Identity ; utiliser
l’attribut aspenIdentityId pour la
corrélation.
KC-ID-008Must
Rendre les opérations de
provisioning idempotentes,
rejouables et auditables ;
rechercher par aspenIdentityId
avant toute recréation.
KC-ID-009Must
Gérer les erreurs transitoires
Keycloak par statut d’opération,
backoff et reprise ; ne pas

## ASPEN — DOCUMENT DE SPÉCIFICATION FONCTIONNELLE
Document de travail — à valider avec les contrats d’API et les environnements
transformer une panne en succès.
KC-ID-010Must
Ne jamais journaliser client secret,
access token, refresh token,
Authorization header ou données
de vérification.
KC-ID-011Must
Utiliser le sid du JWT pour le
contexte de session lorsque
disponible ; Keycloak reste la
source de vérité des sessions
actives.
KC-ID-012Must
Les appels de décision à Security
restent fail-closed : DENY produit
403 et indisponibilité technique
produit le refus sécurisé défini par
le contrat.
- Exigences techniques et sécurité
Conserver les propriétés externalisées KEYCLOAK_BASE_URL, KEYCLOAK_REALM,
## KEYCLOAK_ADMIN_CLIENT_ID, KEYCLOAK_ADMIN_CLIENT_SECRET, KEYCLOAK_ISSUER_URI,
KEYCLOAK_JWK_SET_URI et KEYCLOAK_AUDIENCE.
Les URLs par défaut actuellement présentes utilisent localhost:8081 ; le dépôt d’installation Keycloak doit
être vérifié pour confirmer le port réel et aligner tous les profils.
Le workflow_keycloak.markdown exige des appels réseau hors transaction SQL, un état
PENDING/PROCESSING/FAILED/COMPLETED et une reprise sans doublon.
Le contrat de validation JWT du dépôt marque les audiences comme propositions ; l’audience identity-api
doit être créée dans le realm et vérifiée dans les tokens.
Les opérations d’administration Keycloak doivent être auditées dans ASPEN sans inclure les secrets ni les
tokens.
- Tests et critères d’acceptation
Token valide du realm aspen et de l’audience attendue accepté.
Token absent, malformé, signature invalide, issuer incorrect, audience incorrecte ou expiré rejeté en 401.
Rotation JWKS et indisponibilité JWKS testées ; aucune acceptation permissive en cas d’échec de
vérification.
CORS, HTTPS hors local, absence de secrets/tokens dans les logs vérifiés.
Tests d’intégration automatisés exécutés dans le pipeline du service.
- Paramètres et points ouverts
Issuer, JWKS URI, audience et URLs exactes pour local/test/staging/production.
Convention finale de claims et audiences avec Keycloak realm export.
Durées access/refresh token, stratégie de révocation et tolérance à l’indisponibilité.
Gestion des rôles techniques et des permissions métier sans duplication.

## ASPEN — DOCUMENT DE SPÉCIFICATION FONCTIONNELLE
Document de travail — à valider avec les contrats d’API et les environnements
Contrats REST interservices et scopes Client Credentials à confirmer selon les services.
# INCRÉMENT I5 — Audit, intégrations interservices, idempotence
Relis AGENTS.md, docs/INDEX.md et docs/DECISIONS.md. I2 à I4 sont validés. Exigences visées : IDM-FR-005, IDM-FR-020 à 024, MVP-08 (audit), MVP-09 (opérations), section 12 et 20 du PRD.

## 1. Module audit
Interface `AuditService` + `AuditServiceProvider`, entité `audit_entry`, DTO de recherche (consultation admin uniquement si le PRD le prévoit, sinon pas d'endpoint).
- Actions tracées : création, changement d'état, changement d'email initié, modification administrative, relance d'opération.
- Champs : actorId, actorType (USER/SERVICE/SYSTEM), action, cible, résultat SUCCESS/FAILURE, motif, correlationId.
- `before_data` / `after_data` JSONB : passer par un composant d'expurgation à liste blanche de champs ; liste noire en filet de sécurité (password, token, secret, authorization). Test dédié qui échoue si un champ interdit passe.
- Atomicité : l'audit d'un succès est écrit dans la même transaction que le changement métier ; l'audit d'un échec dans une transaction indépendante (`REQUIRES_NEW`) pour survivre au rollback.
- Rétention : propriété configurable, valeur par défaut documentée comme proposition (3 ans à confirmer juridiquement). N'implémente aucune purge automatique sans mon accord.
- Index (target_type, target_id, created_at).

## 2. SecurityDecisionService (Security Service)
Le contrat n'est pas figé : définis l'interface côté Identity (`autoriser(sujet, permission, cible)` ou équivalent), un provider client REST avec timeouts, et un stub WireMock du contrat supposé, documenté dans docs/contrats/security-service.md comme PROPOSITION.
- Fail closed : si Security Service est injoignable, refuser et répondre 503 DEPENDENCY_UNAVAILABLE, jamais autoriser par défaut.
- Aucune permission codée en dur dans les contrôleurs : `@PreAuthorize` ou vérification dans le service via cette interface. Distinguer 403 (refus) de 503 (indisponibilité).
- Retries bornés avec backoff sur erreurs transitoires uniquement.

## 3. Project Management Service
N'implémente le client PM que si le PRD §36 « association organisationnelle » est tranché comme requis par le MVP. Sinon, crée uniquement l'interface et consigne la question. Jamais d'écriture dans project_db ni de copie faisant autorité.

## 4. Idempotence
- En-tête `Idempotency-Key` sur POST /identities et sur les actions admin de cycle de vie ; unicité (operation_type, idempotency_key) via contrainte Flyway.
- Même clé + même requête : renvoyer le résultat existant. Même clé + requête différente : 409. Si cela exige une colonne de hachage de requête dans `account_operation`, propose la migration (nouvelle migration Flyway, jamais de réécriture) et fais-la valider.
- Sans en-tête : générer une clé déterministe documentée, ou refuser selon ce que je valide.

## 5. Reprise des opérations (admin)
- GET /api/v1/admin/account-operations : paginé, filtres statut/type/dates, taille max serveur.
- POST /api/v1/admin/account-operations/{id}/retry : uniquement statut FAILED et erreur transitoire, permission dédiée, plafond de tentatives configurable, verrou (`SELECT ... FOR UPDATE SKIP LOCKED` ou version optimiste) pour empêcher deux reprises concurrentes, audit de la relance.
- Pas de scheduler automatique dans cet incrément, sauf accord explicite.

## 6. Tests
- Contrats : OpenAPI à jour ; stubs WireMock pour Security Service (autorisé, refusé, timeout, 5xx).
- Résilience : indisponibilité Keycloak/Security, reprise sans doublon, double clic simultané sur retry.
- Audit : présence pour chaque action sensible, expurgation, FAILURE conservé après rollback.
- Idempotence : rejeu, conflit de charge utile, concurrence.
  `mvn verify` doit passer ; mets à jour la matrice de traçabilité (annexe A). Termine par le récapitulatif (fait / écarts / points ouverts) puis stop.
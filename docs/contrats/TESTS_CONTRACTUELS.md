# Tests contractuels — registre (`INC-18-057..060`, `WP-ID-064`)

Index bidirectionnel : chaque contrat versionné → son test de **conformité
producteur**, son test de **compatibilité consommateur**, son **quality gate**
et sa traçabilité. Tout nouveau contrat DOIT être enregistré ici
(`ContractTestsGateTest` le vérifie).

## 1. Contrats producteur (ce service expose)

| Contrat | Doc | Test producteur | Quality gate |
|---|---|---|---|
| REST `/api/v1` (91 routes) | `API_CONTRACTS.md`, `API_CONVENTIONS.md` | `ObservabilityAndOpenApiIntegrationTest.shouldExposeEveryCataloguedRouteInOpenApi` (routes ⊆ `/api-docs`) | `EndpointClassificationGateTest`, `ContractConsolidationGateTest`, `ApiConventionsGateTest` |
| Opérations sensibles (criticité/fraîcheur) | `operations-sensibles-v1.0.md` | `SensitiveOperationsGateTest` (endpoints réels, criticité↔fraîcheur, contrat complet) | `SensitiveOperationsGateTest` |
| Erreurs (historique + RFC 9457) | `contrats/errors/catalogue-codes-erreur.md` | `GlobalExceptionHandlerTest` (5), `RestSecurityErrorResponsesTest` (4) | `ErrorContractGateTest` |
| Interfaces internes `/api/v1/internal/**` | `contrats/interfaces-internes.md` | `InternalPermissionsRestControllerTest`, `InternalSessionEventRestControllerTest` | `InternalInterfacesGateTest` |
| DTO & conventions | `API_CONVENTIONS.md` | `ApiConventionsGateTest` (4) | idem |
| Schémas événementiels | `contrats/evenements/registre-schemas-evenements.md` | `SessionSyncServiceProviderTest.shouldRejectRetryWhenContractVersionIsIncompatible`, `EventSchemaGateTest` (4) | `EventSchemaGateTest` |
| Compatibilité Frontend | `frontend-compatibilite.md` | `FrontendCompatibilityGateTest` (routes consommées ⊆ catalogue) | `FrontendCompatibilityGateTest`, `EndpointClassificationGateTest` |
| Opérations async (consommateur) | `suivi-operations-async.md` | `FrontendCompatibilityGateTest`, `AccountOperationServiceProviderTest` | `FrontendCompatibilityGateTest` |
| OpenAPI versionné | `openapi-versioning.md` | `ObservabilityAndOpenApiIntegrationTest` (`/api-docs`), `FrontendCompatibilityGateTest` | `FrontendCompatibilityGateTest` |
| Appels sortants (résilience/corrélation) | `appels-sortants.md` | `OutboundCallExecutorProviderTest`, `FrontendCompatibilityGateTest` (intercepteurs) | `FrontendCompatibilityGateTest` |
| Récupération native mot de passe | `recuperation-native-v1.0.md` | `KeycloakEventNormalizerTest.shouldMapCredentialEventsToCredentialUpdated`, `SessionSyncServiceProviderTest.shouldRevokeAllActiveSessionsOnCredentialUpdate` / `shouldNotRevokeNewerSessionOnStaleCredentialUpdate` | `FrontendCompatibilityGateTest` (aucune route recovery) |

## 2. Contrats consommateur (ce service appelle)

| Dépendance | Contrat | Test compatibilité consommateur (WireMock) |
|---|---|---|
| Security Service | `security-service.md` + `security-service-openapi.json` | `SecurityContractOpenApiTest` (7 — DTO↔schéma OpenAPI), `SecurityDecisionFailClosedIntegrationTest`, `SelfServiceMatrixIntegrationTest`, `SecurityObservabilityIntegrationTest` |
| Keycloak Admin | `keycloak/realm-referentiel.md`, `synchronisation/catalogue-evenements-keycloak.md`, `synchronisation/event-listener-spi.md`, `synchronisation/inbox-evenements.md`, `synchronisation/polling-checkpoints.md`, `synchronisation/reconciliation-identity-keycloak.md` | `KeycloakAdminServiceProviderTest` (WireMock), `SessionSyncServiceProviderTest`, `ReconciliationServiceProviderTest` |
| Account operations outbox | `synchronisation/account-operation-outbox.md` | `AccountOperationServiceProviderTest`, `SessionSyncServiceProviderTest` |
| Project Management | `project-management-service.md` | `ProjectMembershipServiceProviderTest` |
| Notification | — | `NotificationPreferenceServiceProviderTest` |
| Object Storage | — | `ObjectStorageServiceProviderTest` |

## 3. Contrats transverses

| Contrat | Doc | Tests |
|---|---|---|
| JWT Keycloak | `jwt-validation-contract.md` | `AudienceJwtValidatorTest`, `JwtClaimsValidatorTest`, `JwtHeaderValidatorTest`, `SecurityFoundationTest` |
| Audit | `audit/catalogue-actions-audit.md` | `AuditIntegrityGateTest`, `AuditServiceIntegrationTest` |
| Attributs utilisateur | `attributs/catalogue-attributs-utilisateur.md` | tests attributs (identity/professional) |
| Realm Keycloak | `keycloak/realm-referentiel.md` | `KeycloakGovernanceGateTest` |

## 4. Intégration Quality Gates (`18-059`)

Tous les tests ci-dessus s'exécutent dans `mvnw verify` — **bloquants** en CI
(`.github/workflows/ci.yml`, job `verify`). Aucun test contractuel n'est
`@Disabled` ni conditionné à un environnement absent : les contrats externes
sont simulés par WireMock (déterministe), les routes producteur par
`/api-docs` réel en contexte de test.

## 5. Traçabilité bidirectionnelle (`18-060`)

- Document → exigences : chaque doc cite ses `ASP-ID-*`/`WP-ID-*`.
- Exigences → preuves : `REQUIREMENTS_REGISTER.json` + `VALIDATION_REPORT.md`
  citent le doc et le test.
- Contrat → test : ce registre (vérifié par `ContractTestsGateTest`).
- `TRACEABILITY_MATRIX.csv` : lignes `CONTRACT-*` pour les contrats majeurs.

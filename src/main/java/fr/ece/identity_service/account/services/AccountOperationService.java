package fr.ece.identity_service.account.services;

import fr.ece.identity_service.account.dtos.response.AccountOperationResponse;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.enums.TargetSystem;
import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import java.time.Instant;
import java.util.UUID;

/** Contrat d'orchestration des créations et opérations de compte du module {@code account}. */
public interface AccountOperationService {

  /**
   * Crée l'identité ASPEN localement, orchestre la création Keycloak hors transaction SQL selon le
   * modèle 3 étapes et retourne l'identité avec son {@code operationId}.
   */
  UserIdentityResponse createIdentityAndLinkKeycloak(
      UserIdentityCreateRequest request,
      String idempotencyKeyHeader,
      String actorSubject,
      String correlationId);

  /** Relance de manière idempotente une opération {@code CREATE_IDENTITY} en échec transitoire. */
  UserIdentityResponse retryCreateIdentityOperation(UUID operationId);

  /** Recherche paginée et filtrée des opérations interservices pour l'administration. */
  PageResponse<AccountOperationResponse> searchOperations(
      OperationStatus status,
      OperationType operationType,
      Instant from,
      Instant to,
      int page,
      int size,
      String sortParam);

  /**
   * Relance contrôlée et verrouillée ({@code FOR UPDATE SKIP LOCKED}) d'une opération récupérable
   * en échec transitoire ({@code POST /api/v1/admin/account-operations/{id}/retry}).
   */
  AccountOperationResponse retryOperation(
      UUID operationId, String actorSubject, String correlationId);

  /** Démarre ou reprend le suivi d'une opération externe générique (ex. Object Storage I10). */
  UUID startExternalOperation(
      UUID userId,
      OperationType operationType,
      TargetSystem targetSystem,
      String idempotencyKey,
      String requestHash,
      String correlationId);

  /** Clôture avec succès une opération externe suivie dans {@code account_operation}. */
  void completeExternalOperation(UUID operationId);

  /** Enregistre l'échec d'une opération externe avec planification de retry si transitoire. */
  void failExternalOperation(
      UUID operationId, String errorCode, String errorMessage, boolean retryable);
}

package fr.ece.security_service.account.services;

import fr.ece.security_service.account.dtos.response.AccountOperationResponse;
import fr.ece.security_service.configs.web.PageResponse;
import fr.ece.security_service.enums.OperationStatus;
import fr.ece.security_service.enums.OperationType;
import fr.ece.security_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;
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
}

package fr.ece.identity_service.account.repository;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.enums.OperationType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repository Spring Data JPA des opérations interservices ({@code account_operation}). */
public interface AccountOperationRepository
    extends JpaRepository<AccountOperation, UUID>, JpaSpecificationExecutor<AccountOperation> {

  Optional<AccountOperation> findByOperationTypeAndIdempotencyKey(
      OperationType operationType, String idempotencyKey);

  List<AccountOperation> findByUserIdOrderByCreatedAtAsc(UUID userId);

  @Query(
      value = "SELECT * FROM account_operation WHERE id = :id FOR UPDATE SKIP LOCKED",
      nativeQuery = true)
  Optional<AccountOperation> findByIdForUpdateSkipLocked(@Param("id") UUID id);
}

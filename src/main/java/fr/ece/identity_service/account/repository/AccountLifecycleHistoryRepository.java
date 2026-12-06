package fr.ece.identity_service.account.repository;

import fr.ece.identity_service.account.entities.AccountLifecycleHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repository Spring Data JPA de l'historique du cycle de vie des comptes. */
public interface AccountLifecycleHistoryRepository
    extends JpaRepository<AccountLifecycleHistory, UUID> {

  List<AccountLifecycleHistory> findByUserIdOrderByChangedAtAsc(UUID userId);
}

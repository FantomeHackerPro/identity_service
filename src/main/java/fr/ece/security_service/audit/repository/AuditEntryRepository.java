package fr.ece.security_service.audit.repository;

import fr.ece.security_service.audit.entities.AuditEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repository Spring Data JPA propre au module {@code audit}. */
public interface AuditEntryRepository extends JpaRepository<AuditEntry, UUID> {

  List<AuditEntry> findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
      String targetType, String targetId);
}

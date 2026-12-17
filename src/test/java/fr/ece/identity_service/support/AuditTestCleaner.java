package fr.ece.identity_service.support;

import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Helper de nettoyage {@code audit_entry} pour les IT ({@code WP-ID-068}) : depuis la migration
 * V21, {@code DELETE} sur {@code audit_entry} est refusé par trigger sauf dans une transaction
 * ayant positionné le GUC {@code aspen.audit_purge}. Ce composant rejoue exactement le chemin de la
 * purge de rétention.
 */
@Component
public class AuditTestCleaner {

  private final AuditEntryRepository auditEntryRepository;
  private final JdbcTemplate jdbcTemplate;
  private final TransactionTemplate transactionTemplate;

  public AuditTestCleaner(
      AuditEntryRepository auditEntryRepository,
      JdbcTemplate jdbcTemplate,
      TransactionTemplate transactionTemplate) {
    this.auditEntryRepository = auditEntryRepository;
    this.jdbcTemplate = jdbcTemplate;
    this.transactionTemplate = transactionTemplate;
  }

  public void deleteAll() {
    transactionTemplate.executeWithoutResult(
        status -> {
          jdbcTemplate.execute("SET LOCAL aspen.audit_purge = 'on'");
          auditEntryRepository.deleteAll();
        });
  }
}

package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.professional.entities.Language;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès persistance pour le catalogue {@link Language}. */
public interface LanguageRepository extends JpaRepository<Language, UUID> {

  Optional<Language> findByIsoCodeIgnoreCase(String isoCode);

  List<Language> findAllByOrderByNameAsc();
}

package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.professional.entities.Skill;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès persistance pour le catalogue {@link Skill}. */
public interface SkillRepository extends JpaRepository<Skill, UUID> {

  Optional<Skill> findByCodeIgnoreCase(String code);

  List<Skill> findAllByOrderByCategoryAscNameAsc();
}

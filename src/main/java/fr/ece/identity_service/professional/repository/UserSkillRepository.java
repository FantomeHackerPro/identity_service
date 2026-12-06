package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.professional.entities.UserSkill;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link UserSkill} sans N+1. */
public interface UserSkillRepository extends JpaRepository<UserSkill, UUID> {

  @Query(
      "SELECT us FROM UserSkill us JOIN FETCH us.skill WHERE us.userIdentityId = :userIdentityId "
          + "AND us.deletedAt IS NULL AND (:includeArchived = true OR us.archived = false) "
          + "ORDER BY us.createdAt DESC")
  List<UserSkill> findByIdentityWithSkill(
      @Param("userIdentityId") UUID userIdentityId,
      @Param("includeArchived") boolean includeArchived);

  @Query(
      "SELECT us FROM UserSkill us JOIN FETCH us.skill WHERE us.userIdentityId = :userIdentityId "
          + "AND us.skill.id = :skillId")
  Optional<UserSkill> findByIdentityAndSkillId(
      @Param("userIdentityId") UUID userIdentityId, @Param("skillId") UUID skillId);

  @Query(
      "SELECT us FROM UserSkill us JOIN FETCH us.skill WHERE us.userIdentityId IN :userIdentityIds "
          + "AND us.deletedAt IS NULL AND us.archived = false")
  List<UserSkill> findAllActiveByUserIdentityIdIn(
      @Param("userIdentityIds") Collection<UUID> userIdentityIds);

  @Query(
      "SELECT us.userIdentityId FROM UserSkill us JOIN us.skill s "
          + "WHERE UPPER(s.code) IN :skillCodes AND us.deletedAt IS NULL AND us.archived = false "
          + "AND us.visibility IN :allowedVisibilities "
          + "GROUP BY us.userIdentityId HAVING COUNT(DISTINCT UPPER(s.code)) >= :requiredCount")
  List<UUID> findUserIdsMatchingAllSkills(
      @Param("skillCodes") Collection<String> skillCodes,
      @Param("allowedVisibilities") Collection<VisibilityLevel> allowedVisibilities,
      @Param("requiredCount") long requiredCount);
}

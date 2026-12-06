package fr.ece.identity_service.professional.repository;

import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.professional.entities.UserLanguage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès persistance pour {@link UserLanguage} sans N+1. */
public interface UserLanguageRepository extends JpaRepository<UserLanguage, UUID> {

  @Query(
      "SELECT ul FROM UserLanguage ul JOIN FETCH ul.language WHERE ul.userIdentityId = :userIdentityId "
          + "AND ul.deletedAt IS NULL AND (:includeArchived = true OR ul.archived = false) "
          + "ORDER BY ul.language.name ASC")
  List<UserLanguage> findByIdentityWithLanguage(
      @Param("userIdentityId") UUID userIdentityId,
      @Param("includeArchived") boolean includeArchived);

  @Query(
      "SELECT ul FROM UserLanguage ul JOIN FETCH ul.language WHERE ul.userIdentityId = :userIdentityId "
          + "AND ul.language.id = :languageId")
  Optional<UserLanguage> findByIdentityAndLanguageId(
      @Param("userIdentityId") UUID userIdentityId, @Param("languageId") UUID languageId);

  @Query(
      "SELECT ul FROM UserLanguage ul JOIN FETCH ul.language WHERE ul.userIdentityId IN :userIdentityIds "
          + "AND ul.deletedAt IS NULL AND ul.archived = false")
  List<UserLanguage> findAllActiveByUserIdentityIdIn(
      @Param("userIdentityIds") Collection<UUID> userIdentityIds);

  @Query(
      "SELECT ul.userIdentityId FROM UserLanguage ul JOIN ul.language l "
          + "WHERE LOWER(l.isoCode) IN :isoCodes AND ul.deletedAt IS NULL AND ul.archived = false "
          + "AND ul.visibility IN :allowedVisibilities "
          + "GROUP BY ul.userIdentityId HAVING COUNT(DISTINCT LOWER(l.isoCode)) >= :requiredCount")
  List<UUID> findUserIdsMatchingAllLanguages(
      @Param("isoCodes") Collection<String> isoCodes,
      @Param("allowedVisibilities") Collection<VisibilityLevel> allowedVisibilities,
      @Param("requiredCount") long requiredCount);
}

package fr.ece.identity_service.professional.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Référentiel des compétences ({@code skill}, `PRO-002`). */
@Entity
@Table(name = "skill")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Skill {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "code", length = 80, nullable = false, unique = true)
  private String code;

  @Column(name = "name", length = 120, nullable = false)
  private String name;

  @Column(name = "category", length = 80, nullable = false)
  private String category;

  @Column(name = "custom", nullable = false)
  private boolean custom;

  @Column(name = "created_by_identity_id")
  private UUID createdByIdentityId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;
}

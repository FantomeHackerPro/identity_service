package fr.ece.security_service.identity.entities;

import fr.ece.security_service.enums.AccountStatus;
import fr.ece.security_service.enums.AccountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/** Entité JPA représentant l'identité applicative ASPEN dans {@code user_identity}. */
@Entity
@Table(name = "user_identity")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserIdentity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "keycloak_user_id", length = 100, unique = true)
  private String keycloakUserId;

  @Column(name = "email", length = 320, nullable = false, unique = true)
  private String email;

  @Column(name = "pending_email", length = 320)
  private String pendingEmail;

  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified;

  @Column(name = "first_name", length = 100, nullable = false)
  private String firstName;

  @Column(name = "last_name", length = 100, nullable = false)
  private String lastName;

  @Column(name = "phone_number", length = 30)
  private String phoneNumber;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 30, nullable = false)
  private AccountStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_type", length = 30, nullable = false)
  private AccountType accountType;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @Column(name = "anonymized_at")
  private Instant anonymizedAt;
}

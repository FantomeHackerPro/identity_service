package fr.ece.identity_service.identity.entities;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.KeycloakSyncStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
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

  @Column(name = "username", length = 64, nullable = false, unique = true)
  private String username;

  @Column(name = "pending_email", length = 320)
  private String pendingEmail;

  @Column(name = "pending_email_expires_at")
  private Instant pendingEmailExpiresAt;

  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified;

  @Column(name = "first_name", length = 100, nullable = false)
  private String firstName;

  @Column(name = "last_name", length = 100, nullable = false)
  private String lastName;

  @Column(name = "phone_number", length = 30)
  private String phoneNumber;

  @Column(name = "display_name", length = 150)
  private String displayName;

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

  @Column(name = "activation_last_sent_at")
  private Instant activationLastSentAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "keycloak_sync_status", length = 20, nullable = false)
  @Builder.Default
  private KeycloakSyncStatus keycloakSyncStatus = KeycloakSyncStatus.SYNCED;

  @Column(name = "keycloak_profile_synced_at")
  private Instant keycloakProfileSyncedAt;

  @Version
  @Column(name = "version", nullable = false)
  private Long version;
}

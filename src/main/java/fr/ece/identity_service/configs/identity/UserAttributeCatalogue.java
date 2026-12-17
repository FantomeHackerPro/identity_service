package fr.ece.identity_service.configs.identity;

import java.util.List;

/**
 * Référentiel machine du catalogue versionné des attributs utilisateur ({@code WP-ID-013/014},
 * {@code ASP-ID-INC-08-001..007`, {@code LOT-ID-08}). Source documentaire :
 * {@code docs/contrats/attributs/catalogue-attributs-utilisateur.md} ({@code attributs-utilisateur-v1.4}).
 *
 * <p>Chaque attribut persisté de {@code user_identity} et {@code user_contact} y figure avec sa
 * source d'autorité unique, sa politique de réplication sélective vers Keycloak et ses droits
 * d'accès en consultation et en modification.
 */
public final class UserAttributeCatalogue {

  private UserAttributeCatalogue() {}

  public static final String CATALOGUE_VERSION = "attributs-utilisateur-v1.4";
  public static final String CATALOGUE_DOCUMENT =
      "docs/contrats/attributs/catalogue-attributs-utilisateur.md";

  /** Tables couvertes par le catalogue (périmètre Identity, {@code LOT-ID-08}). */
  public static final List<String> CATALOGUE_TABLES = List.of("user_identity", "user_contact");

  /**
   * Source d'autorité unique d'un attribut ({@code ASP-ID-INC-08-002}). Une réplique n'est jamais
   * une source concurrente ({@code RG-ID-INC-08-002}).
   */
  public enum AttributeAuthority {
    /** Valeur de référence persistée dans PostgreSQL Identity. */
    IDENTITY_DB,
    /** Identifiant externe détenu par Keycloak, répliqué en lecture seule vers Identity. */
    KEYCLOAK_EXTERNAL_ID,
    /** Attribut purement dérivé ou technique (audit, verrous, horodatages système). */
    SYSTEM
  }

  /**
   * Politique de réplication sélective vers Keycloak ({@code ASP-ID-INC-08-003}, {@code
   * RG-ID-INC-08-002/003/006}).
   */
  public enum ReplicationPolicy {
    /** Jamais répliqué vers Keycloak (coordonnées secondaires, état de cycle de vie, secrets). */
    NOT_REPLICATED,
    /** Répliqué une seule fois au provisionnement du compte Keycloak. */
    REPLICATE_ON_PROVISIONING,
    /**
     * Répliqué à chaque écriture validée (ex. {@code firstName}/{@code lastName} via {@code PATCH
     * /me} → {@code updateUserProfile}, attribut {@code permissions} via Security).
     */
    REPLICATE_ON_WRITE,
    /** Réplique Keycloak → Identity en lecture seule (jamais d'écriture Identity → Keycloak). */
    KEYCLOAK_TO_IDENTITY_READ_ONLY
  }

  /**
   * Droit de consultation d'un attribut ({@code ASP-ID-INC-08-005}, visibilité — {@code RG-004} :
   * la visibilité ne confère jamais le droit de modification).
   */
  public enum AttributeReadAccess {
    /**
     * Lisible par le titulaire via les endpoints self-service ({@code /me}) et par un tiers
     * détenant la permission Security {@code USER_READ}.
     */
    SELF_OR_PERMISSION,
    /** Lisible uniquement par le titulaire via les endpoints self-service. */
    SELF_ONLY,
    /** Jamais exposé via les DTO métier (ni titulaire ni permission). */
    NONE
  }

  /**
   * Droit de modification d'un attribut ({@code ASP-ID-INC-08-006}, autorisation — distincte de la
   * visibilité). {@code SELF_SERVICE} = modifiable par le titulaire via un endpoint self-service et
   * un DTO explicitement whitelisté ; {@code NONE} = jamais modifiable via l'API.
   */
  public enum AttributeWriteAccess {
    SELF_SERVICE,
    NONE
  }

  /** Sensibilité de l'attribut pour les règles de visibilité ({@code INC-08-005..007}). */
  public enum AttributeSensitivity {
    PUBLIC,
    PERSONAL,
    SENSITIVE
  }

  /**
   * Une entrée du catalogue : nom canonique, table/colonne persistée, autorité, politique de
   * réplication, droits d'accès et sensibilité.
   */
  public record AttributeEntry(
      String attribute,
      String table,
      String column,
      AttributeAuthority authority,
      ReplicationPolicy replication,
      AttributeReadAccess readAccess,
      AttributeWriteAccess writeAccess,
      AttributeSensitivity sensitivity) {}

  /** Attributs du realm Keycloak écrits par Identity (répliques, jamais sources). */
  public static final String KC_ATTRIBUTE_ASPEN_IDENTITY_ID = "aspenIdentityId";

  public static final String KC_ATTRIBUTE_PERMISSIONS = "permissions";

  /** Champs du DTO de modification self-service autorisés par attribut ({@code 08-006}). */
  public static final List<String> SELF_SERVICE_WRITABLE_ATTRIBUTES =
      List.of("firstName", "lastName", "phoneNumber", "displayName", "pendingEmail");

  /**
   * Entrées du catalogue {@code user_identity} (autorité PostgreSQL Identity sauf mention
   * contraire). Les noms suivent les colonnes {@code snake_case} de {@code V1..V11}.
   */
  public static final List<AttributeEntry> USER_IDENTITY_ATTRIBUTES =
      List.of(
          entry(
              "id",
              "user_identity",
              "id",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "keycloakUserId",
              "user_identity",
              "keycloak_user_id",
              AttributeAuthority.KEYCLOAK_EXTERNAL_ID,
              ReplicationPolicy.KEYCLOAK_TO_IDENTITY_READ_ONLY,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "email",
              "user_identity",
              "email",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.REPLICATE_ON_PROVISIONING,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.PERSONAL),
          entry(
              "username",
              "user_identity",
              "username",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.REPLICATE_ON_PROVISIONING,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.PERSONAL),
          entry(
              "pendingEmail",
              "user_identity",
              "pending_email",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "pendingEmailExpiresAt",
              "user_identity",
              "pending_email_expires_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "emailVerified",
              "user_identity",
              "email_verified",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.PERSONAL),
          entry(
              "firstName",
              "user_identity",
              "first_name",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.REPLICATE_ON_WRITE,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "lastName",
              "user_identity",
              "last_name",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.REPLICATE_ON_WRITE,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "phoneNumber",
              "user_identity",
              "phone_number",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "displayName",
              "user_identity",
              "display_name",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "status",
              "user_identity",
              "status",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "accountType",
              "user_identity",
              "account_type",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "createdAt",
              "user_identity",
              "created_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "updatedAt",
              "user_identity",
              "updated_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "deletedAt",
              "user_identity",
              "deleted_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "anonymizedAt",
              "user_identity",
              "anonymized_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "activationLastSentAt",
              "user_identity",
              "activation_last_sent_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "keycloakSyncStatus",
              "user_identity",
              "keycloak_sync_status",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "keycloakProfileSyncedAt",
              "user_identity",
              "keycloak_profile_synced_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_OR_PERMISSION,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "version",
              "user_identity",
              "version",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE));

  /** Entrées du catalogue {@code user_contact} (coordonnées complémentaires, jamais répliquées). */
  public static final List<AttributeEntry> USER_CONTACT_ATTRIBUTES =
      List.of(
          entry(
              "id",
              "user_contact",
              "id",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "userId",
              "user_contact",
              "user_id",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "contactType",
              "user_contact",
              "contact_type",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "contactValue",
              "user_contact",
              "contact_value",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "primary",
              "user_contact",
              "is_primary",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.SELF_SERVICE,
              AttributeSensitivity.PERSONAL),
          entry(
              "verifiedAt",
              "user_contact",
              "verified_at",
              AttributeAuthority.IDENTITY_DB,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.PERSONAL),
          entry(
              "createdAt",
              "user_contact",
              "created_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "updatedAt",
              "user_contact",
              "updated_at",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.SELF_ONLY,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE),
          entry(
              "version",
              "user_contact",
              "version",
              AttributeAuthority.SYSTEM,
              ReplicationPolicy.NOT_REPLICATED,
              AttributeReadAccess.NONE,
              AttributeWriteAccess.NONE,
              AttributeSensitivity.SENSITIVE));

  /** Toutes les entrées du catalogue, toutes tables confondues. */
  public static List<AttributeEntry> all() {
    return java.util.stream.Stream.concat(
            USER_IDENTITY_ATTRIBUTES.stream(), USER_CONTACT_ATTRIBUTES.stream())
        .toList();
  }

  private static AttributeEntry entry(
      String attribute,
      String table,
      String column,
      AttributeAuthority authority,
      ReplicationPolicy replication,
      AttributeReadAccess readAccess,
      AttributeWriteAccess writeAccess,
      AttributeSensitivity sensitivity) {
    return new AttributeEntry(
        attribute, table, column, authority, replication, readAccess, writeAccess, sensitivity);
  }
}

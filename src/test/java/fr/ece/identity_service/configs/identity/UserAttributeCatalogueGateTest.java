package fr.ece.identity_service.configs.identity;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.identity.UserAttributeCatalogue.AttributeEntry;
import fr.ece.identity_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.identity_service.identity.dtos.response.UserContactResponse;
import fr.ece.identity_service.identity.entities.UserContact;
import fr.ece.identity_service.identity.entities.UserIdentity;
import jakarta.persistence.Column;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Quality gate du catalogue versionné des attributs utilisateur ({@code WP-ID-013}, {@code
 * ASP-ID-INC-08-001..003}, {@code LOT-ID-08}) : le document versionné existe, le référentiel
 * machine est cohérent et couvre exhaustivement les colonnes persistées de {@code user_identity} et
 * {@code user_contact}.
 */
class UserAttributeCatalogueGateTest {

  private static final Path CATALOGUE_DOC =
      Path.of("docs/contrats/attributs/catalogue-attributs-utilisateur.md");

  @Test
  void catalogueDocumentMustExistAndBeVersioned() throws Exception {
    assertThat(CATALOGUE_DOC).exists();
    String content = Files.readString(CATALOGUE_DOC);
    assertThat(content).contains(UserAttributeCatalogue.CATALOGUE_VERSION);
    assertThat(content)
        .contains("user_identity")
        .contains("user_contact")
        .contains("IDENTITY_DB")
        .contains("NOT_REPLICATED");
  }

  @Test
  void catalogueEntriesMustBeUniqueAndWellFormed() {
    List<AttributeEntry> all = UserAttributeCatalogue.all();
    assertThat(all).isNotEmpty();

    Set<String> keys = new HashSet<>();
    for (AttributeEntry e : all) {
      assertThat(e.attribute()).isNotBlank();
      assertThat(e.table()).isIn(UserAttributeCatalogue.CATALOGUE_TABLES);
      assertThat(e.column()).isNotBlank();
      assertThat(e.authority()).isNotNull();
      assertThat(e.replication()).isNotNull();
      assertThat(e.readAccess()).isNotNull();
      assertThat(e.writeAccess()).isNotNull();
      assertThat(e.sensitivity()).isNotNull();
      assertThat(keys.add(e.table() + "." + e.column())).isTrue();
    }
  }

  @Test
  void catalogueMustCoverEveryPersistedColumnOfIdentityTables() {
    Set<String> persisted = persistedColumns(UserIdentity.class, UserContact.class);
    Set<String> catalogued =
        UserAttributeCatalogue.all().stream()
            .map(e -> e.table() + "." + e.column())
            .collect(Collectors.toSet());

    assertThat(catalogued).containsAll(persisted);
    // Sens inverse : aucune entrée du catalogue ne référence une colonne inexistante.
    assertThat(persisted).containsAll(catalogued);
  }

  @Test
  void replicationRulesMustBeSelectiveAndNeverLeakSecrets() {
    for (AttributeEntry e : UserAttributeCatalogue.all()) {
      if (e.authority() == UserAttributeCatalogue.AttributeAuthority.KEYCLOAK_EXTERNAL_ID) {
        // Seul flux autorisé : Keycloak → Identity en lecture seule.
        assertThat(e.replication())
            .isEqualTo(UserAttributeCatalogue.ReplicationPolicy.KEYCLOAK_TO_IDENTITY_READ_ONLY);
      }
      if (e.authority() == UserAttributeCatalogue.AttributeAuthority.SYSTEM) {
        assertThat(e.replication())
            .isEqualTo(UserAttributeCatalogue.ReplicationPolicy.NOT_REPLICATED);
      }
      // RG-ID-INC-08-006 : jamais de secret d'authentification répliqué.
      assertThat(e.attribute().toLowerCase())
          .doesNotContain("password")
          .doesNotContain("secret")
          .doesNotContain("token")
          .doesNotContain("credential");
      if (e.replication() != UserAttributeCatalogue.ReplicationPolicy.NOT_REPLICATED) {
        assertThat(e.replication())
            .isIn(
                UserAttributeCatalogue.ReplicationPolicy.REPLICATE_ON_PROVISIONING,
                UserAttributeCatalogue.ReplicationPolicy.REPLICATE_ON_WRITE,
                UserAttributeCatalogue.ReplicationPolicy.KEYCLOAK_TO_IDENTITY_READ_ONLY);
      }
    }

    // Seuls les attributs explicitement whitelistés sont répliqués à la création Keycloak.
    Set<String> replicatedOnProvisioning =
        UserAttributeCatalogue.USER_IDENTITY_ATTRIBUTES.stream()
            .filter(
                e ->
                    e.replication()
                        == UserAttributeCatalogue.ReplicationPolicy.REPLICATE_ON_PROVISIONING)
            .map(AttributeEntry::attribute)
            .collect(Collectors.toSet());
    assertThat(replicatedOnProvisioning).containsExactlyInAnyOrder("email", "username");

    // 08-008 : les noms sont répliqués à chaque écriture validée (post-provisionnement).
    Set<String> replicatedOnWrite =
        UserAttributeCatalogue.USER_IDENTITY_ATTRIBUTES.stream()
            .filter(
                e -> e.replication() == UserAttributeCatalogue.ReplicationPolicy.REPLICATE_ON_WRITE)
            .map(AttributeEntry::attribute)
            .collect(Collectors.toSet());
    assertThat(replicatedOnWrite).containsExactlyInAnyOrder("firstName", "lastName");
  }

  @Test
  void accessRightsMustRespectAuthorityAndNeverExposeSystemAttributes() {
    for (AttributeEntry e : UserAttributeCatalogue.all()) {
      if (e.authority() == UserAttributeCatalogue.AttributeAuthority.KEYCLOAK_EXTERNAL_ID) {
        assertThat(e.readAccess()).isEqualTo(UserAttributeCatalogue.AttributeReadAccess.NONE);
        assertThat(e.writeAccess()).isEqualTo(UserAttributeCatalogue.AttributeWriteAccess.NONE);
      }
      // 08-006 : un attribut SYSTEM n'est jamais auto-modifiable ; seul un sous-ensemble
      // restreint des SYSTEM (id, createdAt, updatedAt) est lisible via les DTO.
      if (e.authority() == UserAttributeCatalogue.AttributeAuthority.SYSTEM) {
        assertThat(e.writeAccess()).isEqualTo(UserAttributeCatalogue.AttributeWriteAccess.NONE);
      }
      // 08-007 / RG-004 : la visibilité ne confère jamais le droit de modification.
      if (e.readAccess() == UserAttributeCatalogue.AttributeReadAccess.NONE) {
        assertThat(e.writeAccess()).isEqualTo(UserAttributeCatalogue.AttributeWriteAccess.NONE);
      }
    }
  }

  @Test
  void readAccessMustMatchResponseDtoExposureExactly() {
    // user_identity : les attributs lisibles (hors NONE) correspondent aux champs exposés
    // par UserIdentityResponse (operationId est un champ de workflow, pas un attribut).
    Set<String> exposedIdentity =
        Set.of(
            "id",
            "email",
            "username",
            "pendingEmail",
            "emailVerified",
            "firstName",
            "lastName",
            "phoneNumber",
            "displayName",
            "status",
            "accountType",
            "createdAt",
            "updatedAt",
            "keycloakSyncStatus",
            "keycloakProfileSyncedAt");
    Set<String> readableIdentity =
        UserAttributeCatalogue.USER_IDENTITY_ATTRIBUTES.stream()
            .filter(e -> e.readAccess() != UserAttributeCatalogue.AttributeReadAccess.NONE)
            .map(AttributeEntry::attribute)
            .collect(Collectors.toSet());
    assertThat(readableIdentity).containsExactlyInAnyOrderElementsOf(exposedIdentity);

    // user_contact : tous les champs de UserContactResponse sont SELF_ONLY.
    Set<String> exposedContact =
        java.util.Arrays.stream(UserContactResponse.class.getRecordComponents())
            .map(java.lang.reflect.RecordComponent::getName)
            .collect(Collectors.toSet());
    Set<String> readableContact =
        UserAttributeCatalogue.USER_CONTACT_ATTRIBUTES.stream()
            .filter(e -> e.readAccess() != UserAttributeCatalogue.AttributeReadAccess.NONE)
            .map(AttributeEntry::attribute)
            .collect(Collectors.toSet());
    assertThat(readableContact).containsExactlyInAnyOrderElementsOf(exposedContact);
    assertThat(readableContact).doesNotContain("userId");
  }

  @Test
  void writeAccessMustMatchWhitelistedSelfServiceDtos() {
    // 08-006 : les seuls attributs user_identity auto-modifiables sont la whitelist.
    Set<String> selfWritable =
        UserAttributeCatalogue.USER_IDENTITY_ATTRIBUTES.stream()
            .filter(
                e -> e.writeAccess() == UserAttributeCatalogue.AttributeWriteAccess.SELF_SERVICE)
            .map(AttributeEntry::attribute)
            .collect(Collectors.toSet());
    assertThat(selfWritable)
        .containsExactlyInAnyOrderElementsOf(
            UserAttributeCatalogue.SELF_SERVICE_WRITABLE_ATTRIBUTES);

    // UserIdentityUpdateRequest (PATCH /me) ⊆ whitelist — anti mass-assignment.
    Set<String> updateRequestFields =
        java.util.Arrays.stream(UserIdentityUpdateRequest.class.getRecordComponents())
            .map(java.lang.reflect.RecordComponent::getName)
            .collect(Collectors.toSet());
    assertThat(selfWritable).containsAll(updateRequestFields);

    // user_contact : attributs SELF_SERVICE = champs de la requête de création.
    Set<String> contactWritable =
        UserAttributeCatalogue.USER_CONTACT_ATTRIBUTES.stream()
            .filter(
                e -> e.writeAccess() == UserAttributeCatalogue.AttributeWriteAccess.SELF_SERVICE)
            .map(AttributeEntry::attribute)
            .collect(Collectors.toSet());
    assertThat(contactWritable).containsExactlyInAnyOrder("contactType", "contactValue", "primary");
  }

  private static Set<String> persistedColumns(Class<?>... entities) {
    Set<String> columns = new HashSet<>();
    for (Class<?> entity : entities) {
      String table = entity.getAnnotation(jakarta.persistence.Table.class).name();
      for (Field field : entity.getDeclaredFields()) {
        Column column = field.getAnnotation(Column.class);
        if (column != null) {
          columns.add(table + "." + column.name());
        }
      }
    }
    return columns;
  }
}

package fr.ece.security_service.configs.web;

import fr.ece.security_service.configs.properties.AspenServiceProperties;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configuration OpenAPI / Swagger avec schéma d'authentification Bearer JWT Keycloak. */
@Configuration
public class OpenApiConfig {

  private static final String BEARER_SCHEME_NAME = "bearerAuth";

  @Bean
  public OpenAPI identityServiceOpenApi(AspenServiceProperties serviceProperties) {
    String version = serviceProperties.version() != null ? serviceProperties.version() : "1.0.0";
    return new OpenAPI()
        .info(
            new Info()
                .title("ASPEN Identity Service API")
                .description(
                    "Microservice MVP de gestion des identités ASPEN, coordonnées, cycle de vie et opérations interservices")
                .version(version)
                .contact(new Contact().name("ASPEN Identity Team")))
        .tags(
            List.of(
                new Tag()
                    .name("Identities")
                    .description("Gestion des identités ASPEN, profil /me et coordonnées"),
                new Tag()
                    .name("Admin Account Lifecycle")
                    .description(
                        "Administration du cycle de vie (suspension, réactivation, désactivation, SAFE DELETE)"),
                new Tag()
                    .name("Admin Account Operations")
                    .description("Consultation et reprise contrôlée des opérations interservices")))
        .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME_NAME))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER_SCHEME_NAME,
                    new SecurityScheme()
                        .name(BEARER_SCHEME_NAME)
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Jeton JWT OIDC émis par Keycloak")));
  }
}

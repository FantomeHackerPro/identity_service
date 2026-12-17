package fr.ece.identity_service.configs.security;

import fr.ece.identity_service.configs.properties.SecurityProperties;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Configuration Spring Security OAuth2 Resource Server stateless pour les API REST. */
@Slf4j
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

  private static final List<String> ALLOWED_METHODS =
      List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
  private static final List<String> ALLOWED_HEADERS =
      List.of("Authorization", "Content-Type", "X-Correlation-Id", "Idempotency-Key");
  private static final List<String> EXPOSED_HEADERS = List.of("X-Correlation-Id");

  private final SecurityProperties securityProperties;
  private final RestAuthenticationEntryPoint authenticationEntryPoint;
  private final RestAccessDeniedHandler accessDeniedHandler;
  private final ObjectProvider<ActiveAccountChecker> activeAccountCheckerProvider;

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth -> {
              auth.requestMatchers("/actuator/health", "/actuator/health/**").permitAll();
              auth.requestMatchers(
                      "/actuator/info",
                      "/actuator/metrics",
                      "/actuator/metrics/**",
                      "/actuator/prometheus")
                  .authenticated();
              auth.requestMatchers("/actuator/**").denyAll();
              if (securityProperties.swaggerPublic()) {
                auth.requestMatchers("/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                    .permitAll();
              }
              auth.anyRequest().authenticated();
            })
        .oauth2ResourceServer(
            oauth2 ->
                oauth2
                    .jwt(Customizer.withDefaults())
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler));
    activeAccountCheckerProvider.ifAvailable(
        checker ->
            http.addFilterAfter(
                new ActiveAccountFilter(checker, accessDeniedHandler),
                BearerTokenAuthenticationFilter.class));
    return http.build();
  }

  @Bean
  public CorsConfigurationSource corsConfigurationSource() {
    List<String> origins =
        securityProperties.cors().allowedOrigins().stream()
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .toList();

    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(origins);
    config.setAllowedMethods(ALLOWED_METHODS);
    config.setAllowedHeaders(ALLOWED_HEADERS);
    config.setExposedHeaders(EXPOSED_HEADERS);
    config.setAllowCredentials(false);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }

  @Bean
  @ConditionalOnMissingBean(JwtDecoder.class)
  public JwtDecoder jwtDecoder(
      @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
      @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuerUri) {
    String expectedAudience = securityProperties.jwt().audience();
    if (expectedAudience == null || expectedAudience.isBlank()) {
      throw new IllegalStateException(
          "aspen.security.jwt.audience (KEYCLOAK_AUDIENCE) must be configured in every profile");
    }
    NimbusJwtDecoder nimbusDecoder =
        NimbusJwtDecoder.withJwkSetUri(jwkSetUri).restOperations(jwksRestOperations()).build();
    OAuth2TokenValidator<Jwt> validator =
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuerUri),
            new AudienceJwtValidator(expectedAudience),
            new JwtClaimsValidator(),
            new JwtHeaderValidator(securityProperties.jwt().blockedKeyIds()));
    nimbusDecoder.setJwtValidator(validator);
    JwtDecoder delegate = nimbusDecoder;
    return token -> {
      try {
        return delegate.decode(token);
      } catch (BadJwtException ex) {
        throw ex;
      } catch (JwtException ex) {
        log.warn("JWT verification failed on dependency error: {}", ex.getMessage());
        throw new BadJwtException("Token could not be verified", ex);
      }
    };
  }

  private RestTemplate jwksRestOperations() {
    Duration connectTimeout = securityProperties.jwt().jwksConnectTimeout();
    Duration readTimeout = securityProperties.jwt().jwksReadTimeout();
    var httpClient =
        java.net.http.HttpClient.newBuilder()
            .connectTimeout(connectTimeout)
            .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
            .build();
    var requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(readTimeout);
    return new RestTemplate(requestFactory);
  }
}

# Sécurité des projets Java Spring Boot (approche JWT) 

Documentation de référence de la sécurité : authentification par JWT, autorisation par rôles, organisation du code dans l'architecture modulaire, configuration et bonnes pratiques. 

Hypothèses : Spring Boot 3 ou supérieur (Spring Security 6+), API REST sans état, bibliothèque `jjwt` pour la manipulation des jetons. 

## 1. Vue d'ensemble 

L'authentification repose sur **deux jetons** : 

- **Access token (JWT)** : jeton signé, de courte durée (par exemple 15 minutes), envoyé à chaque requête dans l'en-tête `Authorization: Bearer <jeton>` . Le serveur ne conserve rien en mémoire : il vérifie simplement la signature et la date d'expiration. 

- **Refresh token** : jeton de longue durée (par exemple 7 jours), utilisé uniquement pour obtenir un nouvel access token. Il est **stocké en base** (sous forme hachée) et peut donc être révoqué. 

#### **Pourquoi ce choix ?** 

- Le serveur reste **stateless** : pas de session, donc facile à mettre à l'échelle. 

- Adapté aux API consommées par des applications mobiles ou des front-ends séparés. La courte durée de l'access token limite les dégâts en cas de vol ; le refresh token en base permet de couper l'accès (déconnexion, compromission). 

## 2. Rappel : structure d'un JWT 

Un JWT est composé de trois parties encodées en Base64URL et séparées par des points : `header.payload.signature` . 

|Partie|Contenu|Exemple|
|---|---|---|
|Header|Algorithme de signature et type|`HS256`,<br>`JWT`|
|Payload|Les_claims_(informations portées par le jeton)|`sub`,<br>`iat`,<br>`exp`,<br>`iss`,<br>`roles`|
|Signature|Garantit que le jeton n'a pas été modifié|calculée avec la clé secrète|



#### Claims utilisés : 

Page 1 of 13 

`sub` : identifiant de l'utilisateur (email ou nom d'utilisateur) ; 

`iss` : émetteur du jeton ; 

`iat` / `exp` : date d'émission et d'expiration ; 

`roles` : liste des rôles de l'utilisateur. 

**Attention** : le payload est **encodé, pas chiffré** . N'importe qui peut le lire. On n'y place jamais de mot de passe ni de donnée sensible. 

## 3. Place de la sécurité dans l'architecture 

La sécurité respecte la structure modulaire du projet : un module `auth` pour l'authentification, un module `utilisateur` pour les comptes, et la configuration technique dans le package commun `configs` . 

```
com.exemple.projet
├── configs/
│   └── security/
│       ├── SecurityConfig.java
│       ├── JwtProperties.java
│       ├── JwtAuthenticationFilter.java
│       ├── RestAuthenticationEntryPoint.java   (401)
│       └── RestAccessDeniedHandler.java        (403)
├── enums/
│   └── Role.java
├── auth/                      ← module authentification
│   ├── entities/              (RefreshToken)
│   ├── repository/            (RefreshTokenRepository)
│   ├── dtos/
│   │   ├── request/           (LoginRequest, RefreshTokenRequest)
│   │   └── response/          (AuthResponse)
│   ├── controllers/
│   │   └── api/               (AuthRestController)
│   ├── mapper/
│   └── services/
│       ├── AuthService.java
│       ├── JwtService.java
│       └── providers/
│           ├── AuthServiceProvider.java
│           └── JwtServiceProvider.java
└── utilisateur/               ← module comptes
    ├── entities/              (Utilisateur)
    ├── repository/            (UtilisateurRepository)
    └── services/providers/    (UtilisateurDetailsServiceProvider)
```

Page 2 of 13 

#### Répartition des responsabilités : 

- **`configs/security`** : tout ce qui branche Spring Security (chaîne de filtres, filtre JWT, 

- gestion des erreurs 401/403, propriétés). Aucune logique métier. 

- **`enums/Role`** : les rôles, partagés par plusieurs modules. 

- **Module** **`auth`** : connexion, rafraîchissement, déconnexion, génération et validation des jetons. 

- **Module** **`utilisateur`** : entité du compte, repository, et implémentation de `UserDetailsService` qui charge un utilisateur pour Spring Security. 

Note : le filtre JWT (dans `configs` ) utilise l'interface `JwtService` du module `auth` . C'est une dépendance technique justifiée, qui passe bien par l' **interface** du service. 

## 4. Dépendances Maven 

```
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-api</artifactId>
    <version>${jjwt.version}</version>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-impl</artifactId>
    <version>${jjwt.version}</version>
    <scope>runtime</scope>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-jackson</artifactId>
    <version>${jjwt.version}</version>
    <scope>runtime</scope>
</dependency>
```

Le code de cette documentation suit l'API de `jjwt` 0.12.x. Choisir la version courante au moment de la mise en place. 

## 5. Configuration 

Fichier `application.yml` : 

Page 3 of 13 

```
security:
  jwt:
    secret: ${JWT_SECRET}
    issuer: projet-api
    access-token-expiration: 900000        # 15 minutes (ms)
    refresh-token-expiration: 604800000    # 7 jours (ms)
```

Règles : 

- Le secret vient d'une **variable d'environnement** (ou d'un gestionnaire de secrets) : il n'est **jamais** écrit en clair dans le dépôt Git. 

- Avec HS256, le secret doit faire **au moins 256 bits** (32 octets), encodé en Base64. Un secret différent par environnement (dev, test, production). 

Classe de propriétés typées, dans `configs/security` : 

```
@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
    String secret,
    String issuer,
    long accessTokenExpiration,
    long refreshTokenExpiration
) {}
```

Penser à activer la classe avec `@ConfigurationPropertiesScan` ou `@EnableConfigurationProperties(JwtProperties.class)` . 

## 6. Flux d'authentification 

### 6.1 Connexion 

- `Client                         API │  POST /api/auth/login        │ │  {email, motDePasse}  ──────▶│  AuthenticationManager vérifie │                              │  le mot de passe (BCrypt) │◀── {accessToken,             │  génère access token (JWT) │     refreshToken}            │  génère + stocke refresh token` 

Page 4 of 13 

### 6.2 Requête protégée 



<!-- Start of picture text -->
Client                         API<br>  │  GET /api/produits           │<br>  │  Authorization: Bearer JWT ─▶│  JwtAuthenticationFilter :<br>  │                              │  - vérifie signature + expiration<br>  │                              │  - charge l'utilisateur<br>  │                              │  - remplit le SecurityContext<br>  │◀── 200 + données             │  contrôleur exécuté<br><!-- End of picture text -->

### 6.3 Rafraîchissement 

Quand l'access token expire (réponse 401), le client envoie son refresh token à `POST /api/auth/refresh` . Le serveur vérifie qu'il existe en base, n'est pas expiré ni révoqué, puis renvoie un nouvel access token. 

**Rotation recommandée** : à chaque rafraîchissement, l'ancien refresh token est révoqué et un nouveau est émis. Si un refresh token déjà utilisé est présenté de nouveau, c'est le signe d'un vol : on révoque alors tous les refresh tokens de l'utilisateur. 

### 6.4 Déconnexion 

`POST /api/auth/logout` révoque le refresh token en base. L'access token reste techniquement valide jusqu'à son expiration, d'où sa courte durée. 

### 6.5 Endpoints d'authentification 

|Méthode|Route|Accès|Rôle|
|---|---|---|---|
|POST|`/api/auth/login`|Public|Connexion, renvoie les deux jetons|
|POST|`/api/auth/refresh`|Public|Nouveau access token à partir du refresh|
||||token|
|POST|`/api/auth/logout`|Authentifié|Révoque le refresh token|
|GET|`/api/auth/me`|Authentifié|Informations de l'utilisateur courant|



## 7. Composants 

### 7.1 Service JWT (module `auth` ) 

L'interface `JwtService` définit le contrat : 

Page 5 of 13 

```
public interface JwtService {
    String genererAccessToken(UserDetails user);
    String extraireUsername(String token);
    boolean estValide(String token, UserDetails user);
}
```

#### L'implémentation `JwtServiceProvider` (dans `services/providers` ) : 

```
@Service
@RequiredArgsConstructor
public class JwtServiceProvider implements JwtService {
    private final JwtProperties props;
    private SecretKey key() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(props.secret()));
    }
    @Override
    public String genererAccessToken(UserDetails user) {
        Date now = new Date();
        return Jwts.builder()
            .subject(user.getUsername())
            .issuer(props.issuer())
            .claim("roles", user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList())
            .issuedAt(now)
            .expiration(new Date(now.getTime() +
props.accessTokenExpiration()))
            .signWith(key())
            .compact();
    }
    @Override
    public String extraireUsername(String token) {
        return claims(token).getSubject();
    }
    @Override
    public boolean estValide(String token, UserDetails user) {
        Claims c = claims(token);
        return c.getSubject().equals(user.getUsername())
            && c.getExpiration().after(new Date());
    }
    private Claims claims(String token) {
```

Page 6 of 13 

```
        return Jwts.parser().verifyWith(key()).build()
            .parseSignedClaims(token).getPayload();
    }
}
```

La lecture d'un jeton invalide (signature fausse, jeton expiré ou mal formé) lève une `JwtException` : le filtre l'intercepte. 

### 7.2 Chargement de l'utilisateur (module `utilisateur` ) 

Une implémentation de `UserDetailsService` charge le compte depuis la base. Elle traduit l'entité `Utilisateur` en `UserDetails` avec ses rôles préfixés par `ROLE_` . 

```
@Service
@RequiredArgsConstructor
public class UtilisateurDetailsServiceProvider implements UserDetailsService
{
    private final UtilisateurRepository utilisateurRepository;
    @Override
    public UserDetails loadUserByUsername(String email) {
        Utilisateur u = utilisateurRepository.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException(email));
        return User.withUsername(u.getEmail())
            .password(u.getMotDePasse())
            .authorities(u.getRoles().stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" +
r.name())).toList())
            .disabled(!u.isActif())
            .build();
    }
}
```

### 7.3 Filtre JWT ( `configs/security` ) 

Le filtre s'exécute **une fois par requête** , avant l'authentification par formulaire de Spring Security. 

```
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
```

Page 7 of 13 

```
    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }
        try {
            String token = header.substring(7);
            String username = jwtService.extraireUsername(token);
            if (username != null
                    && SecurityContextHolder.getContext().getAuthentication()
== null) {
                UserDetails user =
userDetailsService.loadUserByUsername(username);
                if (jwtService.estValide(token, user)) {
                    var auth = new UsernamePasswordAuthenticationToken(
                        user, null, user.getAuthorities());
                    auth.setDetails(new WebAuthenticationDetailsSource()
                        .buildDetails(request));
SecurityContextHolder.getContext().setAuthentication(auth);
                }
            }
        } catch (JwtException | IllegalArgumentException e) {
            // Jeton invalide ou expiré : la requête reste non authentifiée,
            // l'entry point renverra 401.
        }
        chain.doFilter(request, response);
    }
}
```

### 7.4 Configuration Spring Security ( `configs/security` ) 

```
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtFilter;
    private final RestAuthenticationEntryPoint entryPoint;
```

Page 8 of 13 

```
    private final RestAccessDeniedHandler accessDeniedHandler;
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws
Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/login",
"/api/auth/refresh").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint(entryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .addFilterBefore(jwtFilter,
                UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
```

Points clés : 

`STATELESS` : Spring Security ne crée aucune session HTTP. 

- CSRF désactivé : sans session ni cookie d'authentification, l'attaque CSRF ne s'applique pas à une API protégée par en-tête `Authorization` . 

- Les routes publiques sont listées explicitement ; **tout le reste est protégé** par défaut ( `anyRequest().authenticated()` ). 

### 7.5 Service d'authentification (module `auth` ) 

Exemple de connexion dans `AuthServiceProvider` : 

Page 9 of 13 

```
@Override
@Transactional
public AuthResponse login(LoginRequest request) {
    Authentication auth = authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(
            request.email(), request.motDePasse()));
    UserDetails user = (UserDetails) auth.getPrincipal();
    String accessToken = jwtService.genererAccessToken(user);
    String refreshToken = creerRefreshToken(user.getUsername());
    return new AuthResponse(accessToken, refreshToken);
}
```

L'entité `RefreshToken` (module `auth` ) contient : l'identifiant, le **hachage** du jeton (jamais le jeton en clair), l'utilisateur, la date d'expiration et un indicateur de révocation. Le refresh token lui-même est une valeur aléatoire opaque (par exemple un UUID ou 32 octets issus de `SecureRandom` ), pas un JWT. 

Les DTOs respectent la convention du projet : `LoginRequest` et `RefreshTokenRequest` dans `dtos/request` (avec validation `@NotBlank` , `@Email` ), `AuthResponse` dans `dtos/response` . 

## 8. Autorisation 

Une fois l'utilisateur authentifié, l'accès est contrôlé par ses **rôles** . 

Énumération partagée, dans `enums` : 

```
public enum Role { USER, ADMIN }
```

Deux niveaux de contrôle complémentaires : 

**Par route** , dans `SecurityConfig` : `hasRole("ADMIN")` sur `/api/admin/**` . 

**Par méthode** , dans les services ou contrôleurs, grâce à `@EnableMethodSecurity` : 

```
@PreAuthorize("hasRole('ADMIN')")
public void supprimer(Long id) { ... }
```

```
@PreAuthorize("hasRole('ADMIN') or #email == authentication.name")
public UtilisateurResponse trouverParEmail(String email) { ... }
```

Rappels : 

`hasRole("ADMIN")` cherche l'autorité `ROLE_ADMIN` : le préfixe `ROLE_` est ajouté automatiquement. Avec `hasAuthority` , il faut l'écrire en entier. 

Page 10 of 13 

Le contrôle d'accès se fait **côté serveur** , toujours. Masquer un bouton côté client ne protège rien. 

## 9. Gestion des erreurs 401 et 403 

|Code|Situation|Composant|
|---|---|---|
|401|Pas de jeton, jeton invalide ou|`RestAuthenticationEntryPoint`|
|Unauthorized|expiré||
|403 Forbidden|Authentifié mais rôle insuffisant|`RestAccessDeniedHandler`|



Par défaut, Spring Security renvoie une page ou une réponse vide. Pour une API, ces deux classes (dans `configs/security` ) renvoient un JSON cohérent, par exemple `{"status": 401, "message": "Authentification requise"}` . Le client peut ainsi déclencher un rafraîchissement du jeton sur un 401. 

Les erreurs de connexion (mauvais identifiants) sont à gérer dans un 

`@RestControllerAdvice` ( `BadCredentialsException` vers 401) avec un message **volontairement générique** : ne jamais indiquer si c'est l'email ou le mot de passe qui est faux. 

## 10. Stockage des jetons côté client 

|Option|Avantage|Risque|
|---|---|---|
|Mémoire de l'application<br>(variable JS)|Non lisible par d'autres<br>scripts persistants|Perdu au rechargement de la<br>page|
|`localStorage`|Simple, persistant|Lisible par tout script injecté<br>(faille XSS)|
|Cookie<br>`HttpOnly`+|Illisible par JavaScript|Exige une protection CSRF et|
|`Secure`+<br>`SameSite`||une configuration CORS<br>adaptée|



Recommandation pour une application web : access token **en mémoire** , refresh token dans un **cookie HttpOnly, Secure, SameSite** . Pour une application mobile : stockage sécurisé du système (Keychain / Keystore). 

Page 11 of 13 

## 11. Bonnes pratiques 

- **Courte durée pour l'access token** (5 à 15 minutes), refresh token révocable et en rotation. 

- **HTTPS obligatoire** en production : un jeton intercepté en clair est un jeton volé. 

- **Mots de passe hachés avec BCrypt** (ou Argon2), jamais stockés en clair ni chiffrés de façon réversible. 

- **Ne rien mettre de sensible dans le payload** : il est lisible par tous. 

- **Secret protégé** : variable d'environnement, rotation périodique, jamais dans Git. Pour plusieurs services qui doivent seulement _vérifier_ les jetons, préférer une signature asymétrique (RS256 / ES256) : la clé privée reste sur le service d'authentification. 

- **Vérifier toujours** la signature, l'expiration et l'émetteur ; refuser l'algorithme `none` . 

- **Limiter les tentatives de connexion** (limitation de débit, verrouillage temporaire du compte) contre la force brute. 

- **Configurer CORS** en autorisant uniquement les origines connues, pas `*` avec des identifiants. 

- **Journaliser** les connexions, échecs et révocations, sans jamais écrire les jetons dans les logs. 

- **Valider toutes les entrées** avec `@Valid` sur les DTOs request, et ne jamais exposer les entités. 

- **Mettre à jour** régulièrement Spring Security et `jjwt` . 

## 12. Tests 

- **Tests unitaires** de `JwtServiceProvider` : génération, extraction du sujet, jeton expiré, signature falsifiée. 

- **Tests d'intégration** avec `MockMvc` : 



   - route protégée sans jeton : 401 ; 

   - route protégée avec jeton valide : 200 ; 

   - route admin avec un rôle utilisateur : 403 ; 

   - connexion avec mauvais mot de passe : 401 ; 

   - refresh avec jeton révoqué ou expiré : refus. 

- `@WithMockUser(roles = "ADMIN")` permet de tester l'autorisation sans passer par la 

- connexion. 

Page 12 of 13 

## 13. Checklist de mise en place 

1. Ajouter les dépendances `spring-boot-starter-security` et `jjwt` . 

2. Définir `JWT_SECRET` dans l'environnement et renseigner `application.yml` . 

3. Créer l'enum `Role` dans `enums` . 

4. Créer le module `utilisateur` : entité, repository, `UserDetailsService` . 

5. Créer `JwtProperties` et le filtre `JwtAuthenticationFilter` dans `configs/security` . 

6. Créer le module `auth` : `JwtService` , `AuthService` , entité `RefreshToken` , DTOs, contrôleur API. 

7. Écrire `SecurityConfig` (chaîne de filtres, routes publiques, `PasswordEncoder` ). 

8. Ajouter `RestAuthenticationEntryPoint` et `RestAccessDeniedHandler` . 

9. Protéger les méthodes sensibles avec `@PreAuthorize` . 

10. Configurer CORS pour les origines autorisées. 

11. Écrire les tests de sécurité (401, 403, expiration, révocation). 

## 14. Points d'attention 

- Le filtre étant un `@Component` qui étend `OncePerRequestFilter` , il ne s'exécute qu'une seule fois par requête même s'il est enregistré aussi comme filtre de servlet. 

- Une modification des rôles d'un utilisateur n'est pas visible dans un access token déjà émis (les rôles y sont figés). Avec le filtre ci-dessus, les autorités sont rechargées depuis la base à chaque requête, ce qui règle ce point au prix d'une lecture en base par requête. 

- Si le projet expose aussi des pages web (contrôleurs `web` ) avec un formulaire de connexion, prévoir une chaîne de sécurité distincte pour ces routes (session ou cookie) et garder la chaîne JWT pour `/api/**` . 

- Ne jamais désactiver la sécurité « temporairement » avec `permitAll()` sur `/**` . 

Page 13 of 13 


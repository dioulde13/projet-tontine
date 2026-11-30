package gn.projet.cotisation.config;

import gn.projet.cotisation.security.CustomUserDetailsService;
import gn.projet.cotisation.security.JwtAuthenticationFilter;
import gn.projet.cotisation.security.RestAccessDeniedHandler; // 403 en JSON (authentifié, mais droits insuffisants)
import gn.projet.cotisation.security.RestAuthenticationEntryPoint; // 401 en JSON (pas authentifié du tout)
import org.springframework.context.annotation.Bean; // déclare un bean géré par Spring
import org.springframework.context.annotation.Configuration; // classe de configuration
import org.springframework.http.HttpMethod; // GET, POST, PUT, DELETE...
import org.springframework.security.authentication.AuthenticationManager; // orchestre le processus d'authentification
import org.springframework.security.authentication.AuthenticationProvider; // sait vérifier UNE identité (ici via UserDetailsService + mot de passe)
import org.springframework.security.authentication.dao.DaoAuthenticationProvider; // implémentation standard basée sur une base de données
import org.springframework.security.config.Customizer; // active un module de sécurité avec sa config par défaut (ex: .cors(Customizer.withDefaults()))
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration; // fournit l'AuthenticationManager de Spring
import org.springframework.security.config.annotation.web.builders.HttpSecurity; // API pour construire les règles de sécurité HTTP
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity; // active la config de sécurité web personnalisée
import org.springframework.security.config.http.SessionCreationPolicy; // politique de création de session HTTP
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder; // implémentation standard de hachage de mot de passe
import org.springframework.security.crypto.password.PasswordEncoder; // contrat pour hacher/vérifier un mot de passe
import org.springframework.security.web.SecurityFilterChain; // résultat final : la chaîne de filtres de sécurité
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter; // filtre standard de Spring Security, utilisé comme repère de position
import org.springframework.web.cors.CorsConfiguration; // règles CORS (origines/méthodes/en-têtes autorisés)
import org.springframework.web.cors.CorsConfigurationSource; // contrat : fournit la config CORS applicable à une requête
import org.springframework.web.cors.UrlBasedCorsConfigurationSource; // implémentation standard, par motif d'URL

import java.util.List;

// @EnableWebSecurity active la configuration de sécurité personnalisée de Spring Security pour cette application.
@EnableWebSecurity
@Configuration
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService; // pour charger un utilisateur par téléphone
    private final JwtAuthenticationFilter jwtAuthenticationFilter; // notre filtre qui lit les tokens JWT
    private final RestAuthenticationEntryPoint authenticationEntryPoint; // réponse JSON en cas de 401
    private final RestAccessDeniedHandler accessDeniedHandler; // réponse JSON en cas de 403

    public SecurityConfig(
            CustomUserDetailsService userDetailsService,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler
    ) {
        this.userDetailsService = userDetailsService;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    // Bean utilisé partout où on doit hacher ou vérifier un mot de passe (BCrypt = standard actuel, avec "sel" intégré)
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // Relie CustomUserDetailsService (comment charger un utilisateur) et le PasswordEncoder (comment vérifier
    // son mot de passe) au mécanisme d'authentification standard de Spring Security.
    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService); // "Dao" = interroge une base de données
        provider.setPasswordEncoder(passwordEncoder()); // lui donne le moyen de vérifier le mot de passe haché
        return provider;
    }

    // Composant central que AuthController utilisera pour vérifier téléphone + mot de passe lors du login.
    // On délègue sa construction à Spring plutôt que de l'instancier nous-mêmes (config interne complexe).
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    // Autorise le frontend Angular (servi sur une autre origine : localhost:4200 en dev, par exemple)
    // à appeler cette API. Sans ça, le navigateur bloque toute requête cross-origin lui-même, AVANT
    // même qu'elle n'atteigne un contrôleur (aucun Access-Control-Allow-Origin dans la réponse) —
    // ce bean est lu automatiquement par .cors(Customizer.withDefaults()) ci-dessous.
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:4200"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        // Pas de cookies/session ici : l'authentification se fait via un header Authorization (JWT),
        // jamais via des credentials de navigateur (cookies) — inutile donc de les autoriser.
        config.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config); // s'applique à toutes les routes de l'API
        return source;
    }

    // Définit les règles de sécurité HTTP : quelles routes sont publiques, lesquelles exigent d'être connecté.
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Active le CORS Spring Security en lisant le bean CorsConfigurationSource ci-dessus.
                // Doit être activé ICI (pas seulement comme @Bean) pour que la requête de préflight
                // OPTIONS soit traitée AVANT les règles d'authentification plus bas (sinon elle recevrait
                // un 401, comme n'importe quelle autre requête non authentifiée).
                .cors(Customizer.withDefaults())
                // CSRF protège contre des attaques liées aux sessions/cookies ; inutile ici car on est
                // en JWT "stateless" (aucun cookie de session), donc on le désactive explicitement.
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        // login : seule la méthode POST est publique sur cette route
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        // documentation Swagger accessible sans authentification, pratique en développement
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**"
                        ).permitAll()
                        // auto-consultation/modification de SON PROPRE profil : accessible à tout
                        // utilisateur connecté, quel que soit son rôle (ADMIN, PRESIDENT, MEMBRE).
                        // Les deux formes ("/moi" et "/moi/...") sont listées explicitement plutôt que de
                        // compter sur "/moi/**" seul pour couvrir le chemin exact sans segment final.
                        .requestMatchers("/api/utilisateurs/moi", "/api/utilisateurs/moi/**").authenticated()
                        // Création d'un compte avec un rôle arbitraire (roleIds choisi par l'appelant) :
                        // était "permitAll" avant cette règle — n'importe qui, non authentifié, pouvait
                        // créer un compte ADMIN en devinant/énumérant un id de rôle. Réservé à l'ADMIN.
                        .requestMatchers(HttpMethod.POST, "/api/utilisateurs").hasRole("ADMIN")
                        // Lister tous les utilisateurs ou en consulter un par id : réservé à l'ADMIN (avant
                        // cette règle, n'importe quel membre/président connecté pouvait réclamer l'annuaire
                        // complet — noms, téléphones, rôles, villages de tout le monde — via GET /api/utilisateurs ;
                        // désormais chaque utilisateur consulte SON PROPRE profil via GET /api/utilisateurs/moi
                        // ci-dessus, voir UtilisateurController.monProfil() et auth.ts côté frontend).
                        // PUT/DELETE sur /api/utilisateurs/{id} restent eux à "anyRequest().authenticated()"
                        // plus bas : le président les utilise légitimement pour éditer/supprimer les membres
                        // DE SON village (membre-form-dialog côté frontend) — mais UtilisateurServiceImpl
                        // vérifie désormais explicitement que la cible appartient bien à un village que
                        // l'appelant gère (sauf s'il est ADMIN), voir verifierPresidentGereCeMembre().
                        .requestMatchers(HttpMethod.GET, "/api/utilisateurs", "/api/utilisateurs/*").hasRole("ADMIN")
                        // Gestion CRUD des rôles eux-mêmes (créer/renommer/supprimer un rôle) : était
                        // entièrement "permitAll" avant cette règle (même GET), pas juste non-protégée par
                        // rôle — n'importe qui, non authentifié, pouvait modifier la table des rôles.
                        .requestMatchers("/api/roles/**").hasRole("ADMIN")
                        // Gestion CRUD des villages eux-mêmes (créer/modifier/supprimer un village, en lister
                        // la liste globale) : réservée à l'ADMIN — seules les pages admin/villages, admin/presidents
                        // et admin/membres appellent VillageService côté frontend. Les sous-ressources d'UN
                        // village précis (/api/villages/{id}/membres, /dashboard, /configuration, /reunions...)
                        // ne sont PAS concernées par ce motif à un seul segment : elles restent accessibles au
                        // président, protégées individuellement par VillageAccessService (vérifie que ce
                        // village fait bien partie de villagesGeres de l'appelant).
                        // Le trésorier a une vision globale (tous les villages, pas seulement les siens,
                        // il n'en gère structurellement aucun) : il peut donc aussi LISTER/CONSULTER les
                        // villages eux-mêmes, pour choisir dans lequel agir. Règle plus spécifique (GET
                        // seulement) placée AVANT la règle générale ADMIN-only ci-dessous, qui reste elle
                        // seule responsable de POST/PUT/DELETE sur /api/villages.
                        .requestMatchers(HttpMethod.GET, "/api/villages", "/api/villages/*").hasAnyRole("ADMIN", "TRESORIER")
                        .requestMatchers("/api/villages", "/api/villages/*").hasRole("ADMIN")
                        // Tableau de bord ADMIN : aucune restriction de rôle n'existait avant cette règle,
                        // malgré son nom — n'importe quel utilisateur authentifié pouvait l'appeler.
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Nouveau paiement / nouvelle pénalité manuelle / générer un reçu / nouvelle dépense :
                        // réservés EXCLUSIVEMENT au trésorier, même le président (qui gère pourtant le reste
                        // de son village : membres, réunions, configuration) ne peut plus les créer — seule
                        // la CRÉATION (POST) est concernée ; consulter ces listes reste ouvert à tous (géré
                        // par VillageAccessServiceImpl : son propre village pour un président, tout pour un
                        // trésorier/admin).
                        .requestMatchers(HttpMethod.POST, "/api/villages/*/paiements").hasRole("TRESORIER")
                        .requestMatchers(HttpMethod.POST, "/api/villages/*/penalites").hasRole("TRESORIER")
                        .requestMatchers(HttpMethod.POST, "/api/villages/*/recus").hasRole("TRESORIER")
                        .requestMatchers(HttpMethod.POST, "/api/villages/*/depenses").hasRole("TRESORIER")
                        // absolument tout le reste exige d'être authentifié (avec un token JWT valide)
                        .anyRequest().authenticated()
                )
                // STATELESS : on dit explicitement à Spring de ne JAMAIS créer de session HTTP côté serveur —
                // cohérent avec le choix JWT, où chaque requête s'authentifie elle-même via son propre token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Remplace les réponses par défaut (vides) de Spring Security par nos réponses JSON cohérentes
                // avec le reste de l'API, pour les deux cas de rejet possibles AVANT même d'atteindre un contrôleur.
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint) // pas authentifié du tout -> 401 JSON
                        .accessDeniedHandler(accessDeniedHandler)           // authentifié mais droits insuffisants -> 403 JSON
                )
                .authenticationProvider(authenticationProvider()) // branche notre logique de vérification d'identité
                // Insère notre filtre JWT AVANT le filtre standard de Spring Security, pour qu'il authentifie
                // la requête (en lisant le header Authorization) avant que Spring ne décide d'autoriser ou non.
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build(); // construit la chaîne de filtres finale à partir de toute cette configuration
    }
}

package sn.kafountine.gestionmunicipale.shared.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Chaîne Spring Security de l'API :
 * <ol>
 *   <li>{@link AuthentificationJeton} lit et vérifie le jeton d'accès ;</li>
 *   <li>{@link AccesParRoute} décide, route par route, d'après @Public et @Roles ;</li>
 *   <li>{@link ReponsesRefus} répond 401 ou 403 au format de l'API.</li>
 * </ol>
 * Sans état : ni session HTTP, ni formulaire de connexion (la connexion est la route POST /api/v1/auth/login, qui pose
 * les cookies du jeton). Désactivés car déjà assurés ailleurs : la protection CSRF par jeton (l'API vérifie l'origine
 * des écritures portées par un cookie, voir CsrfOrigine) et les en-têtes de sécurité (filtre securityHeaders).
 */
@Configuration
@EnableWebSecurity
public class SecuriteConfig {

  @Bean
  public SecurityFilterChain chaineSecurite(HttpSecurity http, JwtTokenService jetons, SessionsRevoquees sessions,
      @Qualifier("requestMappingHandlerMapping") HandlerMapping routes) throws Exception {
    ReponsesRefus refus = new ReponsesRefus();
    return http
        // CSRF : le jeton CSRF de Spring est remplacé par le contrôle d'origine de CsrfOrigine (filtre order 4, avant
        // cette chaîne). Toute écriture portée par un cookie de session doit venir d'une origine de CORS_ORIGIN, sinon
        // 403, y compris sans en-tête Origin ni Referer ; un appel avec jeton Bearer n'est pas exposé (un site tiers ne
        // peut pas poser l'en-tête). Cookies HttpOnly et SameSite en plus. Défense « Verifying Origin » de l'OWASP.
        .csrf(csrf -> csrf.disable())
        .headers(entetes -> entetes.disable())
        .formLogin(formulaire -> formulaire.disable())
        .httpBasic(basique -> basique.disable())
        .logout(deconnexion -> deconnexion.disable())
        .requestCache(cache -> cache.disable())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .securityContext(contexte -> contexte.securityContextRepository(new RequestAttributeSecurityContextRepository()))
        .addFilterBefore(new AuthentificationJeton(jetons, sessions), AnonymousAuthenticationFilter.class)
        .authorizeHttpRequests(acces -> acces.anyRequest().access(new AccesParRoute(routes)))
        .exceptionHandling(erreurs -> erreurs.authenticationEntryPoint(refus).accessDeniedHandler(refus))
        .build();
  }
}

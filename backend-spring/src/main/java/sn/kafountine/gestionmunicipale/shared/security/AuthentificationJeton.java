package sn.kafountine.gestionmunicipale.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Cookies;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/**
 * Filtre d'authentification de la chaîne Spring Security. Il lit le jeton d'accès (en-tête Bearer ou cookie), le
 * vérifie (signature HS256, expiration, type), refuse une session révoquée, puis place l'utilisateur dans le
 * SecurityContext et dans la requête (RequestContext.user, lu par les contrôleurs).
 *
 * <p>Il ne refuse rien lui-même : sans jeton valide, la requête reste anonyme et la raison est notée. C'est
 * {@link AccesParRoute} qui décide, car une route publique s'ouvre même avec un jeton expiré.
 */
public final class AuthentificationJeton extends OncePerRequestFilter {
  /** Raison d'un 401 éventuel (« Token requis », « Session expirée », « Token invalide »…). */
  public static final String MOTIF = "kafountine.motifNonAuthentifie";
  private final JwtTokenService jetons;
  private final SessionsRevoquees sessions;

  public AuthentificationJeton(JwtTokenService jetons, SessionsRevoquees sessions) {
    this.jetons = jetons;
    this.sessions = sessions;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
    String jeton = Cookies.accessToken(request);
    if (jeton != null) authentifier(request, jeton);
    chain.doFilter(request, response);
  }

  private void authentifier(HttpServletRequest request, String jeton) {
    Map<String, Object> contenu;
    try {
      contenu = jetons.verifyAccessToken(jeton);
    } catch (AppException refus) {
      request.setAttribute(MOTIF, refus.getMessage());
      return;
    }
    if (sessions.estRevoquee(contenu)) {
      request.setAttribute(MOTIF, "Session expirée");
      return;
    }
    Object role = contenu.get("role");
    Object session = contenu.get("sessionId");
    AuthUser utilisateur = new AuthUser(String.valueOf(contenu.get("userId")), session == null ? null : session.toString(),
        role == null ? null : role.toString(), "access");
    request.setAttribute(RequestContext.USER, utilisateur);
    SecurityContextHolder.getContext().setAuthentication(new JetonAuthentifie(utilisateur));
  }
}

package sn.kafountine.gestionmunicipale.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.errors.ErrorHandling;

/**
 * Réponses de Spring Security quand l'accès est refusé, au format JSON de l'API : 401 si la requête n'est pas
 * authentifiée (avec la raison notée par {@link AuthentificationJeton}), 403 si elle l'est (raison notée par
 * {@link AccesParRoute}).
 */
public final class ReponsesRefus implements AuthenticationEntryPoint, AccessDeniedHandler {

  @Override
  public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException refus) throws IOException {
    Object motif = request.getAttribute(AuthentificationJeton.MOTIF);
    ErrorHandling.write(response, request, AppException.unauthorized(motif == null ? "Token requis" : motif.toString()));
  }

  @Override
  public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException refus) throws IOException {
    Object motif = request.getAttribute(AccesParRoute.REFUS);
    ErrorHandling.write(response, request, AppException.forbidden(motif == null ? AccesParRoute.PERMISSIONS : motif.toString()));
  }
}

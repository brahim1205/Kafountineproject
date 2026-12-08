package sn.kafountine.gestionmunicipale.shared.web;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.JwtTokenService;
import sn.kafountine.gestionmunicipale.shared.security.Public;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.security.SessionsRevoquees;

/** Contrôle d'accès : fermé par défaut, rôles exigés, consultation seule, session révoquée. */
class AccessInterceptorTest {
  /** Routes factices, dans le paquet de l'application. */
  static class Routes {
    @Public public void ouverte() {}
    public void oubliee() {}
    @Authenticated public void connectee() {}
    @Roles({"REGISSEUR", "SUPER_ADMIN"}) public void caisse() {}
  }

  private JwtTokenService jetons;
  private SessionsRevoquees sessions;
  private AccessInterceptor interceptor;

  @BeforeEach
  void preparer() {
    jetons = mock(JwtTokenService.class);
    sessions = mock(SessionsRevoquees.class);
    interceptor = new AccessInterceptor(jetons, null, sessions);
  }

  private static HandlerMethod route(String nom) throws NoSuchMethodException {
    return new HandlerMethod(new Routes(), Routes.class.getMethod(nom));
  }

  private MockHttpServletRequest requete(String methode, String chemin, String role) {
    MockHttpServletRequest request = new MockHttpServletRequest(methode, chemin);
    if (role != null) {
      request.addHeader("authorization", "Bearer jeton-" + role);
      when(jetons.verifyAccessToken("jeton-" + role)).thenReturn(Map.of("userId", "u1", "sessionId", "s1", "role", role, "type", "access"));
    }
    return request;
  }

  private void passe(MockHttpServletRequest request, String route) throws Exception {
    HandlerMethod handler = route(route);
    assertDoesNotThrow(() -> interceptor.preHandle(request, new MockHttpServletResponse(), handler));
  }

  private void refuse(int statut, MockHttpServletRequest request, String route) throws Exception {
    HandlerMethod handler = route(route);
    AppException erreur = assertThrows(AppException.class, () -> interceptor.preHandle(request, new MockHttpServletResponse(), handler));
    assertEquals(statut, erreur.status());
  }

  @Test
  void uneRoutePubliqueSOuvreSansConnexion() throws Exception {
    passe(requete("GET", "/api/v1/public/recus/T-1", null), "ouverte");
  }

  @Test
  void uneRouteSansAnnotationEstFermee() throws Exception {
    refuse(401, requete("GET", "/api/v1/oubliee", null), "oubliee");
    passe(requete("GET", "/api/v1/oubliee", "AGENT"), "oubliee");
  }

  @Test
  void uneRouteConnecteeExigeUnJeton() throws Exception {
    refuse(401, requete("GET", "/api/v1/dashboard", null), "connectee");
    passe(requete("GET", "/api/v1/dashboard", "AGENT"), "connectee");
  }

  @Test
  void unJetonInvalideEstRefuse() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/dashboard");
    request.addHeader("authorization", "Bearer falsifie");
    when(jetons.verifyAccessToken("falsifie")).thenThrow(AppException.unauthorized("Token invalide"));
    refuse(401, request, "connectee");
  }

  @Test
  void lesRolesSontExiges() throws Exception {
    refuse(401, requete("POST", "/api/v1/caisse/clotures", null), "caisse");
    refuse(403, requete("POST", "/api/v1/caisse/clotures", "AGENT"), "caisse");
    passe(requete("POST", "/api/v1/caisse/clotures", "REGISSEUR"), "caisse");
  }

  @Test
  void uneSessionRevoqueeEstRefusee() throws Exception {
    when(sessions.estRevoquee(anyMap())).thenReturn(true);
    refuse(401, requete("GET", "/api/v1/dashboard", "AGENT"), "connectee");
  }

  @Test
  void lAdministrateurEstEnConsultationSeule() throws Exception {
    passe(requete("GET", "/api/v1/transactions", "ADMIN"), "connectee");
    refuse(403, requete("POST", "/api/v1/transactions", "ADMIN"), "connectee");
    refuse(403, requete("DELETE", "/api/v1/users/u2", "ADMIN"), "connectee");
    passe(requete("POST", "/api/v1/auth/logout", "ADMIN"), "connectee");
    passe(requete("POST", "/api/v1/audit/export", "ADMIN"), "connectee");
  }
}

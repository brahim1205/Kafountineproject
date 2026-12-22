package sn.kafountine.gestionmunicipale.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/**
 * Chaîne Spring Security de l'API, maillon par maillon : jeton lu ({@link AuthentificationJeton}), décision par
 * route ({@link AccesParRoute}), réponse 401/403 ({@link ReponsesRefus}). Fermé par défaut, rôles exigés,
 * consultation seule de l'administrateur, session révoquée.
 */
class AccesParRouteTest {
  /** Routes factices, dans le paquet de l'application. */
  static class Routes {
    @Public public void ouverte() {}
    public void oubliee() {}
    @Authenticated public void connectee() {}
    @Roles({"REGISSEUR", "SUPER_ADMIN"}) public void caisse() {}
  }

  private JwtTokenService jetons;
  private SessionsRevoquees sessions;
  private HandlerMapping routes;

  /** Réponse de la chaîne : 200 si l'accès est accordé, sinon le statut et le corps du refus. */
  private record Reponse(int statut, String corps) {}

  @BeforeEach
  void preparer() {
    jetons = mock(JwtTokenService.class);
    sessions = mock(SessionsRevoquees.class);
    routes = mock(HandlerMapping.class);
  }

  @AfterEach
  void nettoyer() {
    SecurityContextHolder.clearContext();
  }

  private MockHttpServletRequest requete(String methode, String chemin, String role) {
    MockHttpServletRequest request = new MockHttpServletRequest(methode, chemin);
    if (role != null) {
      request.addHeader("authorization", "Bearer jeton-" + role);
      when(jetons.verifyAccessToken("jeton-" + role)).thenReturn(Map.of("userId", "u1", "sessionId", "s1", "role", role, "type", "access"));
    }
    return request;
  }

  private Reponse traverser(MockHttpServletRequest request, String route) throws Exception {
    HandlerMethod methode = new HandlerMethod(new Routes(), Routes.class.getMethod(route));
    when(routes.getHandler(any())).thenReturn(new HandlerExecutionChain(methode));
    SecurityContextHolder.clearContext();
    MockHttpServletResponse response = new MockHttpServletResponse();
    new AuthentificationJeton(jetons, sessions).doFilter(request, response, (req, res) -> {});
    Authentication authentification = SecurityContextHolder.getContext().getAuthentication();
    var decision = new AccesParRoute(routes).authorize(() -> authentification, new RequestAuthorizationContext(request));
    if (decision.isGranted()) return new Reponse(200, "");
    ReponsesRefus refus = new ReponsesRefus();
    if (authentification instanceof JetonAuthentifie) refus.handle(request, response, null);
    else refus.commence(request, response, null);
    return new Reponse(response.getStatus(), response.getContentAsString());
  }

  private void passe(MockHttpServletRequest request, String route) throws Exception {
    assertEquals(200, traverser(request, route).statut());
  }

  private void refuse(int statut, String message, MockHttpServletRequest request, String route) throws Exception {
    Reponse reponse = traverser(request, route);
    assertEquals(statut, reponse.statut());
    assertTrue(reponse.corps().contains(message), reponse.corps());
  }

  @Test
  void uneRoutePubliqueSOuvreSansConnexion() throws Exception {
    passe(requete("GET", "/api/v1/public/recus/T-1", null), "ouverte");
  }

  @Test
  void uneRouteSansAnnotationEstFermee() throws Exception {
    refuse(401, "Token requis", requete("GET", "/api/v1/oubliee", null), "oubliee");
    passe(requete("GET", "/api/v1/oubliee", "AGENT"), "oubliee");
  }

  @Test
  void uneRouteConnecteeExigeUnJeton() throws Exception {
    refuse(401, "Token requis", requete("GET", "/api/v1/dashboard", null), "connectee");
    passe(requete("GET", "/api/v1/dashboard", "AGENT"), "connectee");
  }

  @Test
  void lUtilisateurAuthentifieEstDonneAuxControleurs() throws Exception {
    MockHttpServletRequest request = requete("GET", "/api/v1/dashboard", "AGENT");
    passe(request, "connectee");
    assertEquals("AGENT", RequestContext.user(request).role());
    assertEquals("s1", RequestContext.user(request).sessionId());
  }

  @Test
  void unJetonInvalideEstRefuseAvecSaRaison() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/dashboard");
    request.addHeader("authorization", "Bearer falsifie");
    when(jetons.verifyAccessToken("falsifie")).thenThrow(AppException.unauthorized("Token invalide"));
    refuse(401, "Token invalide", request, "connectee");
    assertNull(RequestContext.user(request));
  }

  @Test
  void unJetonInvalideNeFermePasUneRoutePublique() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/recus/T-1");
    request.addHeader("authorization", "Bearer expire");
    when(jetons.verifyAccessToken("expire")).thenThrow(AppException.unauthorized("Token expiré"));
    passe(request, "ouverte");
  }

  @Test
  void lesRolesSontExiges() throws Exception {
    refuse(401, "Token requis", requete("POST", "/api/v1/caisse/clotures", null), "caisse");
    refuse(403, "Permissions insuffisantes pour cette action", requete("POST", "/api/v1/caisse/clotures", "AGENT"), "caisse");
    passe(requete("POST", "/api/v1/caisse/clotures", "REGISSEUR"), "caisse");
  }

  @Test
  void uneSessionRevoqueeEstRefusee() throws Exception {
    when(sessions.estRevoquee(anyMap())).thenReturn(true);
    refuse(401, "Session expirée", requete("GET", "/api/v1/dashboard", "AGENT"), "connectee");
  }

  @Test
  void lAdministrateurEstEnConsultationSeule() throws Exception {
    passe(requete("GET", "/api/v1/transactions", "ADMIN"), "connectee");
    refuse(403, "Compte en consultation seule", requete("POST", "/api/v1/transactions", "ADMIN"), "connectee");
    refuse(403, "Compte en consultation seule", requete("DELETE", "/api/v1/users/u2", "ADMIN"), "connectee");
    passe(requete("POST", "/api/v1/auth/logout", "ADMIN"), "connectee");
    passe(requete("POST", "/api/v1/audit/export", "ADMIN"), "connectee");
  }

  @Test
  void lAdministrateurTrancheUnDossierDUrbanismeSansPouvoirLeSupprimer() throws Exception {
    passe(requete("PUT", "/api/v1/urbanisme/d1", "ADMIN"), "connectee");
    refuse(403, "Compte en consultation seule", requete("DELETE", "/api/v1/urbanisme/d1", "ADMIN"), "connectee");
    refuse(403, "Compte en consultation seule", requete("POST", "/api/v1/urbanisme", "ADMIN"), "connectee");
    refuse(403, "Compte en consultation seule", requete("PUT", "/api/v1/etat-civil/d1", "ADMIN"), "connectee");
  }

  @Test
  void uneRouteInconnueEstLaisseeASpringMvc() throws Exception {
    when(routes.getHandler(any())).thenReturn(null);
    MockHttpServletRequest request = requete("GET", "/api/v1/nexiste-pas", null);
    var decision = new AccesParRoute(routes).authorize(() -> null, new RequestAuthorizationContext(request));
    assertTrue(decision.isGranted());
  }
}

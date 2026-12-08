package sn.kafountine.gestionmunicipale.shared.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** Une écriture portée par le cookie de session doit venir de l'interface de la mairie. */
class CsrfOrigineTest {
  private final CsrfOrigine csrf = new CsrfOrigine(List.of("https://gestion.kafountine.sn/", " "));

  private static MockHttpServletRequest ecriture(boolean cookie) {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/transactions");
    if (cookie) request.setCookies(new Cookie("auth_token", "jeton"));
    return request;
  }

  @Test
  void uneEcritureDepuisLOrigineAutoriseePasse() {
    MockHttpServletRequest request = ecriture(true);
    request.addHeader("origin", "https://gestion.kafountine.sn");
    assertFalse(csrf.refuse(request));
  }

  @Test
  void leRefererSertQuandLOrigineManque() {
    MockHttpServletRequest request = ecriture(true);
    request.addHeader("referer", "https://gestion.kafountine.sn/caisse?date=2026-12-08");
    assertFalse(csrf.refuse(request));
  }

  @Test
  void uneEcritureDepuisUnAutreSiteEstRefusee() {
    MockHttpServletRequest request = ecriture(true);
    request.addHeader("origin", "https://site-malveillant.example");
    assertTrue(csrf.refuse(request));
  }

  @Test
  void unSousDomaineOuUnAutrePortNeSontPasLaMemeOrigine() {
    MockHttpServletRequest sousDomaine = ecriture(true);
    sousDomaine.addHeader("origin", "https://faux.gestion.kafountine.sn");
    assertTrue(csrf.refuse(sousDomaine));
    MockHttpServletRequest port = ecriture(true);
    port.addHeader("origin", "https://gestion.kafountine.sn:8443");
    assertTrue(csrf.refuse(port));
  }

  @Test
  void uneEcritureSansOrigineNiRefererEstRefusee() {
    assertTrue(csrf.refuse(ecriture(true)));
  }

  @Test
  void leCookieDeRafraichissementSuffitAExigerLOrigine() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
    request.setCookies(new Cookie("refresh_token", "jeton"));
    assertTrue(csrf.refuse(request));
  }

  @Test
  void lesLecturesNeSontPasConcernees() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/transactions");
    request.setCookies(new Cookie("auth_token", "jeton"));
    request.addHeader("origin", "https://site-malveillant.example");
    assertFalse(csrf.refuse(request));
  }

  @Test
  void unAppelBearerOuSansSessionNEstPasConcerne() {
    MockHttpServletRequest bearer = ecriture(true);
    bearer.addHeader("authorization", "Bearer jeton");
    assertFalse(csrf.refuse(bearer));
    assertFalse(csrf.refuse(ecriture(false)));
  }
}

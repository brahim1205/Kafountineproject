package sn.kafountine.gestionmunicipale.shared.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** Adresse du client derrière le proxy : seule la partie ajoutée par un proxy de confiance compte. */
class RequestContextTest {
  private static final String LOCAL = "loopback, linklocal, uniquelocal";

  private static MockHttpServletRequest via(String remote, String forwarded) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/dashboard");
    request.setRemoteAddr(remote);
    if (forwarded != null) request.addHeader("x-forwarded-for", forwarded);
    return request;
  }

  @Test
  void sansConfianceLEnTeteEstIgnore() {
    assertEquals("172.18.0.5", RequestContext.clientIp(via("172.18.0.5", "1.2.3.4"), "false"));
  }

  @Test
  void derriereLeProxyLocalLAdresseAjouteeParLeProxyCompte() {
    assertEquals("41.82.10.7", RequestContext.clientIp(via("172.18.0.5", "41.82.10.7"), LOCAL));
  }

  @Test
  void uneAdresseInventeeParLeClientNePermetPasDeChangerDIdentite() {
    // Le client écrit « 9.9.9.9 » ; le proxy ajoute sa vraie adresse à droite : c'est elle qui compte.
    assertEquals("41.82.10.7", RequestContext.clientIp(via("172.18.0.5", "9.9.9.9, 41.82.10.7"), LOCAL));
  }

  @Test
  void unNomDHoteNEstJamaisResoluNiCruDeConfiance() {
    assertEquals("localhost", RequestContext.clientIp(via("172.18.0.5", "10.0.0.1, localhost"), LOCAL));
  }
}

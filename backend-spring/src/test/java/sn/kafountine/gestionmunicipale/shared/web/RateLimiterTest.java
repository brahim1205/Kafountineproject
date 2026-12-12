package sn.kafountine.gestionmunicipale.shared.web;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.persistence.Kv;
import sn.kafountine.gestionmunicipale.shared.security.JwtTokenService;

/** Au-delà du plafond : 429 et Retry-After ; le plafond par compte vaut quelle que soit l'adresse. */
class RateLimiterTest {
  /** Compteurs en mémoire, fenêtre infinie. */
  static class KvMemoire implements Kv {
    final Map<String, Long> compteurs = new HashMap<>();
    public boolean usesRedis() { return false; }
    public boolean ping() { return true; }
    public String get(String key) { return null; }
    public void set(String key, String value, long ttlSeconds) {}
    public void delete(String key) {}
    public long incrementInWindow(String key, long windowMs) { return compteurs.merge(key, 1L, Long::sum); }
    public long ttlMs(String key) { return 30_000; }
  }

  private final KvMemoire kv = new KvMemoire();
  private final RateLimiter limiter = new RateLimiter(kv, mock(JwtTokenService.class), request -> request.getRemoteAddr());

  private static MockHttpServletRequest depuis(String ip) {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
    request.setRemoteAddr(ip);
    return request;
  }

  @Test
  void auDelaDuPlafondLaRequeteEstRefusee() {
    MockHttpServletResponse response = new MockHttpServletResponse();
    for (int i = 0; i < 3; i++) {
      assertDoesNotThrow(() -> limiter.check(depuis("10.0.0.1"), response, "test", 60_000, 3, RateLimiter.KeyKind.IP, null));
    }
    AppException refus = assertThrows(AppException.class,
        () -> limiter.check(depuis("10.0.0.1"), response, "test", 60_000, 3, RateLimiter.KeyKind.IP, null));
    assertEquals(429, refus.status());
    assertEquals("30", response.getHeader("Retry-After"));
  }

  @Test
  void lePlafondParCompteValeQuelleQueSoitLAdresse() {
    MockHttpServletResponse response = new MockHttpServletResponse();
    for (int i = 0; i < 4; i++) {
      String ip = "10.0.0." + i;
      assertDoesNotThrow(() -> limiter.check(depuis(ip), response, "compte", 60_000, 4, RateLimiter.KeyKind.ACCOUNT, "Regisseur@Kafountine.gouv.sn "));
    }
    assertThrows(AppException.class,
        () -> limiter.check(depuis("10.0.0.99"), response, "compte", 60_000, 4, RateLimiter.KeyKind.ACCOUNT, "regisseur@kafountine.gouv.sn"));
    assertDoesNotThrow(() -> limiter.check(depuis("10.0.0.99"), response, "compte", 60_000, 4, RateLimiter.KeyKind.ACCOUNT, "agent@kafountine.gouv.sn"));
  }
}

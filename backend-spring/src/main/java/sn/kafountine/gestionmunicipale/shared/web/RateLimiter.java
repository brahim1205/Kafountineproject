package sn.kafountine.gestionmunicipale.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Cookies;
import sn.kafountine.gestionmunicipale.shared.persistence.Kv;
import sn.kafountine.gestionmunicipale.shared.security.JwtTokenService;

/**
 * Limitation de débit à fenêtre fixe, compteurs dans Redis (ou en mémoire sans Redis). Au-delà du plafond :
 * 429 avec l'en-tête Retry-After.
 */
@Component
public class RateLimiter {
  /** IP ; utilisateur connecté sinon IP ; IP et compte visé ; compte visé seul (toutes IP confondues). */
  public enum KeyKind { IP, USER_OR_IP, LOGIN_ATTEMPT, ACCOUNT }

  private final Kv kv;
  private final JwtTokenService tokens;
  private final Function<HttpServletRequest, String> adresse;

  @Autowired
  public RateLimiter(Kv kv, JwtTokenService tokens) {
    this(kv, tokens, RequestContext::clientIp);
  }

  RateLimiter(Kv kv, JwtTokenService tokens, Function<HttpServletRequest, String> adresse) {
    this.kv = kv;
    this.tokens = tokens;
    this.adresse = adresse;
  }

  public void check(HttpServletRequest request, HttpServletResponse response, String prefix, long windowMs, long max, KeyKind kind, String loginEmail) {
    String key = prefix + ":" + key(request, kind, loginEmail);
    long count = kv.incrementInWindow(key, windowMs);
    if (count > max) {
      long ttl = kv.ttlMs(key);
      response.setHeader("Retry-After", Long.toString(Math.max(1, (long) Math.ceil(ttl / 1000.0))));
      throw new AppException(429, "Trop de tentatives, veuillez réessayer plus tard");
    }
  }

  private String key(HttpServletRequest request, KeyKind kind, String loginEmail) {
    String ip = adresse.apply(request);
    return switch (kind) {
      case IP -> ip;
      case LOGIN_ATTEMPT -> ip + ":" + compte(loginEmail);
      case ACCOUNT -> compte(loginEmail);
      case USER_OR_IP -> userOrIp(request, ip);
    };
  }

  private static String compte(String email) {
    return email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
  }

  /** Compteur par utilisateur connecté (jeton vérifié), sinon par IP. */
  private String userOrIp(HttpServletRequest request, String ip) {
    String token = Cookies.accessToken(request);
    if (token != null) {
      try {
        Map<String, Object> payload = tokens.verifyAccessToken(token);
        return "user:" + payload.get("userId");
      } catch (AppException ignored) {
        // jeton invalide : compteur par IP
      }
    }
    return "ip:" + ip;
  }
}

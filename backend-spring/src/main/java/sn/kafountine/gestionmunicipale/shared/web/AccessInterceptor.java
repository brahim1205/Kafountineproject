package sn.kafountine.gestionmunicipale.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Cookies;
import sn.kafountine.gestionmunicipale.shared.security.AuthUser;
import sn.kafountine.gestionmunicipale.shared.security.Public;
import sn.kafountine.gestionmunicipale.shared.security.JwtTokenService;
import sn.kafountine.gestionmunicipale.shared.security.RateLimit;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.security.SessionsRevoquees;

/**
 * Contrôles d'accès par route, dans l'ordre des routes Node : authenticate (dont la règle de consultation
 * seule de l'administrateur), authorize (rôles), puis limitation propre à la route.
 */
@Configuration
public class AccessInterceptor implements HandlerInterceptor, WebMvcConfigurer {
  /** Rôles en consultation seule : aucune écriture (readOnlyRoles.ts). */
  public static final Set<String> READ_ONLY_ROLES = Set.of("ADMIN");
  private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
  /** Écritures permises en consultation seule : elles ne modifient aucune donnée de la commune. */
  private static final List<Pattern> ALLOWED_WRITES = List.of(
      Pattern.compile("^/auth/(logout|change-password)$"),
      Pattern.compile("^/notifications/(read-all|[^/]+/read)$"),
      Pattern.compile("^/exports/(report|receipt)\\.pdf$"),
      Pattern.compile("^/audit/export$"));

  private static final String PACKAGE_APPLICATION = "sn.kafountine.gestionmunicipale";
  private final JwtTokenService tokens;
  private final RateLimiter rateLimiter;
  private final SessionsRevoquees sessions;

  public AccessInterceptor(JwtTokenService tokens, RateLimiter rateLimiter, SessionsRevoquees sessions) {
    this.sessions = sessions;
    this.tokens = tokens;
    this.rateLimiter = rateLimiter;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this);
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)) return true;
    Roles roles = method.getMethodAnnotation(Roles.class);
    if (!estPublique(method)) authenticate(request);
    if (roles != null) authorize(request, roles.value());
    RateLimit limit = method.getMethodAnnotation(RateLimit.class);
    if (limit != null) rateLimiter.check(request, response, limit.prefix(), limit.windowMs(), limit.max(), limit.key(), null);
    return true;
  }

  /**
   * Fermé par défaut : une route de l'application n'est ouverte que si elle porte {@link Public}.
   * Les routes des bibliothèques (documentation générée) gardent leur propre réglage.
   */
  static boolean estPublique(HandlerMethod method) {
    if (!method.getBeanType().getPackageName().startsWith(PACKAGE_APPLICATION)) return true;
    return method.hasMethodAnnotation(Public.class) || method.getBeanType().isAnnotationPresent(Public.class);
  }

  /** authenticate.ts : jeton d'accès (Bearer ou cookie) vérifié, puis règle de consultation seule. */
  public void authenticate(HttpServletRequest request) {
    String token = Cookies.accessToken(request);
    if (token == null) throw AppException.unauthorized("Token requis");
    Map<String, Object> payload = tokens.verifyAccessToken(token);
    if (sessions.estRevoquee(payload)) {
      throw AppException.unauthorized("Session expirée");
    }
    String role = payload.get("role") == null ? null : payload.get("role").toString();
    AuthUser user = new AuthUser(String.valueOf(payload.get("userId")),
        payload.get("sessionId") == null ? null : payload.get("sessionId").toString(), role, "access");
    request.setAttribute(RequestContext.USER, user);
    if (isWriteForbiddenForRole(role, request)) {
      throw AppException.forbidden("Compte en consultation seule : cette action est réservée au super administrateur ou aux services concernés.");
    }
  }

  private static void authorize(HttpServletRequest request, String[] allowed) {
    AuthUser user = RequestContext.user(request);
    if (user == null) throw AppException.unauthorized("Authentification requise");
    if (!Arrays.asList(allowed).contains(user.role())) {
      throw AppException.forbidden("Permissions insuffisantes pour cette action");
    }
  }

  static boolean isWriteForbiddenForRole(String role, HttpServletRequest request) {
    if (role == null || !READ_ONLY_ROLES.contains(role.toUpperCase(Locale.ROOT))) return false;
    if (READ_METHODS.contains(request.getMethod().toUpperCase(Locale.ROOT))) return false;
    String path = request.getRequestURI().replaceFirst("^/api/v\\d+", "");
    if (path.isEmpty()) path = "/";
    String apiPath = path;
    return ALLOWED_WRITES.stream().noneMatch(pattern -> pattern.matcher(apiPath).matches());
  }
}

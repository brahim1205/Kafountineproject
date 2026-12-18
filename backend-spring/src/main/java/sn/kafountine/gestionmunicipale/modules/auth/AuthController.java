package sn.kafountine.gestionmunicipale.modules.auth;

import sn.kafountine.gestionmunicipale.shared.security.Public;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.shared.config.Env;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.http.Cookies;
import sn.kafountine.gestionmunicipale.shared.security.AuthUser;
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.RateLimit;
import sn.kafountine.gestionmunicipale.shared.web.LectureCorps;
import sn.kafountine.gestionmunicipale.shared.web.RateLimiter;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/auth. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AuthService auth;
  private final RateLimiter rateLimiter;
  private final LectureCorps lecture;

  public AuthController(AuthService auth, RateLimiter rateLimiter, LectureCorps lecture) {
    this.auth = auth;
    this.rateLimiter = rateLimiter;
    this.lecture = lecture;
  }

  /** Limites par IP (plafond large), par compte visé et IP, puis par compte seul ; ensuite la validation. */
  @PostMapping("/login")
  @Public
  public ResponseEntity<Map<String, Object>> login(@Body JsonNode body, HttpServletRequest request, HttpServletResponse response) {
    rateLimiter.check(request, response, "auth-login-ip", Env.LOGIN_RATE_LIMIT_WINDOW_MS, Env.LOGIN_RATE_LIMIT_MAX * 10, RateLimiter.KeyKind.IP, null);
    String rawEmail = body != null && body.has("email") && body.get("email").isTextual() ? body.get("email").asText() : "";
    rateLimiter.check(request, response, "auth-login", Env.LOGIN_RATE_LIMIT_WINDOW_MS, Env.LOGIN_RATE_LIMIT_MAX, RateLimiter.KeyKind.LOGIN_ATTEMPT, rawEmail);
    // Plafond par compte, toutes IP confondues : changer d'adresse ne permet pas d'essayer sans fin les mots de passe d'un compte.
    rateLimiter.check(request, response, "auth-login-compte", Env.LOGIN_RATE_LIMIT_WINDOW_MS, Env.LOGIN_RATE_LIMIT_MAX * 4, RateLimiter.KeyKind.ACCOUNT, rawEmail);
    // Validation après les limites : une tentative au corps invalide compte quand même.
    Connexion connexion = lecture.lire(body, Connexion.class);
    AuthService.Tokens tokens = auth.login(connexion.email(), connexion.password());
    Cookies.setAuthCookies(response, tokens.accessToken(), tokens.refreshToken());
    return Api.ok(Api.map("user", tokens.user()));
  }

  @PostMapping("/change-password")
  @Authenticated
  @RateLimit(prefix = "auth-change-password", windowMs = 15 * 60 * 1000, max = 5, key = RateLimiter.KeyKind.USER_OR_IP)
  public ResponseEntity<Map<String, Object>> changePassword(@Body @Valid ChangementMotDePasse body, HttpServletRequest request, HttpServletResponse response) {
    AuthUser user = RequestContext.user(request);
    AuthService.Tokens renewed = auth.changePassword(user.userId(), user.sessionId(), user.role(), RequestContext.clientIp(request), body.currentPassword(), body.newPassword());
    Cookies.setAuthCookies(response, renewed.accessToken(), renewed.refreshToken());
    return Api.message("Mot de passe modifié");
  }

  @PostMapping("/logout")
  @Authenticated
  public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request, HttpServletResponse response) {
    AuthUser user = RequestContext.user(request);
    auth.logout(user.userId(), user.sessionId());
    Cookies.clearAuthCookies(response);
    return Api.message("Déconnexion réussie");
  }

  @GetMapping("/me")
  @Authenticated
  public ResponseEntity<Map<String, Object>> me(HttpServletRequest request) {
    return Api.ok(auth.me(RequestContext.user(request).userId()));
  }

  @PostMapping("/refresh")
  @RateLimit(prefix = "auth-refresh", windowMs = 5 * 60 * 1000, max = 20)
  @Public
  public ResponseEntity<Map<String, Object>> refresh(@Body @Valid Rafraichissement body, HttpServletRequest request, HttpServletResponse response) {
    String fromBody = body.refreshToken();
    String refreshToken = fromBody != null ? fromBody : Cookies.read(request, Cookies.REFRESH_TOKEN);
    if (refreshToken == null) throw AppException.unauthorized("Refresh token requis");
    AuthService.Tokens tokens = auth.refresh(refreshToken);
    Cookies.setAuthCookies(response, tokens.accessToken(), tokens.refreshToken());
    return Api.ok(Map.of());
  }

  @PostMapping("/forgot-password")
  @RateLimit(prefix = "auth-forgot-password", windowMs = 15 * 60 * 1000, max = 5)
  @Public
  public ResponseEntity<Map<String, Object>> forgotPassword(@Body @Valid MotDePasseOublie body) {
    return Api.message(auth.requestPasswordReset(body.email()));
  }
}

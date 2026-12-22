package sn.kafountine.gestionmunicipale.shared.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.http.server.RequestPath;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

/**
 * Décision d'accès de Spring Security, route par route, d'après les annotations de la méthode du contrôleur :
 * <ul>
 *   <li>fermé par défaut : une route de l'application n'est ouverte sans connexion que si elle porte {@link Public} ;</li>
 *   <li>{@link Roles} restreint aux rôles listés (403 sinon) ;</li>
 *   <li>l'administrateur (ADMIN) est en consultation seule : aucune écriture, sauf les quelques-unes listées
 *   (dont trancher un dossier d'urbanisme, que le service limite au seul changement de statut).</li>
 * </ul>
 * Refusée sans authentification, la requête reçoit un 401 ; refusée authentifiée, un 403 (voir {@link ReponsesRefus}).
 * La décision est prise dans la chaîne de filtres, avant le contrôleur : un appel anonyme n'atteint ni la lecture ni
 * la validation de son corps.
 */
public final class AccesParRoute implements AuthorizationManager<RequestAuthorizationContext> {
  /** Message d'un 403, noté pour {@link ReponsesRefus}. */
  public static final String REFUS = "kafountine.motifRefus";
  static final String PERMISSIONS = "Permissions insuffisantes pour cette action";
  static final String CONSULTATION =
      "Compte en consultation seule : cette action est réservée au super administrateur ou aux services concernés.";
  /** Rôles en consultation seule : aucune écriture. */
  public static final Set<String> READ_ONLY_ROLES = Set.of("ADMIN");
  private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
  /** Écritures permises en consultation seule : elles ne modifient aucune donnée de la commune. */
  private static final List<Pattern> ALLOWED_WRITES = List.of(
      Pattern.compile("^/auth/(logout|change-password)$"),
      Pattern.compile("^/notifications/(read-all|[^/]+/read)$"),
      Pattern.compile("^/exports/(report|receipt)\\.pdf$"),
      Pattern.compile("^/audit/export$"));
  /** Écritures permises à l'administrateur par méthode : valider ou rejeter un dossier d'urbanisme (PUT seulement, pas DELETE). */
  private static final Map<String, List<Pattern>> ALLOWED_WRITES_BY_METHOD = Map.of(
      "PUT", List.of(Pattern.compile("^/urbanisme/[^/]+$")));
  private static final String PACKAGE_APPLICATION = "sn.kafountine.gestionmunicipale";
  private static final AuthorizationDecision OUI = new AuthorizationDecision(true);
  private static final AuthorizationDecision NON = new AuthorizationDecision(false);

  private final HandlerMapping routes;

  public AccesParRoute(HandlerMapping routes) {
    this.routes = routes;
  }

  @Override
  @SuppressWarnings("deprecation") // check reste la méthode à écrire en Spring Security 6.5 ; authorize l'appelle.
  public AuthorizationDecision check(Supplier<Authentication> authentification, RequestAuthorizationContext contexte) {
    HttpServletRequest request = contexte.getRequest();
    HandlerMethod methode = methode(request);
    // Pas de méthode de contrôleur (404, 405, requête CORS préalable…) : Spring MVC répond comme avant.
    if (methode == null || estPublique(methode)) return OUI;
    if (!(authentification.get() instanceof JetonAuthentifie jeton)) return NON;
    String role = jeton.getPrincipal().role();
    if (isWriteForbiddenForRole(role, request)) return refus(request, CONSULTATION);
    Roles roles = methode.getMethodAnnotation(Roles.class);
    if (roles != null && !Arrays.asList(roles.value()).contains(role)) return refus(request, PERMISSIONS);
    return OUI;
  }

  private static AuthorizationDecision refus(HttpServletRequest request, String message) {
    request.setAttribute(REFUS, message);
    return NON;
  }

  /** La méthode de contrôleur qui servira la requête, cherchée comme le fera le DispatcherServlet. */
  private HandlerMethod methode(HttpServletRequest request) {
    // Le DispatcherServlet n'a pas encore analysé le chemin : on le fait, puis on remet la requête en l'état.
    RequestPath avant = ServletRequestPathUtils.hasParsedRequestPath(request) ? ServletRequestPathUtils.getParsedRequestPath(request) : null;
    ServletRequestPathUtils.parseAndCache(request);
    try {
      HandlerExecutionChain chaine = routes.getHandler(request);
      return chaine != null && chaine.getHandler() instanceof HandlerMethod methode ? methode : null;
    } catch (Exception routeIntrouvable) {
      return null;
    } finally {
      if (avant == null) ServletRequestPathUtils.clearParsedRequestPath(request);
      else request.setAttribute(ServletRequestPathUtils.PATH_ATTRIBUTE, avant);
    }
  }

  /**
   * Fermé par défaut : une route de l'application n'est ouverte que si elle porte {@link Public}.
   * Les routes des bibliothèques (documentation générée) gardent leur propre réglage.
   */
  static boolean estPublique(HandlerMethod method) {
    if (!method.getBeanType().getPackageName().startsWith(PACKAGE_APPLICATION)) return true;
    return method.hasMethodAnnotation(Public.class) || method.getBeanType().isAnnotationPresent(Public.class);
  }

  static boolean isWriteForbiddenForRole(String role, HttpServletRequest request) {
    if (role == null || !READ_ONLY_ROLES.contains(role.toUpperCase(Locale.ROOT))) return false;
    if (READ_METHODS.contains(request.getMethod().toUpperCase(Locale.ROOT))) return false;
    String path = request.getRequestURI().replaceFirst("^/api/v\\d+", "");
    if (path.isEmpty()) path = "/";
    String apiPath = path;
    List<Pattern> parMethode = ALLOWED_WRITES_BY_METHOD.getOrDefault(request.getMethod().toUpperCase(Locale.ROOT), List.of());
    return ALLOWED_WRITES.stream().noneMatch(pattern -> pattern.matcher(apiPath).matches())
        && parMethode.stream().noneMatch(pattern -> pattern.matcher(apiPath).matches());
  }
}

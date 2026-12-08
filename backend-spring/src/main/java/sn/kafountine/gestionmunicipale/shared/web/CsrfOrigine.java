package sn.kafountine.gestionmunicipale.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import sn.kafountine.gestionmunicipale.shared.http.Cookies;

/**
 * Protection CSRF par origine (csrfProtection.ts) : une écriture portée par un cookie de session doit
 * venir d'une origine autorisée. Un appel avec un jeton Bearer, ou sans cookie de session, n'est pas
 * concerné : un site tiers ne peut ni lire ni poser cet en-tête.
 */
public final class CsrfOrigine {
  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
  private final Set<String> autorisees;

  public CsrfOrigine(Collection<String> origines) {
    this.autorisees = origines.stream()
        .filter(value -> value != null && !value.isBlank())
        .map(CsrfOrigine::normaliser)
        .collect(Collectors.toUnmodifiableSet());
  }

  /** Vrai si la requête doit être refusée. */
  public boolean refuse(HttpServletRequest request) {
    if (SAFE_METHODS.contains(request.getMethod().toUpperCase(Locale.ROOT))) return false;
    String authorization = request.getHeader("authorization");
    if (authorization != null && authorization.startsWith("Bearer ")) return false;
    boolean session = Cookies.read(request, Cookies.AUTH_TOKEN) != null || Cookies.read(request, Cookies.REFRESH_TOKEN) != null;
    if (!session) return false;
    String origin = request.getHeader("origin");
    String referer = request.getHeader("referer");
    String origine = origin != null ? normaliser(origin) : referer != null ? normaliser(referer) : null;
    return origine == null || !autorisees.contains(origine);
  }

  static String normaliser(String value) {
    try {
      URI uri = URI.create(value);
      if (uri.getScheme() == null || uri.getHost() == null) return value.replaceAll("/+$", "");
      return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
    } catch (IllegalArgumentException e) {
      return value.replaceAll("/+$", "");
    }
  }
}

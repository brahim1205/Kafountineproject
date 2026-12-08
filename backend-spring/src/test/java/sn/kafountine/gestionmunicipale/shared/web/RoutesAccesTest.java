package sn.kafountine.gestionmunicipale.shared.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.Public;
import sn.kafountine.gestionmunicipale.shared.security.Roles;

/**
 * Inventaire des routes : chacune déclare son accès (publique, connectée ou rôles), et la matrice
 * route → accès est figée dans {@code securite/routes-acces.txt}. Toute ouverture ou extension de droits
 * apparaît donc dans le diff de ce fichier, à relire avant fusion.
 * Mise à jour : {@code mvn test -Dtest=RoutesAccesTest -Dsecurite.ecrire=true}.
 */
class RoutesAccesTest {
  private static final Path MATRICE = Path.of("src/test/resources/securite/routes-acces.txt");

  record Route(String ligne, String erreur) {}

  private static List<Route> routes() throws ClassNotFoundException {
    ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
    List<Route> routes = new ArrayList<>();
    for (BeanDefinition bean : scanner.findCandidateComponents("sn.kafountine.gestionmunicipale")) {
      Class<?> controleur = Class.forName(bean.getBeanClassName());
      RequestMapping prefixe = AnnotatedElementUtils.findMergedAnnotation(controleur, RequestMapping.class);
      String base = prefixe == null || prefixe.path().length == 0 ? "" : prefixe.path()[0];
      for (Method methode : controleur.getDeclaredMethods()) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(methode, RequestMapping.class);
        if (mapping == null) continue;
        String verbes = mapping.method().length == 0 ? "*" : String.join(",", Arrays.stream(mapping.method()).map(Enum::name).toList());
        String chemin = base + (mapping.path().length == 0 ? "" : mapping.path()[0]);
        routes.add(route(controleur, methode, verbes + " " + chemin));
      }
    }
    routes.sort((a, b) -> a.ligne().compareTo(b.ligne()));
    return routes;
  }

  private static Route route(Class<?> controleur, Method methode, String route) {
    boolean publique = methode.isAnnotationPresent(Public.class) || controleur.isAnnotationPresent(Public.class);
    boolean connectee = methode.isAnnotationPresent(Authenticated.class) || controleur.isAnnotationPresent(Authenticated.class);
    Roles roles = methode.getAnnotation(Roles.class);
    String lieu = controleur.getSimpleName() + "." + methode.getName();
    if (publique && (roles != null || connectee)) return new Route(route, lieu + " : @Public est incompatible avec @Roles et @Authenticated");
    if (!publique && !connectee && roles == null) return new Route(route, lieu + " : accès non déclaré (@Public, @Authenticated ou @Roles)");
    String acces = publique ? "PUBLIQUE" : roles != null ? String.join(",", Arrays.stream(roles.value()).sorted().toList()) : "CONNECTE";
    return new Route(route + " -> " + acces, null);
  }

  @Test
  void chaqueRouteDeclareSonAcces() throws Exception {
    List<String> erreurs = routes().stream().map(Route::erreur).filter(e -> e != null).toList();
    assertTrue(erreurs.isEmpty(), String.join("\n", erreurs));
  }

  @Test
  void laMatriceDesAccesEstCelleRelue() throws Exception {
    String actuelle = String.join("\n", routes().stream().map(Route::ligne).toList()) + "\n";
    if (Boolean.getBoolean("securite.ecrire")) {
      Files.createDirectories(MATRICE.getParent());
      Files.writeString(MATRICE, actuelle, StandardCharsets.UTF_8);
    }
    assertEquals(lire(), actuelle,
        "Les accès aux routes ont changé : relire le diff puis mettre à jour " + MATRICE + " (-Dsecurite.ecrire=true).");
  }

  private static String lire() throws IOException {
    return Files.exists(MATRICE) ? Files.readString(MATRICE, StandardCharsets.UTF_8) : "";
  }
}

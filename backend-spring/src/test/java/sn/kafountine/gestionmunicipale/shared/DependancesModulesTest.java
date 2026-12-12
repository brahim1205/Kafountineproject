package sn.kafountine.gestionmunicipale.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Dépendances entre modules, lues dans les imports des sources :
 * <ul>
 *   <li>{@code shared} n'importe aucun module ;</li>
 *   <li>un module n'utilise ni l'implémentation JDBC ni le contrôleur d'un autre module ;</li>
 *   <li>le graphe des modules est sans cycle ;</li>
 *   <li>le graphe est figé dans {@code architecture/dependances-modules.txt} : tout nouveau lien entre
 *       modules apparaît dans le diff de ce fichier, à relire avant fusion.</li>
 * </ul>
 * Mise à jour : {@code mvn test -Dtest=DependancesModulesTest -Darchitecture.ecrire=true}.
 */
class DependancesModulesTest {
  private static final Path SOURCES = Path.of("src/main/java/sn/kafountine/gestionmunicipale");
  private static final Path GRAPHE = Path.of("src/test/resources/architecture/dependances-modules.txt");
  private static final Pattern IMPORT = Pattern.compile("^import (?:static )?sn\\.kafountine\\.gestionmunicipale\\.modules\\.([a-z]+)\\.([A-Za-z]+)",
      Pattern.MULTILINE);

  record Import(Path fichier, String module, String cible, String classe) {}

  /** Module du fichier (null hors de modules/), puis chaque import d'un module. */
  private static List<Import> imports() throws IOException {
    List<Import> result = new ArrayList<>();
    try (Stream<Path> fichiers = Files.walk(SOURCES)) {
      for (Path fichier : fichiers.filter(f -> f.toString().endsWith(".java")).toList()) {
        Path relatif = SOURCES.relativize(fichier);
        String module = relatif.getNameCount() > 2 && relatif.getName(0).toString().equals("modules") ? relatif.getName(1).toString() : null;
        Matcher m = IMPORT.matcher(Files.readString(fichier, StandardCharsets.UTF_8));
        while (m.find()) result.add(new Import(relatif, module, m.group(1), m.group(2)));
      }
    }
    return result;
  }

  private static List<Import> entreModules() throws IOException {
    return imports().stream().filter(i -> i.module() != null && !i.module().equals(i.cible())).toList();
  }

  @Test
  void sharedNImporteAucunModule() throws IOException {
    List<String> fautes = imports().stream().filter(i -> i.module() == null).map(i -> i.fichier() + " → " + i.cible() + "." + i.classe()).toList();
    assertTrue(fautes.isEmpty(), "shared dépend d'un module : " + fautes);
  }

  @Test
  void aucunModuleNUtiliseLImplementationDUnAutre() throws IOException {
    List<String> fautes = entreModules().stream()
        .filter(i -> i.classe().startsWith("Jdbc") || i.classe().endsWith("Controller"))
        .map(i -> i.fichier() + " → " + i.cible() + "." + i.classe()).toList();
    assertTrue(fautes.isEmpty(), "passer par l'interface du module (Repository, Service…) : " + fautes);
  }

  private static Map<String, Set<String>> graphe() throws IOException {
    Map<String, Set<String>> graphe = new TreeMap<>();
    for (Import i : entreModules()) graphe.computeIfAbsent(i.module(), k -> new TreeSet<>()).add(i.cible());
    return graphe;
  }

  @Test
  void grapheSansCycle() throws IOException {
    Map<String, Set<String>> graphe = graphe();
    Set<String> termines = new HashSet<>();
    for (String module : graphe.keySet()) {
      List<String> cycle = cycleDepuis(module, graphe, new ArrayList<>(), termines);
      assertTrue(cycle.isEmpty(), "cycle entre modules : " + String.join(" → ", cycle));
    }
  }

  /** Parcours en profondeur ; renvoie le cycle trouvé, vide sinon. */
  private static List<String> cycleDepuis(String module, Map<String, Set<String>> graphe, List<String> chemin, Set<String> termines) {
    int deja = chemin.indexOf(module);
    if (deja >= 0) {
      List<String> cycle = new ArrayList<>(chemin.subList(deja, chemin.size()));
      cycle.add(module);
      return cycle;
    }
    if (termines.contains(module)) return List.of();
    chemin.add(module);
    for (String cible : graphe.getOrDefault(module, Set.of())) {
      List<String> cycle = cycleDepuis(cible, graphe, chemin, termines);
      if (!cycle.isEmpty()) return cycle;
    }
    chemin.remove(chemin.size() - 1);
    termines.add(module);
    return List.of();
  }

  @Test
  void grapheConformeAuFichier() throws IOException {
    Map<String, Set<String>> graphe = graphe();
    StringBuilder texte = new StringBuilder("# Module → modules dont il importe des classes. Généré par DependancesModulesTest.\n");
    graphe.forEach((module, cibles) -> texte.append(module).append(" -> ").append(String.join(", ", cibles)).append('\n'));
    if (Boolean.getBoolean("architecture.ecrire")) {
      Files.createDirectories(GRAPHE.getParent());
      Files.writeString(GRAPHE, texte, StandardCharsets.UTF_8);
    }
    assertEquals(Files.readString(GRAPHE, StandardCharsets.UTF_8), texte.toString(),
        "graphe des modules modifié : relire le lien ajouté, puis relancer avec -Darchitecture.ecrire=true");
  }
}

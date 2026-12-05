package sn.kafountine.gestionmunicipale.modules.transactions;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;
import sn.kafountine.gestionmunicipale.shared.text.Texte;

/**
 * Catalogue des taxes (PrismaTaxCatalog côté Node) : les tarifs actifs en base, sinon la nomenclature
 * municipale embarquée (municipal-tariffs.json, générée depuis municipalTariffs.ts).
 */
@Repository
public class TaxCatalog {
  private static final Logger LOG = LoggerFactory.getLogger(TaxCatalog.class);
  private static final String SQL = """
      SELECT c."id" AS "categoryId", c."nom" AS "categoryNom", c."icon" AS "categoryIcon", c."color" AS "categoryColor",
             c."description" AS "categoryDescription", i."nom" AS "serviceNom", i."tarif" AS "tarif", i."unite" AS "unite",
             i."calcul" AS "calcul", i."sortOrder" AS "sortOrder"
      FROM "MunicipalTariffCategory" c
      INNER JOIN "MunicipalTariffItem" i ON i."categoryId" = c."id"
      WHERE c."isActive" = true AND i."isActive" = true %s
      ORDER BY c."sortOrder" ASC, i."sortOrder" ASC, i."nom" ASC
      """;

  /** Catégorie du catalogue ; icône, couleur et description n'apparaissent que si elles sont renseignées. */
  public record Categorie(String id, String nom, @JsonInclude(JsonInclude.Include.NON_NULL) String icon,
      @JsonInclude(JsonInclude.Include.NON_NULL) String color, @JsonInclude(JsonInclude.Include.NON_NULL) String description) {}

  /**
   * Service au tarif officiel. `calcul` vaut « pourcentage » pour un droit proportionnel (tarif en %),
   * et n'apparaît pas sinon.
   */
  public record Service(String id, String nom, double tarif, String unite, @JsonInclude(JsonInclude.Include.NON_NULL) String calcul) {}

  private final Db db;
  private final List<Categorie> fallbackCategories = new ArrayList<>();
  private final Map<String, List<Service>> fallbackServices = new LinkedHashMap<>();

  public TaxCatalog(Db db, ObjectMapper mapper) throws IOException {
    this.db = db;
    try (InputStream in = getClass().getResourceAsStream("/catalog/municipal-tariffs.json")) {
      List<Map<String, Object>> seeds = mapper.readValue(in, new TypeReference<>() {});
      for (Map<String, Object> seed : seeds) {
        @SuppressWarnings("unchecked") Map<String, Object> category = (Map<String, Object>) seed.get("category");
        @SuppressWarnings("unchecked") List<Map<String, Object>> services = (List<Map<String, Object>>) seed.get("services");
        String id = (String) category.get("id");
        fallbackCategories.add(categorie(id, texte(category, "nom"), texte(category, "icon"), texte(category, "color"), texte(category, "description")));
        List<Service> list = new ArrayList<>();
        for (Map<String, Object> service : services) {
          list.add(service(id, (String) service.get("nom"), ((Number) service.get("tarif")).doubleValue(), (String) service.get("unite"), (String) service.get("calcul")));
        }
        fallbackServices.put(id, list);
      }
    }
  }

  /** Nomenclature embarquée (utilisée aussi pour initialiser les tarifs en base). */
  public List<Categorie> fallbackCategories() {
    return fallbackCategories;
  }

  public Map<String, List<Service>> fallbackServices() {
    return fallbackServices;
  }

  /** Texte d'un objet du fichier de nomenclature (JSON). */
  private static String texte(Map<String, Object> objet, String cle) {
    return objet.get(cle) == null ? null : objet.get(cle).toString();
  }

  /** Une chaîne vide ou null disparaît du JSON. */
  private static Categorie categorie(String id, String nom, String icon, String color, String description) {
    return new Categorie(id, nom, Texte.ouNull(icon), Texte.ouNull(color), Texte.ouNull(description));
  }

  private static Service service(String categoryId, String nom, double tarif, String unite, String calcul) {
    return new Service(categoryId + "-" + Js.slugify(nom), nom, tarif, unite, calcul != null && !calcul.isEmpty() ? calcul : null);
  }

  private List<Map<String, Object>> rows(String categoryId) {
    try {
      if (categoryId != null) return db.list(SQL.formatted("AND c.\"id\" = :id"), Db.params("id", categoryId));
      return db.list(SQL.formatted(""), new MapSqlParameterSource());
    } catch (RuntimeException e) {
      // La nomenclature fixe prend le relais (fallbackCategories / fallbackServices).
      LOG.warn("Lecture du catalogue des taxes impossible, nomenclature fixe utilisée", e);
      return List.of();
    }
  }

  public List<Categorie> listCategories() {
    List<Map<String, Object>> rows = rows(null);
    if (rows.isEmpty()) return fallbackCategories;
    Set<String> seen = new LinkedHashSet<>();
    List<Categorie> categories = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      String id = Db.str(row, "categoryId");
      if (!seen.add(id)) continue;
      categories.add(categorie(id, Db.str(row, "categoryNom"), Db.str(row, "categoryIcon"), Db.str(row, "categoryColor"), Db.str(row, "categoryDescription")));
    }
    return categories;
  }

  public List<Service> listServices(String categoryId) {
    List<Map<String, Object>> rows = rows(categoryId);
    if (rows.isEmpty()) return fallbackServices.getOrDefault(categoryId, List.of());
    List<Service> services = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      services.add(service(Db.str(row, "categoryId"), Db.str(row, "serviceNom"), Db.num(row, "tarif"), Db.str(row, "unite"), Db.str(row, "calcul")));
    }
    return services;
  }
}

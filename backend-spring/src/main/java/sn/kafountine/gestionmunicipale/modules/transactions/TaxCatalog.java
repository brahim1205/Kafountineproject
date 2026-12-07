package sn.kafountine.gestionmunicipale.modules.transactions;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

/**
 * Catalogue des taxes (PrismaTaxCatalog côté Node) : les tarifs actifs en base, sinon la nomenclature
 * municipale embarquée (municipal-tariffs.json, générée depuis municipalTariffs.ts).
 */
public interface TaxCatalog {
  /** Catégorie du catalogue ; icône, couleur et description n'apparaissent que si elles sont renseignées. */
  record Categorie(String id, String nom, @JsonInclude(JsonInclude.Include.NON_NULL) String icon,
      @JsonInclude(JsonInclude.Include.NON_NULL) String color, @JsonInclude(JsonInclude.Include.NON_NULL) String description) {}

  /**
   * Service au tarif officiel. `calcul` vaut « pourcentage » pour un droit proportionnel (tarif en %),
   * et n'apparaît pas sinon.
   */
  record Service(String id, String nom, double tarif, String unite, @JsonInclude(JsonInclude.Include.NON_NULL) String calcul) {}

  /** Nomenclature embarquée (utilisée aussi pour initialiser les tarifs en base). */
  List<Categorie> fallbackCategories();

  Map<String, List<Service>> fallbackServices();

  List<Categorie> listCategories();

  List<Service> listServices(String categoryId);
}

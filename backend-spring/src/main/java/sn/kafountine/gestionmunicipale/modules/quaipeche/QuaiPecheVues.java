package sn.kafountine.gestionmunicipale.modules.quaipeche;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Réponses de l'API du quai de pêche : DTO typés et leur construction à partir des lignes du repository.
 * Un champ facultatif (@JsonInclude NON_NULL) n'apparaît que s'il a une valeur.
 */
public final class QuaiPecheVues {
  private QuaiPecheVues() {}

  /** Élément d'une collection du quai (pêcheur, embarcation, commission, camion, expédition). */
  public sealed interface Vue permits Pecheur, Embarcation, Commission, Camion, Expedition {}

  public record Ref(String id) {}

  public record CompteCommissions(long commissions) {}

  public record CompteExpeditions(long expeditions) {}

  public record Pecheur(Object id, Object nom, Object prenom, @JsonInclude(JsonInclude.Include.NON_NULL) Object telephone,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object nin, @JsonInclude(JsonInclude.Include.NON_NULL) Object adresse, Object statut,
      String createdAt, String updatedAt, List<Ref> embarcations, @JsonProperty("_count") CompteCommissions count) implements Vue {}

  /** Pêcheur résumé, tel qu'il apparaît dans une embarcation ou une commission. */
  public record PecheurResume(Object id, Object nom, Object prenom, @JsonInclude(JsonInclude.Include.NON_NULL) Object telephone,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object nin, String statut, String createdAt, String updatedAt) {}

  public record Embarcation(Object id, Object nom, Object immatriculation, Object type, @JsonInclude(JsonInclude.Include.NON_NULL) Double taille,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object moteur, Object statut, @JsonInclude(JsonInclude.Include.NON_NULL) Object pecheurId,
      @JsonInclude(JsonInclude.Include.NON_NULL) PecheurResume pecheur, String createdAt, String updatedAt) implements Vue {}

  public record Commission(Object id, Object numero, double poids, Object typePoisson, @JsonInclude(JsonInclude.Include.NON_NULL) Double temperatura,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object observations, Object statut, String date, String createdAt, String updatedAt,
      Object pecheurId, PecheurResume pecheur) implements Vue {}

  public record Camion(Object id, Object immatriculation, Object marque, @JsonInclude(JsonInclude.Include.NON_NULL) Object modele,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double capacite, @JsonInclude(JsonInclude.Include.NON_NULL) Object chauffeur,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object telephone, Object statut, String createdAt, String updatedAt,
      @JsonProperty("_count") CompteExpeditions count) implements Vue {}

  /** Camion résumé, tel qu'il apparaît dans une expédition. */
  public record CamionResume(Object id, Object immatriculation, Object marque, @JsonInclude(JsonInclude.Include.NON_NULL) Object modele,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double capacite, @JsonInclude(JsonInclude.Include.NON_NULL) Object chauffeur,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object telephone, Object statut, String createdAt, String updatedAt) {}

  /** Ticket de la taxe de passage payée pour une expédition. */
  public record TaxePayee(Object transactionId, Object numero, Object statut, double montant, Object modePaiement, Object service, String date,
      Object payeur, Object agent) {}

  public record Expedition(Object id, Object numero, String date, double poids, @JsonInclude(JsonInclude.Include.NON_NULL) Object destination,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double montantSaisi, @JsonInclude(JsonInclude.Include.NON_NULL) TaxePayee paiement, Object statut,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object observations, Object camionId, CamionResume camion, String createdAt, String updatedAt) implements Vue {}

  // --- Construction ------------------------------------------------------------------------------

  /** Valeur « vraie » au sens de JavaScript (ni null, ni vide, ni zéro, ni false), sinon null. */
  private static Object siPresent(Object value) {
    if (value == null) return null;
    if (value instanceof String s) return s.isEmpty() ? null : value;
    if (value instanceof Number n) return n.doubleValue() == 0 || Double.isNaN(n.doubleValue()) ? null : value;
    if (value instanceof Boolean b) return b ? value : null;
    return value;
  }

  private static Double nombre(Map<String, Object> row, String key) {
    return row.get(key) == null ? null : Db.num(row, key);
  }

  private static String iso(Map<String, Object> row, String key) {
    return JacksonConfig.iso(Db.date(row, key));
  }

  public static Pecheur pecheur(Map<String, Object> row) {
    List<Ref> boats = new ArrayList<>();
    for (int i = 0; i < (int) Db.num(row, "embarcationsCount"); i++) boats.add(new Ref(row.get("id") + "-boat-" + i));
    return new Pecheur(row.get("id"), row.get("nom"), row.get("prenom"), siPresent(row.get("telephone")), siPresent(row.get("nin")),
        siPresent(row.get("adresse")), row.get("statut"), iso(row, "createdAt"), iso(row, "updatedAt"), boats,
        new CompteCommissions((long) Db.num(row, "commissionsCount")));
  }

  private static PecheurResume pecheurResume(Map<String, Object> row, boolean videParDefaut) {
    return new PecheurResume(row.get("pecheurId"),
        videParDefaut && siPresent(row.get("pecheurNom")) == null ? "" : row.get("pecheurNom"),
        videParDefaut && siPresent(row.get("pecheurPrenom")) == null ? "" : row.get("pecheurPrenom"),
        siPresent(row.get("pecheurTelephone")), siPresent(row.get("pecheurNin")), "ACTIF", iso(row, "createdAt"), iso(row, "updatedAt"));
  }

  public static Embarcation embarcation(Map<String, Object> row) {
    boolean avecPecheur = siPresent(row.get("pecheurId")) != null;
    return new Embarcation(row.get("id"), row.get("nom"), row.get("immatriculation"), row.get("type"), nombre(row, "taille"),
        siPresent(row.get("moteur")), row.get("statut"), siPresent(row.get("pecheurId")), avecPecheur ? pecheurResume(row, true) : null,
        iso(row, "createdAt"), iso(row, "updatedAt"));
  }

  public static Commission commission(Map<String, Object> row) {
    return new Commission(row.get("id"), row.get("numero"), Db.num(row, "poids"), row.get("typePoisson"), nombre(row, "temperatura"),
        siPresent(row.get("observations")), row.get("statut"), iso(row, "date"), iso(row, "createdAt"), iso(row, "updatedAt"),
        row.get("pecheurId"), pecheurResume(row, false));
  }

  public static Camion camion(Map<String, Object> row) {
    return new Camion(row.get("id"), row.get("immatriculation"), row.get("marque"), siPresent(row.get("modele")), nombre(row, "capacite"),
        siPresent(row.get("chauffeur")), siPresent(row.get("telephone")), row.get("statut"), iso(row, "createdAt"), iso(row, "updatedAt"),
        new CompteExpeditions((long) Db.num(row, "expeditionsCount")));
  }

  public static Expedition expedition(Map<String, Object> row) {
    // Montant saisi avant le paiement par ticket : conservé, mais sans valeur de recette.
    TaxePayee paiement = row.get("ticketNumero") == null ? null
        : new TaxePayee(row.get("transactionId"), row.get("ticketNumero"), row.get("ticketStatut"), Db.num(row, "ticketMontant"),
            row.get("ticketMode"), row.get("ticketService"), iso(row, "ticketDate"), row.get("ticketPayeur"), row.get("ticketAgent"));
    CamionResume camion = new CamionResume(row.get("camionId"), row.get("camionImmatriculation"), row.get("camionMarque"),
        siPresent(row.get("camionModele")), nombre(row, "camionCapacite"), siPresent(row.get("camionChauffeur")),
        siPresent(row.get("camionTelephone")), row.get("camionStatut"), iso(row, "createdAt"), iso(row, "updatedAt"));
    return new Expedition(row.get("id"), row.get("numero"), iso(row, "date"), Db.num(row, "poids"), siPresent(row.get("destination")),
        nombre(row, "montant"), paiement, row.get("statut"), siPresent(row.get("observations")), row.get("camionId"), camion,
        iso(row, "createdAt"), iso(row, "updatedAt"));
  }

  public static Vue vue(QuaiPecheService.Collection collection, Map<String, Object> row) {
    return switch (collection) {
      case pecheurs -> pecheur(row);
      case embarcations -> embarcation(row);
      case commissions -> commission(row);
      case camions -> camion(row);
      case expeditions -> expedition(row);
    };
  }
}

package sn.kafountine.gestionmunicipale.modules.marche;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API du marché : DTO typés et leur construction à partir des lignes du repository. */
public final class MarcheVues {
  private MarcheVues() {}

  public record Place(Object id, Object numeroPlace, Object numero, Object type, Object zone, Object occupantId, String occupant, Object telephone,
      String dateAttribution, Object activite, double tarif, Object periode, Object statut) {}

  public record Paiement(Object id, Object placeId, double montant, @JsonInclude(JsonInclude.Include.NON_NULL) Object reference, Object periode,
      Object statut, @JsonInclude(JsonInclude.Include.NON_NULL) Object numeroRecu, Object modePaiement, String datePaiement, Place place) {}

  public record Statistiques(long placesTotales, long placesOccupees, long placesDisponibles, double recettesMois, double recettesAnnee,
      long tauxOccupation, long nouveauxCommercants, double recettesEnRetard, long paiementsEnAttente) {}

  public record Commercant(String nom, Object activite, Object place, long paiements, double montant) {}

  public record Mois(Object mois, long places, double montant) {}

  public record Details(List<Commercant> topCommercants, List<Mois> evolutionMensuelle) {}

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  public static Place place(Map<String, Object> row) {
    String prenom = Db.str(row, "occupantPrenom");
    String nom = Db.str(row, "occupantNom");
    Instant attribution = Db.date(row, "dateAttribution");
    return new Place(row.get("id"), row.get("numeroPlace"), row.get("numeroPlace"), row.get("type"), row.get("zone"), row.get("occupantId"),
        truthy(prenom) && truthy(nom) ? (prenom + " " + nom).strip() : null,
        truthy(Db.str(row, "telephone")) ? row.get("telephone") : row.get("occupantTelephone"),
        attribution == null ? null : JacksonConfig.iso(attribution), truthy(Db.str(row, "activite")) ? row.get("activite") : null,
        Db.num(row, "tarif"), row.get("periode"), row.get("statut"));
  }

  /** Paiement avec sa place (colonnes de la place préfixées dans la ligne : placeType, placeZone…). */
  public static Paiement paiement(Map<String, Object> row) {
    Map<String, Object> place = new java.util.LinkedHashMap<>();
    place.put("id", row.get("placeId"));
    place.put("numeroPlace", row.get("numeroPlace"));
    place.put("type", row.get("placeType"));
    place.put("zone", row.get("placeZone"));
    place.put("occupantId", row.get("occupantId"));
    place.put("activite", row.get("activite"));
    place.put("telephone", row.get("placeTelephone"));
    place.put("dateAttribution", row.get("placeDateAttribution"));
    place.put("tarif", row.get("tarif"));
    place.put("periode", row.get("placePeriode"));
    place.put("statut", row.get("placeStatut"));
    for (String key : List.of("occupantNom", "occupantPrenom", "occupantNin", "occupantTelephone")) place.put(key, row.get(key));
    Instant date = Db.date(row, "datePaiement");
    return new Paiement(row.get("id"), row.get("placeId"), Db.num(row, "montant"), truthy(Db.str(row, "reference")) ? row.get("reference") : null,
        row.get("periode"), row.get("statut"), truthy(Db.str(row, "numeroRecu")) ? row.get("numeroRecu") : null,
        row.get("modePaiement") == null ? "ESPECE" : row.get("modePaiement"), date == null ? null : JacksonConfig.iso(date), place(place));
  }
}

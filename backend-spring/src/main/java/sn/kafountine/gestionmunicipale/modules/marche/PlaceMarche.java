package sn.kafountine.gestionmunicipale.modules.marche;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Place du marché lue en base, avec son occupant quand la requête le joint. Le tarif fixe le loyer dû. */
public record PlaceMarche(String id, String numeroPlace, String type, String zone, String occupantId, String activite, String telephone,
    Instant dateAttribution, double tarif, String periode, String statut, Integer year, Occupant occupant) {

  /** Identité de l'occupant (champs vides lus comme absents). */
  public record Occupant(String nom, String prenom, String nin, String telephone) {
    public static final Occupant AUCUN = new Occupant(null, null, null, null);

    static Occupant de(ContribuableLookup.Resume r) {
      return r == null ? AUCUN : new Occupant(vide(r.nom()), vide(r.prenom()), vide(r.nin()), vide(r.telephone()));
    }

    private static String vide(String value) {
      return value == null || value.isEmpty() ? null : value;
    }
  }

  /** Place lue dans une ligne de "MarketPlace" (et son occupant) ; null si la ligne est absente. */
  public static PlaceMarche depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new PlaceMarche(Db.str(row, "id"), Db.str(row, "numeroPlace"), Db.str(row, "type"), Db.str(row, "zone"), Db.str(row, "occupantId"),
        Db.str(row, "activite"), Db.str(row, "telephone"), Db.date(row, "dateAttribution"), Db.num(row, "tarif"), Db.str(row, "periode"),
        Db.str(row, "statut"), row.get("year") instanceof Number n ? n.intValue() : null,
        new Occupant(Db.str(row, "occupantNom"), Db.str(row, "occupantPrenom"), Db.str(row, "occupantNin"), Db.str(row, "occupantTelephone")));
  }

  /** Place décrite par les colonnes préfixées d'une ligne de paiement (placeType, placeZone…). */
  static PlaceMarche dansPaiement(Map<String, Object> row) {
    return new PlaceMarche(Db.str(row, "placeId"), Db.str(row, "numeroPlace"), Db.str(row, "placeType"), Db.str(row, "placeZone"),
        Db.str(row, "occupantId"), Db.str(row, "activite"), Db.str(row, "placeTelephone"), Db.date(row, "placeDateAttribution"), Db.num(row, "tarif"),
        Db.str(row, "placePeriode"), Db.str(row, "placeStatut"), null,
        new Occupant(Db.str(row, "occupantNom"), Db.str(row, "occupantPrenom"), Db.str(row, "occupantNin"), Db.str(row, "occupantTelephone")));
  }

  public PlaceMarche avecOccupant(Occupant o) {
    return new PlaceMarche(id, numeroPlace, type, zone, occupantId, activite, telephone, dateAttribution, tarif, periode, statut, year, o);
  }
}

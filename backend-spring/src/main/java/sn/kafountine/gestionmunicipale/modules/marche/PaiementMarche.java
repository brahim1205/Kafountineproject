package sn.kafountine.gestionmunicipale.modules.marche;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Paiement d'une période de loyer, lu en base, avec sa place quand elle est connue. */
public record PaiementMarche(String id, String placeId, double montant, String reference, String periode, String statut, Instant datePaiement,
    String numeroRecu, String modePaiement, String agentId, Integer year, PlaceMarche place) {

  /** Paiement seul ; null si la ligne est absente. */
  public static PaiementMarche depuis(Map<String, Object> row, PlaceMarche place) {
    if (row == null) return null;
    return new PaiementMarche(Db.str(row, "id"), Db.str(row, "placeId"), Db.num(row, "montant"), Db.str(row, "reference"), Db.str(row, "periode"),
        Db.str(row, "statut"), Db.date(row, "datePaiement"), Db.str(row, "numeroRecu"), Db.str(row, "modePaiement"), Db.str(row, "agentId"),
        row.get("year") instanceof Number n ? n.intValue() : null, place);
  }

  /** Le même paiement, rattaché à sa place. */
  static PaiementMarche depuisLigne(PaiementMarche p, PlaceMarche place) {
    return new PaiementMarche(p.id(), p.placeId(), p.montant(), p.reference(), p.periode(), p.statut(), p.datePaiement(), p.numeroRecu(),
        p.modePaiement(), p.agentId(), p.year(), place);
  }

  /** Paiement avec sa place, à partir d'une ligne jointe. */
  static PaiementMarche avecPlace(Map<String, Object> row) {
    return depuis(row, PlaceMarche.dansPaiement(row));
  }
}

package sn.kafountine.gestionmunicipale.modules.caisse;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Clôture d'une caisse pour un jour : montant attendu (recalculé par le serveur), montant compté et écart.
 * Statut CLOTUREE, puis VALIDEE par une autre personne que l'agent.
 */
public record ClotureCaisse(String id, Instant jour, String agentId, String agent, double montantAttendu, double montantCompte, double ecart,
    Integer nombre, String observations, String statut) {

  /** Clôture lue dans une ligne de "CashClosure" (et le nom de l'agent) ; null si la ligne est absente. */
  public static ClotureCaisse depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new ClotureCaisse(Db.str(row, "id"), Db.date(row, "jour"), Db.str(row, "agentId"), Db.str(row, "agent"), Db.num(row, "montantAttendu"),
        Db.num(row, "montantCompte"), Db.num(row, "ecart"), row.get("nombre") instanceof Number n ? n.intValue() : null, Db.str(row, "observations"),
        Db.str(row, "statut"));
  }
}

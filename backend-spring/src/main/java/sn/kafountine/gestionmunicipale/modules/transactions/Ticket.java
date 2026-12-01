package sn.kafountine.gestionmunicipale.modules.transactions;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Ticket de recette lu en base. Son montant est fixé par le serveur au tarif officiel ; un ticket n'est
 * jamais effacé, il passe en ANNULE.
 */
public record Ticket(String id, String numero, String contribuableId, String agentId, String categorie, String service, int quantite,
    double tarifUnitaire, double montant, String modePaiement, String statut, Instant date, Integer year, Instant createdAt, Instant updatedAt) {

  /** Ticket lu dans une ligne de "Transaction" ; null si la ligne est absente. */
  public static Ticket depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new Ticket(Db.str(row, "id"), Db.str(row, "numero"), Db.str(row, "contribuableId"), Db.str(row, "agentId"), Db.str(row, "categorie"),
        Db.str(row, "service"), (int) Db.num(row, "quantite"), Db.num(row, "tarifUnitaire"), Db.num(row, "montant"), Db.str(row, "modePaiement"),
        Db.str(row, "statut"), Db.date(row, "date"), row.get("year") instanceof Number n ? n.intValue() : null, Db.date(row, "createdAt"),
        Db.date(row, "updatedAt"));
  }
}

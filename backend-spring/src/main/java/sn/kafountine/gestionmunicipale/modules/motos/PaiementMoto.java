package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Paiement d'une moto lu en base (COTISATION, AMENDE_POLICE ou ADHESION), avec sa moto quand la requête la joint. */
public record PaiementMoto(String id, String motoId, String type, double montant, String reference, String statut, Instant datePaiement,
    String mois, String numeroRecu, String agent, Integer year, String agentId, String modePaiement, MotoFiche moto) {

  /** Paiement seul, sans sa moto ; null si la ligne est absente. */
  public static PaiementMoto depuis(Map<String, Object> row) {
    return depuis(row, null);
  }

  public static PaiementMoto depuis(Map<String, Object> row, MotoFiche moto) {
    if (row == null) return null;
    return new PaiementMoto(Db.str(row, "id"), Db.str(row, "motoId"), Db.str(row, "type"), Db.num(row, "montant"), Db.str(row, "reference"),
        Db.str(row, "statut"), Db.date(row, "datePaiement"), Db.str(row, "mois"), Db.str(row, "numeroRecu"), Db.str(row, "agent"),
        MotoFiche.entier(row.get("year")), Db.str(row, "agentId"), Db.str(row, "modePaiement"), moto);
  }

  /** Paiement avec sa moto, à partir d'une ligne jointe (statut de la moto dans motoStatut). */
  public static PaiementMoto avecMoto(Map<String, Object> row) {
    Map<String, Object> moto = new java.util.LinkedHashMap<>(row);
    moto.put("id", row.get("motoId"));
    moto.put("statut", row.get("motoStatut"));
    return depuis(row, MotoFiche.depuis(moto));
  }
}

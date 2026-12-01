package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Fiche d'un contribuable, telle que stockée et renvoyée par l'API. Le NIN est facultatif. */
public record Contribuable(String id, String nin, String nom, String prenom, Instant dateNaiss, String lieuNaiss, String adresse, String telephone,
    String email, String profession, String typeContribuable, String zone, double montantImpot, boolean isActive, Instant createdAt,
    Instant updatedAt) {

  /** Fiche lue dans une ligne de la table "Contribuable" ; null si la ligne est absente. */
  public static Contribuable depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new Contribuable(Db.str(row, "id"), Db.str(row, "nin"), Db.str(row, "nom"), Db.str(row, "prenom"), Db.date(row, "dateNaiss"),
        Db.str(row, "lieuNaiss"), Db.str(row, "adresse"), Db.str(row, "telephone"), Db.str(row, "email"), Db.str(row, "profession"),
        Db.str(row, "typeContribuable"), Db.str(row, "zone"), Db.num(row, "montantImpot"), Boolean.TRUE.equals(row.get("isActive")),
        Db.date(row, "createdAt"), Db.date(row, "updatedAt"));
  }
}

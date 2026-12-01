package sn.kafountine.gestionmunicipale.modules.urbanisme;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Dossier d'urbanisme lu en base. Validé (VALIDE), il compte dans les recettes de la caisse de la
 * personne qui l'a encaissé (`encaissePar`, `encaisseLe`).
 */
public record DossierUrbanisme(String id, String numero, String contribuableId, String agentId, String type, String description, Double surface,
    String localisation, String nature, double montant, String statut, Integer year, Instant encaisseLe, String encaissePar, Instant createdAt,
    Instant updatedAt, Demandeur demandeur, String agentNom, String agentPrenom) {

  public record Demandeur(String nom, String prenom, String nin, String telephone, String adresse) {
    static Demandeur de(ContribuableLookup.Resume r) {
      return new Demandeur(r.nom(), r.prenom(), r.nin(), r.telephone(), r.adresse());
    }
  }

  /** Dossier lu dans une ligne de "UrbanismeCase" (et ses jointures) ; null si la ligne est absente. */
  public static DossierUrbanisme depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new DossierUrbanisme(Db.str(row, "id"), Db.str(row, "numero"), Db.str(row, "contribuableId"), Db.str(row, "agentId"), Db.str(row, "type"),
        Db.str(row, "description"), row.get("surface") == null ? null : Db.num(row, "surface"), Db.str(row, "localisation"), Db.str(row, "nature"),
        Db.num(row, "montant"), Db.str(row, "statut"), row.get("year") instanceof Number n ? n.intValue() : null, Db.date(row, "encaisseLe"),
        Db.str(row, "encaissePar"), Db.date(row, "createdAt"), Db.date(row, "updatedAt"),
        new Demandeur(Db.str(row, "contribuableNom"), Db.str(row, "contribuablePrenom"), Db.str(row, "contribuableNin"),
            Db.str(row, "contribuableTelephone"), Db.str(row, "contribuableAdresse")),
        Db.str(row, "agentNom"), Db.str(row, "agentPrenom"));
  }

  /** Le même dossier, avec le demandeur et l'agent donnés (une ligne écrite ne porte pas les jointures). */
  public DossierUrbanisme avec(Demandeur d, String nomAgent, String prenomAgent) {
    return new DossierUrbanisme(id, numero, contribuableId, agentId, type, description, surface, localisation, nature, montant, statut, year,
        encaisseLe, encaissePar, createdAt, updatedAt, d, nomAgent, prenomAgent);
  }
}

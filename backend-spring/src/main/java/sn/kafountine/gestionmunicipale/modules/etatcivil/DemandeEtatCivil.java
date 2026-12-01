package sn.kafountine.gestionmunicipale.modules.etatcivil;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Demande d'acte d'état civil lue en base. Délivrée (DELIVREE, ou VALIDE pour les anciennes), elle compte
 * dans les recettes de la caisse de la personne qui l'a encaissée (`encaissePar`, `encaisseLe`).
 */
public record DemandeEtatCivil(String id, String numero, String contribuableId, String agentId, String typeDocument, int exemplaires, double montant,
    String statut, String observations, Integer year, String modePaiement, Instant encaisseLe, String encaissePar, Instant createdAt, Instant updatedAt,
    Demandeur demandeur, String agentNom, String agentPrenom) {

  public record Demandeur(String nom, String prenom, String nin, String telephone) {
    static Demandeur de(ContribuableLookup.Resume r) {
      return new Demandeur(r.nom(), r.prenom(), r.nin(), r.telephone());
    }
  }

  /** Demande lue dans une ligne de "EtatCivilRequest" (et ses jointures) ; null si la ligne est absente. */
  public static DemandeEtatCivil depuis(Map<String, Object> row) {
    if (row == null) return null;
    return new DemandeEtatCivil(Db.str(row, "id"), Db.str(row, "numero"), Db.str(row, "contribuableId"), Db.str(row, "agentId"),
        Db.str(row, "typeDocument"), (int) Db.num(row, "exemplaires"), Db.num(row, "montant"), Db.str(row, "statut"), Db.str(row, "observations"),
        row.get("year") instanceof Number n ? n.intValue() : null, Db.str(row, "modePaiement"), Db.date(row, "encaisseLe"), Db.str(row, "encaissePar"),
        Db.date(row, "createdAt"), Db.date(row, "updatedAt"),
        new Demandeur(Db.str(row, "contribuableNom"), Db.str(row, "contribuablePrenom"), Db.str(row, "contribuableNin"), Db.str(row, "contribuableTelephone")),
        Db.str(row, "agentNom"), Db.str(row, "agentPrenom"));
  }

  /** La même demande, avec le demandeur et l'agent donnés (une ligne écrite ne porte pas les jointures). */
  public DemandeEtatCivil avec(Demandeur d, String nomAgent, String prenomAgent) {
    return new DemandeEtatCivil(id, numero, contribuableId, agentId, typeDocument, exemplaires, montant, statut, observations, year, modePaiement,
        encaisseLe, encaissePar, createdAt, updatedAt, d, nomAgent, prenomAgent);
  }
}

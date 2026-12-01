package sn.kafountine.gestionmunicipale.modules.etatcivil;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API de l'état civil : DTO typés et leur construction à partir des lignes du repository. */
public final class EtatCivilVues {
  private EtatCivilVues() {}

  public record Demandeur(Object id, Object nom, Object prenom, Object nin, Object telephone) {}

  public record Demande(Object id, Object numero, Object contribuableId, String typeDocument, long exemplaires, double montant, Object statut,
      @JsonInclude(JsonInclude.Include.NON_NULL) String observations, String date, String createdAt, String updatedAt, String agent,
      Demandeur contribuable) {
    /** La même demande, attribuée à l'agent qui vient de l'enregistrer. */
    public Demande avecAgent(String nom) {
      return new Demande(id, numero, contribuableId, typeDocument, exemplaires, montant, statut, observations, date, createdAt, updatedAt, nom,
          contribuable);
    }
  }

  public record TypeDocument(Object id, String nom, Object tarif, Object unite) {}

  /** Pour un type d'acte : demandes, actes délivrés et recettes. */
  public record ParType(String type, long demandes, long delivrees, double recettes) {}

  public record Statistiques(int totalDemandes, long demandesEnAttente, long demandesDelivrees, long demandesRejetees, long enAttente,
      long validees, double recettes, List<ParType> parType) {}

  public record Page(List<Demande> data, Map<String, Object> meta) {}

  private static boolean present(String value) {
    return value != null && !value.isEmpty();
  }

  public static Demande demande(Map<String, Object> row) {
    String observations = Db.str(row, "observations");
    String created = JacksonConfig.iso(Db.date(row, "createdAt"));
    String agentPrenom = Db.str(row, "agentPrenom");
    String agentNom = Db.str(row, "agentNom");
    return new Demande(row.get("id"), row.get("numero"), row.get("contribuableId"), DocumentLabels.label(Db.str(row, "typeDocument")),
        (long) Db.num(row, "exemplaires"), Db.num(row, "montant"), row.get("statut"), present(observations) ? observations : null, created, created,
        JacksonConfig.iso(Db.date(row, "updatedAt")),
        present(agentPrenom) && present(agentNom) ? (agentPrenom + " " + agentNom).strip() : "Agent État Civil",
        new Demandeur(row.get("contribuableId"), row.get("contribuableNom"), row.get("contribuablePrenom"), row.get("contribuableNin"),
            row.get("contribuableTelephone")));
  }
}

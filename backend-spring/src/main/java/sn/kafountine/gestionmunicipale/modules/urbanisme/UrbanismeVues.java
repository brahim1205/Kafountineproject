package sn.kafountine.gestionmunicipale.modules.urbanisme;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API de l'urbanisme : DTO typés et leur construction à partir des lignes du repository. */
public final class UrbanismeVues {
  private UrbanismeVues() {}

  public record Demandeur(Object id, Object nom, Object prenom, Object nin, Object telephone, Object adresse) {}

  public record Dossier(Object id, Object numero, Object contribuableId, Object type, @JsonInclude(JsonInclude.Include.NON_NULL) Object description,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double surface, @JsonInclude(JsonInclude.Include.NON_NULL) Object localisation,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object nature, double montant, String agent, Object statut, String date, String createdAt,
      String updatedAt, Demandeur contribuable) {
    /** Le même dossier, attribué à l'agent qui vient de le déposer. */
    public Dossier avecAgent(String nom) {
      return new Dossier(id, numero, contribuableId, type, description, surface, localisation, nature, montant, nom, statut, date, createdAt,
          updatedAt, contribuable);
    }
  }

  public record Page(List<Dossier> data, long total) {}

  public record ParType(String type, long total, long valides, long rejetes, double recettes) {}

  public record ParMois(String mois, long deposes, long valides, double recettes) {}

  public record Statistiques(int total, long enAttente, long valide, long rejete, double montantTotal, int totalDossiers, long dossiersEnAttente,
      long dossiersValides, long dossiersRejetes, double recettes, double montantEnAttente, List<ParType> parType, List<ParMois> parMois) {}

  private static Object present(Object value) {
    return value != null && !value.toString().isEmpty() ? value : null;
  }

  public static Dossier dossier(Map<String, Object> row) {
    String agentPrenom = Db.str(row, "agentPrenom");
    String agentNom = Db.str(row, "agentNom");
    String created = JacksonConfig.iso(Db.date(row, "createdAt"));
    return new Dossier(row.get("id"), row.get("numero"), row.get("contribuableId"), row.get("type"), present(row.get("description")),
        row.get("surface") == null ? null : Db.num(row, "surface"), present(row.get("localisation")), present(row.get("nature")),
        Db.num(row, "montant"),
        agentPrenom != null && !agentPrenom.isEmpty() && agentNom != null && !agentNom.isEmpty() ? (agentPrenom + " " + agentNom).strip() : "Agent Urbanisme",
        row.get("statut"), created, created, JacksonConfig.iso(Db.date(row, "updatedAt")),
        new Demandeur(row.get("contribuableId"), row.get("contribuableNom"), row.get("contribuablePrenom"), row.get("contribuableNin"),
            row.get("contribuableTelephone"), row.get("contribuableAdresse")));
  }
}

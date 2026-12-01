package sn.kafountine.gestionmunicipale.modules.urbanisme;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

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

  private static String present(String value) {
    return value != null && !value.isEmpty() ? value : null;
  }

  public static Dossier dossier(DossierUrbanisme d) {
    String created = JacksonConfig.iso(d.createdAt());
    DossierUrbanisme.Demandeur c = d.demandeur();
    return new Dossier(d.id(), d.numero(), d.contribuableId(), d.type(), present(d.description()), d.surface(), present(d.localisation()),
        present(d.nature()), d.montant(),
        present(d.agentPrenom()) != null && present(d.agentNom()) != null ? (d.agentPrenom() + " " + d.agentNom()).strip() : "Agent Urbanisme",
        d.statut(), created, created, JacksonConfig.iso(d.updatedAt()),
        new Demandeur(d.contribuableId(), c.nom(), c.prenom(), c.nin(), c.telephone(), c.adresse()));
  }
}

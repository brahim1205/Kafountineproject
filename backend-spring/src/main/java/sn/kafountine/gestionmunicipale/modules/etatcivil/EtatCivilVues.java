package sn.kafountine.gestionmunicipale.modules.etatcivil;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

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

  public static Demande demande(DemandeEtatCivil d) {
    String created = JacksonConfig.iso(d.createdAt());
    DemandeEtatCivil.Demandeur c = d.demandeur();
    return new Demande(d.id(), d.numero(), d.contribuableId(), DocumentLabels.label(d.typeDocument()), d.exemplaires(), d.montant(), d.statut(),
        present(d.observations()) ? d.observations() : null, created, created, JacksonConfig.iso(d.updatedAt()),
        present(d.agentPrenom()) && present(d.agentNom()) ? (d.agentPrenom() + " " + d.agentNom()).strip() : "Agent État Civil",
        new Demandeur(d.contribuableId(), c.nom(), c.prenom(), c.nin(), c.telephone()));
  }
}

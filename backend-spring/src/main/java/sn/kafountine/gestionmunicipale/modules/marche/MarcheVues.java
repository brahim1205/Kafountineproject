package sn.kafountine.gestionmunicipale.modules.marche;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API du marché : DTO typés et leur construction à partir des lignes du repository. */
public final class MarcheVues {
  private MarcheVues() {}

  public record Place(Object id, Object numeroPlace, Object numero, Object type, Object zone, Object occupantId, String occupant, Object telephone,
      String dateAttribution, Object activite, double tarif, Object periode, Object statut) {}

  public record Paiement(Object id, Object placeId, double montant, @JsonInclude(JsonInclude.Include.NON_NULL) Object reference, Object periode,
      Object statut, @JsonInclude(JsonInclude.Include.NON_NULL) Object numeroRecu, Object modePaiement, String datePaiement, Place place) {}

  public record Statistiques(long placesTotales, long placesOccupees, long placesDisponibles, double recettesMois, double recettesAnnee,
      long tauxOccupation, long nouveauxCommercants, double recettesEnRetard, long paiementsEnAttente) {}

  public record Commercant(String nom, Object activite, Object place, long paiements, double montant) {}

  public record Mois(Object mois, long places, double montant) {}

  public record Details(List<Commercant> topCommercants, List<Mois> evolutionMensuelle) {}

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  public static Place place(PlaceMarche p) {
    PlaceMarche.Occupant o = p.occupant();
    return new Place(p.id(), p.numeroPlace(), p.numeroPlace(), p.type(), p.zone(), p.occupantId(),
        truthy(o.prenom()) && truthy(o.nom()) ? (o.prenom() + " " + o.nom()).strip() : null, truthy(p.telephone()) ? p.telephone() : o.telephone(),
        p.dateAttribution() == null ? null : JacksonConfig.iso(p.dateAttribution()), truthy(p.activite()) ? p.activite() : null, p.tarif(),
        p.periode(), p.statut());
  }

  public static Paiement paiement(PaiementMarche p) {
    return new Paiement(p.id(), p.placeId(), p.montant(), truthy(p.reference()) ? p.reference() : null, p.periode(), p.statut(),
        truthy(p.numeroRecu()) ? p.numeroRecu() : null, p.modePaiement() == null ? "ESPECE" : p.modePaiement(),
        p.datePaiement() == null ? null : JacksonConfig.iso(p.datePaiement()), place(p.place()));
  }
}

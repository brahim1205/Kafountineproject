package sn.kafountine.gestionmunicipale.modules.quaipeche;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/**
 * Réponses de l'API du quai de pêche : DTO typés et leur construction à partir des éléments du repository.
 * Un champ facultatif (@JsonInclude NON_NULL) n'apparaît que s'il a une valeur.
 */
public final class QuaiPecheVues {
  private QuaiPecheVues() {}

  /** Élément d'une collection du quai (pêcheur, embarcation, commission, camion, expédition). */
  public sealed interface Vue permits Pecheur, Embarcation, Commission, Camion, Expedition {}

  public record Ref(String id) {}

  public record CompteCommissions(long commissions) {}

  public record CompteExpeditions(long expeditions) {}

  public record Pecheur(String id, String nom, String prenom, @JsonInclude(JsonInclude.Include.NON_NULL) String telephone,
      @JsonInclude(JsonInclude.Include.NON_NULL) String nin, @JsonInclude(JsonInclude.Include.NON_NULL) String adresse, String statut,
      String createdAt, String updatedAt, List<Ref> embarcations, @JsonProperty("_count") CompteCommissions count) implements Vue {}

  /** Pêcheur résumé, tel qu'il apparaît dans une embarcation ou une commission. */
  public record PecheurResume(String id, String nom, String prenom, @JsonInclude(JsonInclude.Include.NON_NULL) String telephone,
      @JsonInclude(JsonInclude.Include.NON_NULL) String nin, String statut, String createdAt, String updatedAt) {}

  public record Embarcation(String id, String nom, String immatriculation, String type, @JsonInclude(JsonInclude.Include.NON_NULL) Double taille,
      @JsonInclude(JsonInclude.Include.NON_NULL) String moteur, String statut, @JsonInclude(JsonInclude.Include.NON_NULL) String pecheurId,
      @JsonInclude(JsonInclude.Include.NON_NULL) PecheurResume pecheur, String createdAt, String updatedAt) implements Vue {}

  public record Commission(String id, String numero, double poids, String typePoisson, @JsonInclude(JsonInclude.Include.NON_NULL) Double temperatura,
      @JsonInclude(JsonInclude.Include.NON_NULL) String observations, String statut, String date, String createdAt, String updatedAt,
      String pecheurId, PecheurResume pecheur) implements Vue {}

  public record Camion(String id, String immatriculation, String marque, @JsonInclude(JsonInclude.Include.NON_NULL) String modele,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double capacite, @JsonInclude(JsonInclude.Include.NON_NULL) String chauffeur,
      @JsonInclude(JsonInclude.Include.NON_NULL) String telephone, String statut, String createdAt, String updatedAt,
      @JsonProperty("_count") CompteExpeditions count) implements Vue {}

  /** Camion résumé, tel qu'il apparaît dans une expédition. */
  public record CamionResume(String id, String immatriculation, String marque, @JsonInclude(JsonInclude.Include.NON_NULL) String modele,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double capacite, @JsonInclude(JsonInclude.Include.NON_NULL) String chauffeur,
      @JsonInclude(JsonInclude.Include.NON_NULL) String telephone, String statut, String createdAt, String updatedAt) {}

  /** Ticket de la taxe de passage payée pour une expédition. */
  public record TaxePayee(String transactionId, String numero, String statut, double montant, String modePaiement, String service, String date,
      String payeur, String agent) {}

  public record Expedition(String id, String numero, String date, double poids, @JsonInclude(JsonInclude.Include.NON_NULL) String destination,
      @JsonInclude(JsonInclude.Include.NON_NULL) Double montantSaisi, @JsonInclude(JsonInclude.Include.NON_NULL) TaxePayee paiement, String statut,
      @JsonInclude(JsonInclude.Include.NON_NULL) String observations, String camionId, CamionResume camion, String createdAt, String updatedAt) implements Vue {}

  // --- Construction ------------------------------------------------------------------------------

  /** Texte non vide, sinon null. */
  private static String siPresent(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  private static String iso(Instant date) {
    return JacksonConfig.iso(date);
  }

  public static Pecheur pecheur(QuaiPecheRepository.Pecheur p) {
    List<Ref> boats = new ArrayList<>();
    for (int i = 0; i < p.embarcationsCount(); i++) boats.add(new Ref(p.id() + "-boat-" + i));
    return new Pecheur(p.id(), p.nom(), p.prenom(), siPresent(p.telephone()), siPresent(p.nin()), siPresent(p.adresse()), p.statut(),
        iso(p.createdAt()), iso(p.updatedAt()), boats, new CompteCommissions(p.commissionsCount()));
  }

  private static PecheurResume pecheurResume(String pecheurId, QuaiPecheRepository.Proprietaire p, boolean videParDefaut, Instant createdAt,
      Instant updatedAt) {
    return new PecheurResume(pecheurId, videParDefaut && siPresent(p.nom()) == null ? "" : p.nom(),
        videParDefaut && siPresent(p.prenom()) == null ? "" : p.prenom(), siPresent(p.telephone()), siPresent(p.nin()), "ACTIF",
        iso(createdAt), iso(updatedAt));
  }

  public static Embarcation embarcation(QuaiPecheRepository.Embarcation b) {
    String pecheurId = siPresent(b.pecheurId());
    return new Embarcation(b.id(), b.nom(), b.immatriculation(), b.type(), b.taille(), siPresent(b.moteur()), b.statut(), pecheurId,
        pecheurId != null ? pecheurResume(b.pecheurId(), b.pecheur(), true, b.createdAt(), b.updatedAt()) : null, iso(b.createdAt()),
        iso(b.updatedAt()));
  }

  public static Commission commission(QuaiPecheRepository.Commission c) {
    return new Commission(c.id(), c.numero(), c.poids(), c.typePoisson(), c.temperatura(), siPresent(c.observations()), c.statut(), iso(c.date()),
        iso(c.createdAt()), iso(c.updatedAt()), c.pecheurId(), pecheurResume(c.pecheurId(), c.pecheur(), false, c.createdAt(), c.updatedAt()));
  }

  public static Camion camion(QuaiPecheRepository.Camion t) {
    return new Camion(t.id(), t.immatriculation(), t.marque(), siPresent(t.modele()), t.capacite(), siPresent(t.chauffeur()), siPresent(t.telephone()),
        t.statut(), iso(t.createdAt()), iso(t.updatedAt()), new CompteExpeditions(t.expeditionsCount()));
  }

  public static Expedition expedition(QuaiPecheRepository.Expedition e) {
    // Montant saisi avant le paiement par ticket : conservé, mais sans valeur de recette.
    QuaiPecheRepository.TicketTaxe t = e.ticket();
    TaxePayee paiement = t == null ? null
        : new TaxePayee(t.transactionId(), t.numero(), t.statut(), t.montant(), t.modePaiement(), t.service(), iso(t.date()), t.payeur(), t.agent());
    QuaiPecheRepository.CamionInfo c = e.camion();
    CamionResume camion = new CamionResume(e.camionId(), c.immatriculation(), c.marque(), siPresent(c.modele()), c.capacite(),
        siPresent(c.chauffeur()), siPresent(c.telephone()), c.statut(), iso(e.createdAt()), iso(e.updatedAt()));
    return new Expedition(e.id(), e.numero(), iso(e.date()), e.poids(), siPresent(e.destination()), e.montant(), paiement, e.statut(),
        siPresent(e.observations()), e.camionId(), camion, iso(e.createdAt()), iso(e.updatedAt()));
  }

  public static Vue vue(QuaiPecheRepository.Element element) {
    if (element instanceof QuaiPecheRepository.Pecheur p) return pecheur(p);
    if (element instanceof QuaiPecheRepository.Embarcation b) return embarcation(b);
    if (element instanceof QuaiPecheRepository.Commission c) return commission(c);
    if (element instanceof QuaiPecheRepository.Camion t) return camion(t);
    if (element instanceof QuaiPecheRepository.Expedition e) return expedition(e);
    throw new IllegalArgumentException("Élément du quai inconnu");
  }
}

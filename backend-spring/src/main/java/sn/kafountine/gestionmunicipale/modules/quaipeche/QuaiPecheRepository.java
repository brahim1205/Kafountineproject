package sn.kafountine.gestionmunicipale.modules.quaipeche;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.modules.quaipeche.QuaiPecheService.Collection;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Accès SQL du quai de pêche : pêcheurs ("Fisherman"), embarcations ("FishingBoat"), commissions
 * ("FishCommission"), camions frigorifiques ("RefrigeratedTruck") et expéditions ("ShippingExpedition").
 * Les écritures reçoivent des valeurs déjà validées par le service, nommées comme les colonnes ; les lectures
 * renvoient des éléments typés ({@link Element}).
 */
public interface QuaiPecheRepository {
  /** Élément d'une collection du quai, tel qu'il est lu en base avec ses relations. */
  sealed interface Element permits Pecheur, Embarcation, Commission, Camion, Expedition {}

  /** Pêcheur rappelé dans une embarcation ou une commission. */
  record Proprietaire(String nom, String prenom, String telephone, String nin) {
    static final Proprietaire AUCUN = new Proprietaire(null, null, null, null);

    static Proprietaire depuis(Map<String, Object> r) {
      return new Proprietaire(Db.str(r, "pecheurNom"), Db.str(r, "pecheurPrenom"), Db.str(r, "pecheurTelephone"), Db.str(r, "pecheurNin"));
    }
  }

  record Pecheur(String id, String nom, String prenom, String telephone, String nin, String adresse, String statut, Instant createdAt,
      Instant updatedAt, long embarcationsCount, long commissionsCount) implements Element {
    static Pecheur depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Pecheur(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "telephone"), Db.str(r, "nin"), Db.str(r, "adresse"),
          Db.str(r, "statut"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"), (long) Db.num(r, "embarcationsCount"),
          (long) Db.num(r, "commissionsCount"));
    }

    public Proprietaire commeProprietaire() {
      return new Proprietaire(nom, prenom, telephone, nin);
    }
  }

  record Embarcation(String id, String nom, String immatriculation, String type, Double taille, String moteur, String statut,
      String pecheurId, Proprietaire pecheur, Instant createdAt, Instant updatedAt) implements Element {
    static Embarcation depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Embarcation(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "immatriculation"), Db.str(r, "type"), Db.numOuNull(r, "taille"),
          Db.str(r, "moteur"), Db.str(r, "statut"), Db.str(r, "pecheurId"), Proprietaire.depuis(r), Db.date(r, "createdAt"),
          Db.date(r, "updatedAt"));
    }

    public Embarcation avecPecheur(Proprietaire p) {
      return new Embarcation(id, nom, immatriculation, type, taille, moteur, statut, pecheurId, p, createdAt, updatedAt);
    }
  }

  record Commission(String id, String numero, double poids, String typePoisson, Double temperatura, String observations, String statut,
      Instant date, Instant createdAt, Instant updatedAt, String pecheurId, Proprietaire pecheur) implements Element {
    static Commission depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Commission(Db.str(r, "id"), Db.str(r, "numero"), Db.num(r, "poids"), Db.str(r, "typePoisson"), Db.numOuNull(r, "temperatura"),
          Db.str(r, "observations"), Db.str(r, "statut"), Db.date(r, "date"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"),
          Db.str(r, "pecheurId"), Proprietaire.depuis(r));
    }

    public Commission avecPecheur(Proprietaire p) {
      return new Commission(id, numero, poids, typePoisson, temperatura, observations, statut, date, createdAt, updatedAt, pecheurId, p);
    }
  }

  record Camion(String id, String immatriculation, String marque, String modele, Double capacite, String chauffeur, String telephone,
      String statut, Instant createdAt, Instant updatedAt, long expeditionsCount) implements Element {
    static Camion depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Camion(Db.str(r, "id"), Db.str(r, "immatriculation"), Db.str(r, "marque"), Db.str(r, "modele"), Db.numOuNull(r, "capacite"),
          Db.str(r, "chauffeur"), Db.str(r, "telephone"), Db.str(r, "statut"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"),
          (long) Db.num(r, "expeditionsCount"));
    }

    public CamionInfo info() {
      return new CamionInfo(immatriculation, marque, modele, capacite, chauffeur, telephone, statut);
    }
  }

  /** Camion rappelé dans une expédition. */
  record CamionInfo(String immatriculation, String marque, String modele, Double capacite, String chauffeur, String telephone,
      String statut) {
    static CamionInfo depuis(Map<String, Object> r) {
      return new CamionInfo(Db.str(r, "camionImmatriculation"), Db.str(r, "camionMarque"), Db.str(r, "camionModele"), Db.numOuNull(r, "camionCapacite"),
          Db.str(r, "camionChauffeur"), Db.str(r, "camionTelephone"), Db.str(r, "camionStatut"));
    }
  }

  /** Ticket de la taxe de passage relié à une expédition. */
  record TicketTaxe(String transactionId, String numero, String statut, double montant, String modePaiement, String service, Instant date,
      String payeur, String agent) {
    /** Null quand l'expédition n'a pas de ticket. */
    static TicketTaxe depuis(Map<String, Object> r) {
      if (r.get("ticketNumero") == null) return null;
      return new TicketTaxe(Db.str(r, "transactionId"), Db.str(r, "ticketNumero"), Db.str(r, "ticketStatut"), Db.num(r, "ticketMontant"),
          Db.str(r, "ticketMode"), Db.str(r, "ticketService"), Db.date(r, "ticketDate"), Db.str(r, "ticketPayeur"), Db.str(r, "ticketAgent"));
    }
  }

  record Expedition(String id, String numero, Instant date, double poids, String destination, Double montant, String statut,
      String observations, String camionId, CamionInfo camion, TicketTaxe ticket, Instant createdAt, Instant updatedAt) implements Element {
    static Expedition depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Expedition(Db.str(r, "id"), Db.str(r, "numero"), Db.date(r, "date"), Db.num(r, "poids"), Db.str(r, "destination"),
          Db.numOuNull(r, "montant"), Db.str(r, "statut"), Db.str(r, "observations"), Db.str(r, "camionId"), CamionInfo.depuis(r), TicketTaxe.depuis(r),
          Db.date(r, "createdAt"), Db.date(r, "updatedAt"));
    }

    public Expedition avecCamion(CamionInfo c) {
      return new Expedition(id, numero, date, poids, destination, montant, statut, observations, camionId, c, ticket, createdAt, updatedAt);
    }
  }

  record CommissionResume(double poids, String statut) {}

  // --- Valeurs écrites (création et mise à jour ; un champ sans colonne dans la requête est ignoré) ---------

  record PecheurEcrit(String id, String nom, String prenom, String telephone, String nin, String adresse, String statut, Integer year) {}

  record EmbarcationEcrite(String id, String nom, String immatriculation, String type, Double taille, String moteur, String statut,
      String pecheurId, Integer year) {}

  record CommissionEcrite(String id, String numero, Double poids, String typePoisson, Double temperatura, String observations, String statut,
      String pecheurId, Integer year) {}

  record CamionEcrit(String id, String immatriculation, String marque, String modele, Double capacite, String chauffeur, String telephone,
      String statut, Integer year) {}

  record ExpeditionEcrite(String id, String numero, Double poids, String destination, Double montant, String statut, String observations,
      String camionId, Integer year) {}

  // --- Lecture -----------------------------------------------------------------------------------

  /** Élément avec ses relations (pêcheur, camion, ticket de taxe), null s'il n'existe pas. */
  Element parId(Collection collection, String id);

  Pecheur pecheur(String id);

  Embarcation embarcation(String id);

  Commission commission(String id);

  Camion camion(String id);

  Expedition expedition(String id);

  List<Element> page(Collection collection, int year, String search, String statut, int limit, long offset);

  long compter(Collection collection, int year, String search, String statut);

  /** Nombre d'éléments de l'année par statut. */
  Map<String, Long> compteParStatut(Collection collection, int year);

  /** Poids total des commissions de l'année. */
  double poidsCommissions(int year);

  /** Taxes de passage réellement payées (tickets) sur les expéditions de l'année. */
  double taxesDePassagePayees(int year);

  /** Tous les éléments de l'année, les plus récents d'abord. */
  List<Element> annee(Collection collection, int year);

  List<CommissionResume> commissionsPourStatistiques(int year);

  long nombrePecheursActifs(int year);

  long nombreEmbarcations(int year);

  // --- Écritures ---------------------------------------------------------------------------------

  Pecheur insererPecheur(PecheurEcrit v);

  Embarcation insererEmbarcation(EmbarcationEcrite v);

  /** Nouvelle commission, enregistrée à la date du jour. */
  Commission insererCommission(CommissionEcrite v);

  Camion insererCamion(CamionEcrit v);

  /** Nouvelle expédition, à la date du jour. */
  Expedition insererExpedition(ExpeditionEcrite v);

  Pecheur modifierPecheur(PecheurEcrit v);

  Embarcation modifierEmbarcation(EmbarcationEcrite v);

  Commission modifierCommission(CommissionEcrite v);

  Camion modifierCamion(CamionEcrit v);

  Expedition modifierExpedition(ExpeditionEcrite v);

  /** Vrai si une taxe de passage est enregistrée sur l'expédition, ou sur une expédition du camion. */
  boolean porteUneTaxe(Collection collection, String id);

  /** Supprime l'élément ; renvoie 0 s'il n'existait pas. */
  int supprimer(Collection collection, String id);
}

package sn.kafountine.gestionmunicipale.modules.marche;

import java.time.Instant;
import java.util.List;

/** Accès SQL aux places ("MarketPlace") et aux paiements ("MarketPayment") du marché. */
public interface MarcheRepository {
  /** Valeurs d'une place à insérer ou à mettre à jour. */
  record Place(String numeroPlace, String type, String zone, String occupantId, String activite, String telephone, Instant dateAttribution,
      double tarif, String periode, String statut, int year) {}

  /** Encaissement d'une période : montant, référence, date, reçu, mode et agent. */
  record Encaissement(double montant, String reference, Instant datePaiement, String numeroRecu, String modePaiement, String agentId) {}

  record CompteStatut(String statut, long nombre) {}

  record Commercant(String prenom, String nom, String activite, String place, long paiements, double montant) {}

  record RecetteMensuelle(String mois, long places, double montant) {}

  record PaiementPeriode(String id, String statut) {}

  record OccupationPlace(String statut, String occupantId) {}

  record PaiementResume(double montant, String statut, Instant datePaiement) {}

  // --- Places ------------------------------------------------------------------------------------

  List<PlaceMarche> places(int year);

  PlaceMarche place(String id);

  String idPlaceParNumero(String numeroPlace, int year);

  /** Place insérée, sans son occupant. */
  PlaceMarche insererPlace(String id, Place p);

  /** Place modifiée, sans son occupant. */
  PlaceMarche modifierPlace(String id, Place p);

  /** Verrouille la place jusqu'à la fin de la transaction : deux encaissements simultanés s'attendent. */
  void verrouillerPlace(String id);

  // --- Paiements ---------------------------------------------------------------------------------

  List<PaiementMarche> paiements(int year);

  List<PaiementMarche> pagePaiements(int year, String search, String statut, int limit, long offset);

  long compterPaiements(int year, String search, String statut);

  /** Nombre de paiements de l'année par statut (colonnes statut, n). */
  List<CompteStatut> compteParStatut(int year);

  /** Les cinq occupants qui ont le plus payé dans l'année. */
  List<Commercant> meilleursCommercants(int year);

  /** Recettes payées et places distinctes, par mois de paiement (colonnes mois, places, montant). */
  List<RecetteMensuelle> recettesParMois(int year);

  /** Paiements d'une place pour une période et une année, du plus ancien au plus récent (colonnes id, statut). */
  List<PaiementPeriode> paiementsDeLaPeriode(String placeId, String periode, int year);

  /** Passe un paiement dû en payé et renvoie la ligne. */
  /** Paiement dû passé en payé, sans sa place. */
  PaiementMarche encaisserDu(String id, Encaissement e);

  /** Paiement inséré, sans sa place. */
  PaiementMarche insererPaiement(String id, String placeId, String periode, String statut, int year, Encaissement e);

  /** Paiement verrouillé jusqu'à la fin de la transaction (FOR UPDATE), null s'il n'existe pas. */
  PaiementMarche verrouillerPaiement(String id);

  void annulerPaiement(String id);

  /** Statut et occupant de chaque place de l'année. */
  List<OccupationPlace> placesPourStatistiques(int year);

  /** Montant, statut et date de chaque paiement de l'année. */
  List<PaiementResume> paiementsPourStatistiques(int year);
}

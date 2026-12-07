package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.util.List;

/** Accès SQL aux motos ("MotoRegistration"), à leurs paiements ("MotoPayment") et changements de titulaire. */
public interface MotoRepository {
  /** Statut d'une moto retirée qui a déjà des paiements : elle disparaît des listes, ses reçus restent. */
  String STATUT_SUPPRIMEE = "SUPPRIMEE";

  /** Valeurs d'une fiche moto à insérer ou à mettre à jour. */
  record Fiche(String matricule, String marque, String modele, Integer annee, String couleur, String proprietaireId, String conducteurId,
      String permis, String statut, String photo, boolean enRetard, Double montantPenalite, Instant prochainPaiement, Instant dernierPaiement, Integer year) {}

  /** Changement de propriétaire ou de conducteur, gardé dans l'historique. */
  record Changement(String motoId, String role, String ancienId, String ancienNom, String nouveauId, String nouveauNom, String motif,
      String parId, String parNom) {}

  /** Paiement encaissé (toujours PAYE). */
  record Paiement(String motoId, String type, double montant, String reference, Instant datePaiement, String mois, String numeroRecu,
      String agent, int year, String agentId, String modePaiement) {}

  /** Échéance d'une moto, pour les statistiques. */
  record Echeance(boolean enRetard, Instant prochainPaiement) {}

  /** Paiement encaissé, pour les statistiques. */
  record Encaisse(double montant, Instant datePaiement) {}

  /** Cotisation payée, pour revenir à l'échéance précédente en cas d'annulation. */
  record Cotisation(String id, Instant datePaiement) {}

  String idParMatricule(String matricule);

  String idParPermis(String permis);

  boolean existe(String id);

  MotoFiche parId(String id);

  /** Motos visibles de l'année, plus récentes d'abord. */
  List<MotoFiche> annee(int year);

  /** Page de motos ; les retards se lisent de l'échéance la plus dépassée à la plus récente. */
  List<MotoFiche> page(int year, String search, String etat, int limit, long offset);

  long compter(int year, String search, String etat);

  /** Fiche insérée, sans les noms des titulaires. */
  MotoFiche inserer(String id, Fiche f);

  /** Fiche modifiée, sans les noms des titulaires. */
  MotoFiche modifier(String id, Fiche f);

  void tracerChangement(Changement c);

  /** Changement de titulaire tel qu'il est tracé, du plus récent au plus ancien. */
  record ChangementTrace(String id, String role, String ancienNom, String nouveauNom, String motif, String parNom, Instant createdAt) {}

  List<ChangementTrace> historique(String motoId);

  /** Fiche verrouillée jusqu'à la fin de la transaction (FOR UPDATE), null si elle n'existe pas. */
  MotoFiche verrouiller(String id);

  /** Après une cotisation : la moto est à jour jusqu'à la prochaine échéance. */
  void avancerEcheance(String motoId, Instant datePaiement, Instant prochain);

  /** Après l'annulation d'une cotisation : l'échéance et le dernier paiement reviennent en arrière. */
  void reculerEcheance(String motoId, Instant prochain, Object dernier);

  /** Retire la moto des listes en gardant ses paiements. */
  void retirer(String motoId);

  void supprimer(String motoId);

  /** Retard, statut et échéance des motos visibles de l'année. */
  List<Echeance> fichesPourStatistiques(int year);

  // --- Paiements ---------------------------------------------------------------------------------

  /** Montant et date des paiements encaissés de l'année. */
  List<Encaisse> paiementsPayes(int year);

  long compterPaiements(int year);

  long compterPaiementsDeLaMoto(String motoId);

  /** Paiements de l'année avec leur moto et ses titulaires, plus récents d'abord ; tous si limit est null. */
  List<PaiementMoto> paiements(int year, Integer limit, Long offset);

  /** Paiement inséré, sans sa moto. */
  PaiementMoto insererPaiement(Paiement p);

  /** Paiement verrouillé jusqu'à la fin de la transaction (FOR UPDATE), null s'il n'existe pas. */
  PaiementMoto verrouillerPaiement(String id);

  /** Les deux dernières cotisations payées de la moto (id, datePaiement), la plus récente d'abord. */
  List<Cotisation> deuxDernieresCotisations(String motoId);

  void annulerPaiement(String id);
}

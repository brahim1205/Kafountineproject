package sn.kafountine.gestionmunicipale.modules.etatcivil;

import java.time.Instant;
import java.util.List;

/** Accès SQL aux demandes d'état civil ("EtatCivilRequest"), avec le contribuable et l'agent. */
public interface EtatCivilRepository {
  /** Valeurs d'une demande à insérer ou à mettre à jour (encaisseLe : Timestamp ou null). */
  record Demande(String contribuableId, String typeDocument, int exemplaires, double montant, String statut, String observations,
      String modePaiement, Instant encaisseLe, String encaissePar) {}

  /** Montant, statut et type d'une demande, pour les statistiques. */
  record Resume(double montant, String statut, String typeDocument) {}

  List<DemandeEtatCivil> page(int year, String search, String type, String statut, int limit, long offset);

  long compter(int year, String search, String type, String statut);

  List<DemandeEtatCivil> annee(int year);

  DemandeEtatCivil parId(String id);

  /** Insère la demande et renvoie la ligne créée (sans les relations). */
  DemandeEtatCivil inserer(String id, String numero, String agentId, int year, Demande d);

  /** Met à jour la demande (le mode de paiement est conservé s'il est absent) et renvoie la ligne. */
  DemandeEtatCivil modifier(String id, Demande d);

  void supprimer(String id);

  /** Montant, statut et type de chaque demande de l'année. */
  List<Resume> pourStatistiques(int year);
}

package sn.kafountine.gestionmunicipale.modules.urbanisme;

import java.time.Instant;
import java.util.List;

/** Accès SQL aux dossiers d'urbanisme ("UrbanismeCase"), avec le contribuable et l'agent. */
public interface UrbanismeRepository {
  /** Valeurs d'un dossier à insérer ou à mettre à jour (encaisseLe : Timestamp ou null). */
  record Dossier(String type, String description, Double surface, String localisation, String nature, double montant, String statut,
      String modePaiement, Instant encaisseLe, String encaissePar) {}

  /** Type, montant, statut et dates d'un dossier, pour les statistiques. */
  record Resume(String type, double montant, String statut, Instant createdAt, Instant encaisseLe) {}

  List<DossierUrbanisme> page(int year, String statut, int limit, long offset);

  long compter(int year, String statut);

  DossierUrbanisme parId(String id);

  /** Insère le dossier et renvoie la ligne créée (sans les relations). */
  DossierUrbanisme inserer(String id, String numero, Object contribuableId, String agentId, int year, Dossier d);

  /** Met à jour le dossier (le mode de paiement est conservé s'il est absent) et renvoie la ligne. */
  DossierUrbanisme modifier(String id, Object numero, Dossier d);

  void supprimer(String id);

  /** Type, montant, statut et dates de chaque dossier de l'année. */
  List<Resume> pourStatistiques(int year);
}

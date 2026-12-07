package sn.kafountine.gestionmunicipale.modules.transactions;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import sn.kafountine.gestionmunicipale.modules.contribuables.Contribuable;

/** Accès SQL aux tickets de recettes (table "Transaction") : aucune règle métier ici. */
public interface TransactionRepository {
  record Totaux(double montant, long nombre) {}

  record CompteCategorie(String categorie, long nombre) {}

  record RecetteCategorie(String categorie, double montant, long nombre) {}

  /** Compte d'un agent tel qu'il accompagne ses tickets : jamais le mot de passe. */
  record Agent(String id, String email, String nom, String prenom, String role, String telephone, boolean isActive, Instant lastLogin,
      Instant createdAt, Instant updatedAt) {}

  /** Ligne de l'export CSV : le ticket, son contribuable et son agent. */
  record LigneExport(String id, String numero, Instant date, String categorie, String service, double montant, String statut,
      String modePaiement, Instant createdAt, String contribuableNom, String contribuablePrenom, String contribuableNin, String agentNom,
      String agentPrenom) {}

  /** Numéro, montant et service d'un ticket, pour le journal d'audit. */
  record Resume(String numero, double montant, String service) {}

  /** Année et caisse d'origine d'un ticket : elles décident s'il est encore modifiable. */
  record Origine(int year, String agentId, Instant createdAt) {}

  /** Ce qui fixe le montant d'un ticket délivré. */
  record Tarification(String categorie, String service, int quantite, double montant) {}

  record Nouveau(String id, String numero, String contribuableId, String agentId, String categorie, String service, int quantite,
      double montant, String modePaiement, String statut, Instant date, int year, Instant now) {}

  // --- Lecture -----------------------------------------------------------------------------------

  /** Nombre de tickets par catégorie stockée (toutes années si year est null ou 0). */
  List<CompteCategorie> compteParCategorie(Integer year);

  /** Une page de tickets, du plus récent au plus ancien. */
  List<Ticket> page(TransactionCriteria criteria, int limit, long offset);

  long compter(TransactionCriteria criteria);

  /** Montant et nombre des tickets payés parmi ceux qui répondent aux critères. */
  Totaux totauxPayes(TransactionCriteria criteria);

  Map<String, Contribuable> contribuablesParId(Collection<String> ids);

  Map<String, Agent> agentsParId(Collection<String> ids);

  /** Recettes payées d'une année par catégorie, éventuellement limitées à [from, to). */
  List<RecetteCategorie> payesParCategorie(int year, Instant from, Instant to);

  /** Tous les tickets d'une année, quel que soit leur statut. */
  Totaux totauxAnnee(int year);

  /** Lot d'export trié (createdAt, id) décroissant, après le curseur s'il est donné. */
  List<LigneExport> lotExport(TransactionCriteria criteria, Instant cursorCreatedAt, String cursorId, int taille);

  /** Ligne complète d'un ticket, telle que stockée. */
  Ticket ligne(String id);

  Optional<Resume> resume(String id);

  Optional<Origine> origine(String id);

  Optional<Tarification> tarification(String id);

  String statut(String id);

  /** Montant d'une pénalité du barème, absent si le type est inconnu. */
  Optional<Double> montantPenalite(String type);

  // --- Écritures ---------------------------------------------------------------------------------

  void inserer(Nouveau t);

  /** Met à jour les colonnes données (noms fixés par le service) ; renvoie le nombre de lignes modifiées. */
  int modifier(String id, Map<String, Object> colonnes, Instant updatedAt);

  /** Passe le ticket en ANNULE ; 0 s'il l'était déjà ou n'existe pas. */
  int annuler(String id);
}

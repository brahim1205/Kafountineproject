package sn.kafountine.gestionmunicipale.modules.caisse;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Accès SQL aux encaissements de tous les modules et aux clôtures de caisse ("CashClosure").
 * `sansEtatCivil` écarte l'état civil, hors du périmètre du régisseur.
 */
public interface CaisseRepository {
  /** Encaissement d'une journée, tous modules confondus. */
  record Encaissement(String source, String numero, String libelle, double montant, String mode, Instant date) {}

  /** Total encaissé par un agent dans la journée. */
  record TotalAgent(String agentId, String agent, double montant, Integer nombre) {}

  /** Recettes d'un agent pour un module sur une période. */
  record RecetteModule(String agentId, String agent, String role, String module, double montant, long nombre) {}

  record NouvelleCloture(String id, LocalDate jour, String agentId, double attendu, double compte, double ecart, int nombre,
      String observations, String par) {}

  boolean estCloturee(String agentId, LocalDate jour);

  /** Clôture d'un agent pour un jour, avec le nom de l'agent ; null si la caisse est ouverte. */
  ClotureCaisse cloture(String agentId, LocalDate jour);

  ClotureCaisse clotureParId(String id);

  /** Encaissements d'un agent sur une journée, du plus ancien au plus récent. */
  List<Encaissement> encaissements(String agentId, LocalDate jour, boolean sansEtatCivil);

  /** Prénom et nom de l'agent, absent s'il n'existe pas. */
  Optional<String> nomAgent(String id);

  /** Total et nombre d'encaissements de la journée, par agent, du plus gros total au plus petit. */
  List<TotalAgent> totauxParAgent(LocalDate jour, boolean sansEtatCivil);

  /** Clôtures d'une journée ; sans celles des agents d'état civil si demandé. */
  List<ClotureCaisse> cloturesDuJour(LocalDate jour, boolean sansEtatCivil);

  /** Recettes par agent et par module sur [debut, fin[. */
  List<RecetteModule> recettesParModule(LocalDate debut, LocalDate fin);

  /** Dernières clôtures, filtrées par agent et statut s'ils sont donnés. */
  List<ClotureCaisse> clotures(String agentId, String statut, int limit);

  /** Insère la clôture ; lève DuplicateKeyException si la journée est déjà clôturée. */
  void inserer(NouvelleCloture c);

  /** Clôture verrouillée jusqu'à la fin de la transaction (FOR UPDATE). */
  Optional<ClotureCaisse> verrouiller(String id);

  void valider(String id, String par);

  void supprimer(String id);
}

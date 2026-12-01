package sn.kafountine.gestionmunicipale.modules.transactions;

import java.util.List;

/**
 * Critères communs à la liste et à l'export des tickets ; `categories` est rempli par le service avec
 * toutes les valeurs stockées qui portent le même libellé que la catégorie demandée.
 */
public record TransactionCriteria(String search, String categorie, String statut, String agentId, String startDate, String endDate, Integer year,
    List<String> categories, boolean excludeEtatCivil) {

  static final String ETAT_CIVIL_CATEGORY = "etat-civil";

  public TransactionCriteria(String search, String categorie, String statut, String agentId, String startDate, String endDate, Integer year,
      List<String> categories) {
    this(search, categorie, statut, agentId, startDate, endDate, year, categories, false);
  }

  TransactionCriteria withCategories(List<String> values) {
    return new TransactionCriteria(search, categorie, statut, agentId, startDate, endDate, year, values, excludeEtatCivil);
  }

  /** L'état civil est réservé à ses agents : le compte état civil ne voit que lui, le régisseur tout sauf lui. */
  public TransactionCriteria scopedTo(String role) {
    return switch (role) {
      case "ETAT_CIVIL" -> new TransactionCriteria(search, ETAT_CIVIL_CATEGORY, statut, agentId, startDate, endDate, year, categories, false);
      case "REGISSEUR" -> new TransactionCriteria(search, categorie, statut, agentId, startDate, endDate, year, categories, true);
      default -> this;
    };
  }
}

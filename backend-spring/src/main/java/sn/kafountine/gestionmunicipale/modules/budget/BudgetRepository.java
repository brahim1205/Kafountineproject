package sn.kafountine.gestionmunicipale.modules.budget;

import java.util.List;

/** Accès SQL aux lignes budgétaires ("BudgetLine") et aux demandes de dépense ("BudgetRequest"). */
public interface BudgetRepository {
  record Ligne(String code, String libelle, String description, double prevu, double depense, int year) {}

  record Demande(String service, String description, double montant, String statut, String motif, String approvedById) {}

  List<BudgetVues.Ligne> lignes(int year);

  BudgetVues.Ligne ligne(String id);

  BudgetVues.Ligne ligneParCode(String code, int year);

  BudgetVues.Ligne insererLigne(String id, Ligne l);

  BudgetVues.Ligne modifierLigne(String id, Ligne l);

  void supprimerLigne(String id);

  List<BudgetVues.Demande> demandes(int year);

  BudgetVues.Demande demande(String id);

  /** Nouvelle demande, toujours en attente de décision. */
  BudgetVues.Demande insererDemande(String id, String service, String description, double montant, int year, String requestedById);

  BudgetVues.Demande modifierDemande(String id, Demande d);
}

package sn.kafountine.gestionmunicipale.modules.budget;

import java.util.Map;

/** Réponses de l'API du budget : DTO typés, colonnes reprises telles que la base les rend. */
public final class BudgetVues {
  private BudgetVues() {}

  public record Ligne(Object id, Object code, Object libelle, Object description, Object prevu, Object depense, Object year, Object createdAt,
      Object updatedAt) {}

  public record Demande(Object id, Object service, Object description, Object montant, Object statut, Object motif, Object year, Object requestedById,
      Object approvedById, Object createdAt, Object updatedAt) {}

  public record Statistiques(double totalPrevu, double totalDepense, double totalReste, long tauxExecution, int nombreLignes, long demandesEnAttente,
      long demandesApprouvees, long demandesRejetees) {}

  public static Ligne ligne(Map<String, Object> r) {
    return new Ligne(r.get("id"), r.get("code"), r.get("libelle"), r.get("description"), r.get("prevu"), r.get("depense"), r.get("year"),
        r.get("createdAt"), r.get("updatedAt"));
  }

  public static Demande demande(Map<String, Object> r) {
    return new Demande(r.get("id"), r.get("service"), r.get("description"), r.get("montant"), r.get("statut"), r.get("motif"), r.get("year"),
        r.get("requestedById"), r.get("approvedById"), r.get("createdAt"), r.get("updatedAt"));
  }
}

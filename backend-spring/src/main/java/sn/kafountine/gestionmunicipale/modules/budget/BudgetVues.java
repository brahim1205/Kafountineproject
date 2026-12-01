package sn.kafountine.gestionmunicipale.modules.budget;

import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Lignes budgétaires et demandes de dépense, telles que stockées et renvoyées par l'API. */
public final class BudgetVues {
  private BudgetVues() {}

  /** Ligne du budget de l'année : montant prévu et montant dépensé. */
  public record Ligne(String id, String code, String libelle, String description, double prevu, double depense, Integer year, Instant createdAt,
      Instant updatedAt) {
    public static Ligne depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Ligne(Db.str(r, "id"), Db.str(r, "code"), Db.str(r, "libelle"), Db.str(r, "description"), Db.num(r, "prevu"), Db.num(r, "depense"),
          r.get("year") instanceof Number n ? n.intValue() : null, Db.date(r, "createdAt"), Db.date(r, "updatedAt"));
    }
  }

  /** Demande de dépense : EN_ATTENTE, puis APPROUVE ou REJETE par le super administrateur. */
  public record Demande(String id, String service, String description, double montant, String statut, String motif, Integer year, String requestedById,
      String approvedById, Instant createdAt, Instant updatedAt) {
    public static Demande depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Demande(Db.str(r, "id"), Db.str(r, "service"), Db.str(r, "description"), Db.num(r, "montant"), Db.str(r, "statut"), Db.str(r, "motif"),
          r.get("year") instanceof Number n ? n.intValue() : null, Db.str(r, "requestedById"), Db.str(r, "approvedById"), Db.date(r, "createdAt"),
          Db.date(r, "updatedAt"));
    }
  }

  public record Statistiques(double totalPrevu, double totalDepense, double totalReste, long tauxExecution, int nombreLignes, long demandesEnAttente,
      long demandesApprouvees, long demandesRejetees) {}
}

package sn.kafountine.gestionmunicipale.modules.caisse;

import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API de la caisse : DTO typés et leur construction à partir des lignes du repository. */
public final class CaisseVues {
  private CaisseVues() {}

  /** Clôture d'une caisse pour un jour, avec l'écart entre le compté et l'attendu. */
  public record Cloture(Object id, String jour, Object agentId, Object agent, double montantAttendu, double montantCompte, double ecart,
      Object nombre, Object observations, Object statut) {}

  /** Encaissement d'une journée, tous modules confondus. */
  public record Ligne(Object source, Object numero, Object libelle, double montant, Object mode, String date) {}

  /** Journal d'un agent pour une journée : total, répartitions et clôture éventuelle. */
  public record Journal(String date, String agentId, String agent, double total, int nombre, Map<String, Double> parMode,
      Map<String, Double> parSource, List<Ligne> lignes, Cloture cloture) {}

  /** Ce qu'un agent a encaissé dans la journée, et sa clôture si elle existe. */
  public record AgentDuJour(Object agentId, Object agent, double montant, Object nombre, Cloture cloture) {
    AgentDuJour avecCloture(Cloture c) {
      return new AgentDuJour(agentId, agent, montant, nombre, c);
    }
  }

  public record Synthese(String date, double total, List<AgentDuJour> agents) {}

  /** Ce qu'un agent a enregistré sur une période, module par module. */
  public record AgentActivite(Object agentId, Object agent, Object role, double total, long nombre, Map<String, Double> parModule) {}

  public record Activite(String periode, String debut, String fin, List<String> modules, double total, long nombre,
      Map<String, Double> parModule, List<AgentActivite> agents) {}

  public static Cloture cloture(Map<String, Object> row) {
    if (row == null) return null;
    return new Cloture(row.get("id"), String.valueOf(row.get("jour")), row.get("agentId"), row.get("agent"), Db.num(row, "montantAttendu"),
        Db.num(row, "montantCompte"), Db.num(row, "ecart"), row.get("nombre"), row.get("observations"), row.get("statut"));
  }
}

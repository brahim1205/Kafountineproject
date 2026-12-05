package sn.kafountine.gestionmunicipale.modules.caisse;

import java.util.List;
import java.util.Map;

/** Réponses de l'API de la caisse : DTO typés et leur construction à partir des lignes du repository. */
public final class CaisseVues {
  private CaisseVues() {}

  /** Clôture d'une caisse pour un jour, avec l'écart entre le compté et l'attendu. */
  public record Cloture(String id, String jour, String agentId, String agent, double montantAttendu, double montantCompte, double ecart,
      Integer nombre, String observations, String statut) {}

  /** Encaissement d'une journée, tous modules confondus. */
  public record Ligne(String source, String numero, String libelle, double montant, String mode, String date) {}

  /** Journal d'un agent pour une journée : total, répartitions et clôture éventuelle. */
  public record Journal(String date, String agentId, String agent, double total, int nombre, Map<String, Double> parMode,
      Map<String, Double> parSource, List<Ligne> lignes, Cloture cloture) {}

  /** Ce qu'un agent a encaissé dans la journée, et sa clôture si elle existe. */
  public record AgentDuJour(String agentId, String agent, double montant, Integer nombre, Cloture cloture) {
    AgentDuJour avecCloture(Cloture c) {
      return new AgentDuJour(agentId, agent, montant, nombre, c);
    }
  }

  public record Synthese(String date, double total, List<AgentDuJour> agents) {}

  /** Ce qu'un agent a enregistré sur une période, module par module. */
  public record AgentActivite(String agentId, String agent, String role, double total, long nombre, Map<String, Double> parModule) {}

  public record Activite(String periode, String debut, String fin, List<String> modules, double total, long nombre,
      Map<String, Double> parModule, List<AgentActivite> agents) {}

  public static Cloture cloture(ClotureCaisse c) {
    if (c == null) return null;
    return new Cloture(c.id(), String.valueOf(c.jour()), c.agentId(), c.agent(), c.montantAttendu(), c.montantCompte(), c.ecart(), c.nombre(),
        c.observations(), c.statut());
  }
}

package sn.kafountine.gestionmunicipale.modules.dashboard;

import java.util.List;
import java.util.Map;

/** Réponses de l'API du tableau de bord : DTO typés. */
public final class DashboardVues {
  private DashboardVues() {}

  public record Personne(String id, String nom, String prenom, String nin, String telephone) {}

  public record Agent(String nom, String prenom) {}

  public record TicketRecent(String id, String numero, double montant, String categorie, String service, String statut, String createdAt,
      Personne contribuable, Agent agent) {}

  public record Alerte(String message, String type, String timestamp) {}

  public record Source(String source, double montant, long nombre) {}

  public record Categorie(String categorie, int nombre, double montant) {}

  public record MeilleurAgent(String nom, String prenom, String initiale, double collecte, long transactions) {}

  public record Jour(String jour, double montant, long transactions) {}

  public record Mois(String mois, double montant, long transactions) {}

  public record Total(long total) {}

  public record Motos(long total, long enRetard) {}

  public record Marche(long total, long occupees) {}

  public record EnAttente(long enAttente) {}

  /** Indicateurs des autres modules : 0 si l'un d'eux est momentanément illisible. */
  public record Indicateurs(Motos motos, Marche marche, EnAttente etatCivil, EnAttente urbanisme, EnAttente budget, EnAttente quaiPeche,
      Total validations) {}

  public record Statistiques(long totalContribuables, double totalRecettes, long totalFormations, long transactionsAujourdhui,
      long transactionsSemaine, long transactionsMois, double recettesAujourdhui, double recettesMois, long tauxRecouvrement,
      long totalTransactions, long totalUsers, long totalAdmins, long totalAgents, Map<String, Long> utilisateursParRole, List<Alerte> alertes, Indicateurs stats,
      List<Source> recettesParSource, List<Categorie> categories, List<TicketRecent> transactionsRecentes, List<MeilleurAgent> topAgents,
      List<Jour> evolutionSemaine, List<Mois> evolutionMensuelle) {}

  public record MeilleurContribuable(String id, String prenom, String nom, double montantTotal) {}
}

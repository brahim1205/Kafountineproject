package sn.kafountine.gestionmunicipale.modules.dashboard;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Requêtes du tableau de bord : recettes de tous les modules et compteurs des autres. */
public interface DashboardRepository {
  record Totaux(double montant, long nombre) {}

  record RecetteSource(String source, double montant, long nombre) {}

  record RecetteCategorie(String categorie, double montant) {}

  record RecetteMois(int mois, double montant, long nombre) {}

  /** Ticket récent, avec les identifiants de son contribuable et de son agent. */
  record Ticket(String id, String numero, double montant, String categorie, String service, String statut, Instant createdAt,
      String contribuableId, String agentId) {}

  record AgentClasse(String agentId, double montant, long nombre) {}

  record ContribuableClasse(String contribuableId, double montant) {}

  /** Identité d'un contribuable ou d'un compte ; NIN et téléphone seulement pour un contribuable. */
  record Identite(String id, String nom, String prenom, String nin, String telephone) {
    static Identite depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Identite(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "nin"), Db.str(r, "telephone"));
    }
  }

  record EcheanceMoto(boolean enRetard, Instant prochainPaiement) {}

  // --- Recettes ----------------------------------------------------------------------------------

  double totalRecettes(int year);

  /** Recettes de l'année encaissées à partir de `from`, et avant `to` s'il est donné. */
  Totaux recettesEntre(int year, Instant from, Instant to);

  /** Recettes par source (module), de la plus forte à la plus faible. */
  List<RecetteSource> recettesParSource(int year);

  /** Recettes par catégorie stockée. */
  List<RecetteCategorie> recettesParCategorie(int year);

  /** Recettes par mois (1 à 12) ; un mois sans recette est absent. */
  List<RecetteMois> recettesParMois(int year);

  // --- Tickets -----------------------------------------------------------------------------------

  long nombreTickets(int year);

  /** Tickets de l'année créés depuis `from`. */
  long nombreTicketsDepuis(int year, Instant from);

  /** Les dix derniers tickets de l'année. */
  List<Ticket> derniersTickets(int year);

  /** Les cinq agents qui ont le plus encaissé en tickets. */
  List<AgentClasse> meilleursAgents(int year);

  /** Les contribuables qui ont le plus payé en tickets. */
  List<ContribuableClasse> meilleursContribuables(int year, int nombre);

  // --- Personnes ---------------------------------------------------------------------------------

  long nombreContribuables();

  /** Nombre de comptes, d'un seul rôle si `role` est donné. */
  long nombreUtilisateurs(String role);

  Identite contribuable(String id);

  /** Identité des contribuables (id, nom, prénom, NIN, téléphone), par id. */
  Map<String, Identite> contribuablesParId(Collection<String> ids);

  /** Nom et prénom des comptes, par id. */
  Map<String, Identite> utilisateursParId(Collection<String> ids);

  // --- Autres modules ----------------------------------------------------------------------------

  long nombreFormations(int year);

  /** Retard et échéance des motos visibles de l'année. */
  List<EcheanceMoto> motos(int year);

  List<String> statutsPlaces(int year);

  List<String> statutsEtatCivil(int year);

  List<String> statutsUrbanisme(int year);

  List<String> statutsCommissions(int year);

  List<String> statutsBudget(int year);
}

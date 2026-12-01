package sn.kafountine.gestionmunicipale.modules.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.modules.motos.MotoReglement;
import sn.kafountine.gestionmunicipale.modules.recouvrement.RecouvrementService;
import sn.kafountine.gestionmunicipale.modules.transactions.CategoryLabels;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Indicateurs du tableau de bord ; SQL dans {@link DashboardRepository}. */
@Service
public class DashboardService {
  private static final String[] MONTHS = {"Jan", "Fev", "Mar", "Avr", "Mai", "Jun", "Jul", "Aou", "Sep", "Oct", "Nov", "Dec"};

  private final DashboardRepository tableau;
  private final CategoryLabels labels;
  private final RecouvrementService recouvrement;

  public DashboardService(DashboardRepository tableau, CategoryLabels labels, RecouvrementService recouvrement) {
    this.tableau = tableau;
    this.labels = labels;
    this.recouvrement = recouvrement;
  }

  private static <T> T orElse(Supplier<T> supplier, T fallback) {
    try {
      return supplier.get();
    } catch (RuntimeException e) {
      return fallback;
    }
  }

  private static Instant startOfToday() {
    return LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant();
  }

  /** Même forme de requête que Prisma (liste puis relations), pour le même ordre entre tickets de même date. */
  private List<DashboardVues.TicketRecent> recentTransactions(int year) {
    List<Map<String, Object>> rows = tableau.derniersTickets(year);
    Map<String, Map<String, Object>> contribuables = tableau.contribuablesParId(ids(rows, "contribuableId"));
    Map<String, Map<String, Object>> agents = tableau.utilisateursParId(ids(rows, "agentId"));
    List<DashboardVues.TicketRecent> items = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      Map<String, Object> c = contribuables.get(Db.str(row, "contribuableId"));
      Map<String, Object> a = agents.get(Db.str(row, "agentId"));
      items.add(new DashboardVues.TicketRecent(row.get("id"), row.get("numero"), Db.num(row, "montant"), row.get("categorie"), row.get("service"),
          row.get("statut"), JacksonConfig.iso(Db.date(row, "createdAt")),
          c == null ? null : new DashboardVues.Personne(c.get("id"), c.get("nom"), c.get("prenom"), c.get("nin"), c.get("telephone")),
          a == null ? null : new DashboardVues.Agent(a.get("nom"), a.get("prenom"))));
    }
    return items;
  }

  private static List<String> ids(List<Map<String, Object>> rows, String key) {
    return rows.stream().map(row -> Db.str(row, key)).distinct().toList();
  }

  private static long countWhere(List<Map<String, Object>> rows, String key, String... values) {
    return rows.stream().filter(row -> List.of(values).contains(Db.str(row, key))).count();
  }

  private DashboardVues.Motos motos(int year) {
    // Même règle que la page des motos : échéance dépassée ou retard signalé.
    List<Map<String, Object>> motos = tableau.motos(year);
    Instant now = Instant.now();
    long enRetard = motos.stream()
        .filter(row -> MotoReglement.estEnRetard(Boolean.TRUE.equals(row.get("enRetard")), Db.date(row, "prochainPaiement"), now)).count();
    return new DashboardVues.Motos(motos.size(), enRetard);
  }

  private DashboardVues.Marche marche(int year) {
    List<Map<String, Object>> places = tableau.places(year);
    return new DashboardVues.Marche(places.size(), countWhere(places, "statut", "OCCUPEE"));
  }

  /** Initiales affichées pour un agent : prénom et nom, sinon le nom seul, « A » s'il est inconnu. */
  static String initiale(Map<String, Object> user) {
    if (user == null) return "A";
    String nom = Db.str(user, "nom");
    String prenom = Db.str(user, "prenom");
    String initials = ((prenom == null || prenom.isEmpty() ? "" : prenom.substring(0, 1)) + (nom == null || nom.isEmpty() ? "" : nom.substring(0, 1))).strip();
    return initials.isEmpty() ? (nom == null || nom.isEmpty() ? null : nom.substring(0, 1)) : initials;
  }

  private List<DashboardVues.MeilleurAgent> meilleursAgents(int year) {
    List<Map<String, Object>> classement = orElse(() -> tableau.meilleursAgents(year), List.of());
    List<DashboardVues.MeilleurAgent> result = new ArrayList<>();
    if (classement.isEmpty()) return result;
    List<Object> ids = new ArrayList<>();
    for (Map<String, Object> row : classement) ids.add(row.get("agentId"));
    Map<String, Map<String, Object>> users = tableau.utilisateursParId(ids);
    for (Map<String, Object> item : classement) {
      Map<String, Object> user = users.get(Db.str(item, "agentId"));
      String nom = user == null ? null : Db.str(user, "nom");
      String prenom = user == null ? null : Db.str(user, "prenom");
      result.add(new DashboardVues.MeilleurAgent(nom == null || nom.isEmpty() ? "Agent" : nom, prenom == null ? "" : prenom, initiale(user),
          Db.num(item, "montant"), (long) Db.num(item, "nombre")));
    }
    return result;
  }

  public DashboardVues.Statistiques statistics(int year) {
    long totalContribuables = tableau.nombreContribuables();
    long totalTransactions = tableau.nombreTickets(year);
    double totalRecettes = tableau.totalRecettes(year);
    Instant today = startOfToday();
    LocalDate now = LocalDate.now(ZoneId.systemDefault());
    Instant debutMois = now.withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
    double recettesAujourdhui = tableau.recettesEntre(year, today, null).montant();
    double recettesMois = tableau.recettesEntre(year, debutMois, null).montant();

    List<DashboardVues.Jour> evolutionSemaine = new ArrayList<>();
    for (int i = 6; i >= 0; i--) {
      LocalDate day = now.minusDays(i);
      Instant from = day.atStartOfDay(ZoneId.systemDefault()).toInstant();
      DashboardRepository.Totaux jour = tableau.recettesEntre(year, from, day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
      evolutionSemaine.add(new DashboardVues.Jour(JacksonConfig.iso(from).substring(0, 10), jour.montant(), jour.nombre()));
    }
    Map<Integer, Map<String, Object>> byMonth = new LinkedHashMap<>();
    for (Map<String, Object> row : tableau.recettesParMois(year)) byMonth.put((int) Db.num(row, "mois"), row);
    List<DashboardVues.Mois> evolutionMensuelle = new ArrayList<>();
    for (int m = 0; m < 12; m++) {
      Map<String, Object> row = byMonth.get(m + 1);
      evolutionMensuelle.add(new DashboardVues.Mois(MONTHS[m], Db.num(row, "montant"), (long) Db.num(row, "nombre")));
    }

    // Les indicateurs des autres modules ne doivent jamais empêcher l'affichage du tableau de bord.
    long totalUsers = orElse(() -> tableau.nombreUtilisateurs(null), 0L);
    long totalAdmins = orElse(() -> tableau.nombreUtilisateurs("ADMIN"), 0L);
    long totalAgents = orElse(() -> tableau.nombreUtilisateurs("AGENT"), 0L);
    long totalFormations = orElse(() -> (long) tableau.formations(year).size(), 0L);
    DashboardVues.Motos motos = orElse(() -> motos(year), new DashboardVues.Motos(0, 0));
    DashboardVues.Marche marche = orElse(() -> marche(year), new DashboardVues.Marche(0, 0));
    long etatCivil = orElse(() -> countWhere(tableau.demandesEtatCivil(year), "statut", "EN_ATTENTE"), 0L);
    List<Map<String, Object>> dossiers = orElse(() -> tableau.dossiersUrbanisme(year), List.of());
    long quaiPeche = orElse(() -> countWhere(tableau.commissions(year), "statut", "ENREGISTREE"), 0L);
    long budget = orElse(() -> countWhere(tableau.demandesBudget(year), "statut", "EN_ATTENTE"), 0L);

    List<DashboardVues.Source> recettesParSource = new ArrayList<>();
    for (Map<String, Object> row : tableau.recettesParSource(year)) {
      recettesParSource.add(new DashboardVues.Source(row.get("source"), Db.num(row, "montant"), (long) Db.num(row, "nombre")));
    }
    UnaryOperator<String> label = labels.labeler();
    Map<String, Double> byCategory = new LinkedHashMap<>();
    for (Map<String, Object> item : tableau.recettesParCategorie(year)) {
      byCategory.merge(label.apply(Db.str(item, "categorie")), Db.num(item, "montant"), Double::sum);
    }
    List<Map.Entry<String, Double>> sorted = new ArrayList<>(byCategory.entrySet());
    sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
    List<DashboardVues.Categorie> categories = new ArrayList<>();
    for (var entry : sorted) categories.add(new DashboardVues.Categorie(entry.getKey(), 0, entry.getValue()));

    // Mêmes fenêtres que les recettes affichées à côté : les 7 derniers jours, puis le mois civil en cours.
    long transactionsAujourdhui = tableau.nombreTicketsDepuis(year, today);
    long transactionsSemaine = tableau.nombreTicketsDepuis(year, now.minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant());
    long transactionsMois = tableau.nombreTicketsDepuis(year, debutMois);

    String nowIso = JacksonConfig.iso(Instant.now());
    List<DashboardVues.Alerte> alertes = new ArrayList<>();
    if (motos.enRetard() > 0) alertes.add(new DashboardVues.Alerte(motos.enRetard() + " motos en retard de paiement", "retard", nowIso));
    if (budget > 0) alertes.add(new DashboardVues.Alerte(budget + " demandes budgétaires en attente", "info", nowIso));
    if (quaiPeche > 0) alertes.add(new DashboardVues.Alerte(quaiPeche + " commissions frigorifiques en attente", "info", nowIso));

    DashboardVues.Indicateurs stats = new DashboardVues.Indicateurs(motos, marche, new DashboardVues.EnAttente(etatCivil),
        new DashboardVues.EnAttente(countWhere(dossiers, "statut", "EN_ATTENTE")), new DashboardVues.EnAttente(budget),
        new DashboardVues.EnAttente(quaiPeche), new DashboardVues.Total(dossiers.size()));
    long impayes = (long) orElse(() -> recouvrement.impayes(100_000).total(), 0d).doubleValue();

    return new DashboardVues.Statistiques(totalContribuables, totalRecettes, totalFormations, transactionsAujourdhui, transactionsSemaine,
        transactionsMois, recettesAujourdhui, recettesMois, tauxRecouvrement(totalRecettes, impayes), totalTransactions, totalUsers, totalAdmins,
        totalAgents, alertes, stats, recettesParSource, categories, recentTransactions(year), meilleursAgents(year), evolutionSemaine,
        evolutionMensuelle);
  }

  /** Part de ce qui était dû qui a été enregistré : recettes ÷ (recettes + impayés restants), en pourcentage. */
  static long tauxRecouvrement(double recettes, double impayes) {
    double du = recettes + impayes;
    return du > 0 ? Math.round(recettes / du * 100) : 0;
  }

  public List<DashboardVues.MeilleurContribuable> topContribuables(int year, int limit) {
    List<DashboardVues.MeilleurContribuable> results = new ArrayList<>();
    for (Map<String, Object> tx : tableau.meilleursContribuables(year, limit + 5)) {
      String id = Db.str(tx, "contribuableId");
      if (id == null || id.isEmpty()) continue;
      Map<String, Object> contribuable = tableau.contribuable(id);
      if (contribuable != null) {
        results.add(new DashboardVues.MeilleurContribuable(contribuable.get("id"), contribuable.get("prenom") == null ? "" : contribuable.get("prenom"),
            contribuable.get("nom") == null ? "" : contribuable.get("nom"), Db.num(tx, "montant")));
        if (results.size() >= limit) break;
      }
    }
    return results;
  }
}

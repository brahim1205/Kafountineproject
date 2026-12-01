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
import sn.kafountine.gestionmunicipale.shared.http.Api;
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

  private Map<String, Object> revenueBetween(int year, Instant from, Instant to) {
    DashboardRepository.Totaux totaux = tableau.recettesEntre(year, from, to);
    return Api.map("montant", totaux.montant(), "nombre", totaux.nombre());
  }

  /** Même forme de requête que Prisma (liste puis relations), pour le même ordre entre tickets de même date. */
  private List<Map<String, Object>> recentTransactions(int year) {
    List<Map<String, Object>> rows = tableau.derniersTickets(year);
    Map<String, Map<String, Object>> contribuables = tableau.contribuablesParId(ids(rows, "contribuableId"));
    Map<String, Map<String, Object>> agents = tableau.utilisateursParId(ids(rows, "agentId"));
    List<Map<String, Object>> items = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      Map<String, Object> c = contribuables.get(Db.str(row, "contribuableId"));
      Map<String, Object> a = agents.get(Db.str(row, "agentId"));
      items.add(Api.map("id", row.get("id"), "numero", row.get("numero"), "montant", Db.num(row, "montant"), "categorie", row.get("categorie"), "service", row.get("service"),
          "statut", row.get("statut"), "createdAt", JacksonConfig.iso(Db.date(row, "createdAt")),
          "contribuable", c == null ? null : Api.map("id", c.get("id"), "nom", c.get("nom"), "prenom", c.get("prenom"), "nin", c.get("nin"), "telephone", c.get("telephone")),
          "agent", a == null ? null : Api.map("nom", a.get("nom"), "prenom", a.get("prenom"))));
    }
    return items;
  }

  private static List<String> ids(List<Map<String, Object>> rows, String key) {
    return rows.stream().map(row -> Db.str(row, key)).distinct().toList();
  }

  private static double sum(List<Map<String, Object>> rows, String key) {
    double total = 0;
    for (Map<String, Object> row : rows) total += Db.num(row, key);
    return total;
  }

  private static long countWhere(List<Map<String, Object>> rows, String key, String... values) {
    return rows.stream().filter(row -> List.of(values).contains(Db.str(row, key))).count();
  }

  private Map<String, Object> formationsStats(int year) {
    List<Map<String, Object>> formations = tableau.formations(year);
    long jeunes = tableau.nombreJeunes(year);
    List<Map<String, Object>> enrollments = tableau.inscriptions(year);
    long certifies = countWhere(enrollments, "statutFinal", "Certifié");
    return Api.map("totalFormations", formations.size(), "formationsEnCours", countWhere(formations, "statut", "EN_COURS"),
        "formationsTerminees", countWhere(formations, "statut", "TERMINEE"), "totalJeunes", jeunes, "totalJeunesFormes", jeunes,
        "certifies", certifies, "totalCertifies", certifies, "budgetTotal", sum(formations, "budget"));
  }

  private Map<String, Object> motosStats(int year) {
    // Même règle que la page des motos : échéance dépassée ou retard signalé.
    List<Map<String, Object>> motos = tableau.motos(year);
    Instant now = Instant.now();
    long enRetard = motos.stream()
        .filter(row -> MotoReglement.estEnRetard(Boolean.TRUE.equals(row.get("enRetard")), Db.date(row, "prochainPaiement"), now)).count();
    return Api.map("totalMotos", motos.size(), "enRetard", enRetard);
  }

  private Map<String, Object> marcheStats(int year) {
    List<Map<String, Object>> places = tableau.places(year);
    return Api.map("placesTotales", places.size(), "placesOccupees", countWhere(places, "statut", "OCCUPEE"));
  }

  private long etatCivilEnAttente(int year) {
    return countWhere(tableau.demandesEtatCivil(year), "statut", "EN_ATTENTE");
  }

  private Map<String, Object> urbanismeStats(int year) {
    List<Map<String, Object>> rows = tableau.dossiersUrbanisme(year);
    return Api.map("total", rows.size(), "enAttente", countWhere(rows, "statut", "EN_ATTENTE"));
  }

  private long quaiPecheEnAttente(int year) {
    return countWhere(tableau.commissions(year), "statut", "ENREGISTREE");
  }

  private long budgetEnAttente(int year) {
    return countWhere(tableau.demandesBudget(year), "statut", "EN_ATTENTE");
  }

  private static Object get(Map<String, Object> stats, String key) {
    return stats == null ? 0 : stats.get(key);
  }

  private static long num(Object value) {
    return value instanceof Number number ? number.longValue() : 0;
  }

  public Map<String, Object> statistics(int year) {
    long totalContribuables = tableau.nombreContribuables();
    long totalTransactions = tableau.nombreTickets(year);
    double totalRecettes = tableau.totalRecettes(year);
    List<Map<String, Object>> transactionsRecentes = recentTransactions(year);
    List<Map<String, Object>> categories = tableau.recettesParCategorie(year);
    Instant today = startOfToday();
    LocalDate now = LocalDate.now(ZoneId.systemDefault());
    double recettesAujourdhui = Db.num(revenueBetween(year, today, null), "montant");
    double recettesMois = Db.num(revenueBetween(year, now.withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant(), null), "montant");

    List<Map<String, Object>> evolutionSemaine = new ArrayList<>();
    for (int i = 6; i >= 0; i--) {
      LocalDate day = now.minusDays(i);
      Instant from = day.atStartOfDay(ZoneId.systemDefault()).toInstant();
      Instant to = day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
      Map<String, Object> row = revenueBetween(year, from, to);
      evolutionSemaine.add(Api.map("jour", JacksonConfig.iso(from).substring(0, 10), "montant", row.get("montant"), "transactions", row.get("nombre")));
    }
    Map<Integer, Map<String, Object>> byMonth = new LinkedHashMap<>();
    for (Map<String, Object> row : tableau.recettesParMois(year)) byMonth.put((int) Db.num(row, "mois"), row);
    List<Map<String, Object>> evolutionMensuelle = new ArrayList<>();
    for (int m = 0; m < 12; m++) {
      Map<String, Object> row = byMonth.get(m + 1);
      evolutionMensuelle.add(Api.map("mois", MONTHS[m], "montant", Db.num(row, "montant"), "transactions", (long) Db.num(row, "nombre")));
    }

    List<Map<String, Object>> topAgentsRaw = orElse(() -> tableau.meilleursAgents(year), List.of());
    long totalUsers = orElse(() -> tableau.nombreUtilisateurs(null), 0L);
    long totalAdmins = orElse(() -> tableau.nombreUtilisateurs("ADMIN"), 0L);
    long totalAgents = orElse(() -> tableau.nombreUtilisateurs("AGENT"), 0L);
    Map<String, Object> formations = orElse(() -> formationsStats(year), null);
    Map<String, Object> motos = orElse(() -> motosStats(year), null);
    Map<String, Object> marche = orElse(() -> marcheStats(year), null);
    Long etatCivil = orElse(() -> etatCivilEnAttente(year), null);
    Map<String, Object> urbanisme = orElse(() -> urbanismeStats(year), null);
    Long quaiPeche = orElse(() -> quaiPecheEnAttente(year), null);
    Long budget = orElse(() -> budgetEnAttente(year), null);
    List<Map<String, Object>> recettesParSource = new ArrayList<>();
    for (Map<String, Object> row : tableau.recettesParSource(year)) {
      recettesParSource.add(Api.map("source", row.get("source"), "montant", Db.num(row, "montant"), "nombre", (long) Db.num(row, "nombre")));
    }
    UnaryOperator<String> label = labels.labeler();

    Map<String, Double> byCategory = new LinkedHashMap<>();
    for (Map<String, Object> item : categories) byCategory.merge(label.apply(Db.str(item, "categorie")), Db.num(item, "montant"), Double::sum);

    long transactionsAujourdhui = tableau.nombreTicketsDepuis(year, today);
    // Mêmes fenêtres que les recettes affichées à côté : les 7 derniers jours, puis le mois civil en cours.
    Instant debutSemaine = now.minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant();
    Instant debutMois = now.withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
    long transactionsSemaine = tableau.nombreTicketsDepuis(year, debutSemaine);
    long transactionsMois = tableau.nombreTicketsDepuis(year, debutMois);
    List<Map<String, Object>> topAgents = new ArrayList<>();
    if (!topAgentsRaw.isEmpty()) {
      List<Object> ids = new ArrayList<>();
      for (Map<String, Object> row : topAgentsRaw) ids.add(row.get("agentId"));
      Map<String, Map<String, Object>> users = tableau.utilisateursParId(ids);
      for (Map<String, Object> item : topAgentsRaw) {
        Map<String, Object> user = users.get(Db.str(item, "agentId"));
        String nom = user == null ? null : Db.str(user, "nom");
        String prenom = user == null ? null : Db.str(user, "prenom");
        String initiale;
        if (user == null) {
          initiale = "A";
        } else {
          String initials = ((prenom == null || prenom.isEmpty() ? "" : prenom.substring(0, 1)) + (nom == null || nom.isEmpty() ? "" : nom.substring(0, 1))).strip();
          initiale = initials.isEmpty() ? (nom == null || nom.isEmpty() ? null : nom.substring(0, 1)) : initials;
        }
        topAgents.add(Api.map("nom", nom == null || nom.isEmpty() ? "Agent" : nom, "prenom", prenom == null ? "" : prenom, "initiale", initiale,
            "collecte", Db.num(item, "montant"), "transactions", (long) Db.num(item, "nombre")));
      }
    }

    String nowIso = JacksonConfig.iso(Instant.now());
    List<Map<String, Object>> alertes = new ArrayList<>();
    long motosEnRetard = num(get(motos, "enRetard"));
    if (motosEnRetard > 0) alertes.add(Api.map("message", motosEnRetard + " motos en retard de paiement", "type", "retard", "timestamp", nowIso));
    if (budget != null && budget > 0) alertes.add(Api.map("message", budget + " demandes budgétaires en attente", "type", "info", "timestamp", nowIso));
    if (quaiPeche != null && quaiPeche > 0) alertes.add(Api.map("message", quaiPeche + " commissions frigorifiques en attente", "type", "info", "timestamp", nowIso));

    List<Map.Entry<String, Double>> sorted = new ArrayList<>(byCategory.entrySet());
    sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
    List<Map<String, Object>> categoriesOut = new ArrayList<>();
    for (var entry : sorted) categoriesOut.add(Api.map("categorie", entry.getKey(), "nombre", 0, "montant", entry.getValue()));

    Map<String, Object> stats = Api.map(
        "motos", Api.map("total", num(get(motos, "totalMotos")), "enRetard", motosEnRetard),
        "marche", Api.map("total", num(get(marche, "placesTotales")), "occupees", num(get(marche, "placesOccupees"))),
        "etatCivil", Api.map("enAttente", etatCivil == null ? 0 : etatCivil),
        "urbanisme", Api.map("enAttente", num(get(urbanisme, "enAttente"))),
        "budget", Api.map("enAttente", budget == null ? 0 : budget),
        "quaiPeche", Api.map("enAttente", quaiPeche == null ? 0 : quaiPeche),
        "validations", Api.map("total", num(get(urbanisme, "total"))));

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("totalContribuables", totalContribuables);
    result.put("totalRecettes", totalRecettes);
    result.put("totalFormations", num(get(formations, "totalFormations")));
    result.put("transactionsAujourdhui", transactionsAujourdhui);
    result.put("transactionsSemaine", transactionsSemaine);
    result.put("transactionsMois", transactionsMois);
    result.put("recettesAujourdhui", recettesAujourdhui);
    result.put("recettesMois", recettesMois);
    result.put("tauxRecouvrement", tauxRecouvrement(totalRecettes, num(orElse(() -> recouvrement.impayes(100_000).get("total"), 0))));
    result.put("totalTransactions", totalTransactions);
    result.put("totalUsers", totalUsers);
    result.put("totalAdmins", totalAdmins);
    result.put("totalAgents", totalAgents);
    result.put("alertes", alertes);
    result.put("stats", stats);
    result.put("recettesParSource", recettesParSource);
    result.put("categories", categoriesOut);
    result.put("transactionsRecentes", transactionsRecentes);
    result.put("topAgents", topAgents);
    result.put("evolutionSemaine", evolutionSemaine);
    result.put("evolutionMensuelle", evolutionMensuelle);
    return result;
  }

  /** Part de ce qui était dû qui a été enregistré : recettes ÷ (recettes + impayés restants), en pourcentage. */
  static long tauxRecouvrement(double recettes, double impayes) {
    double du = recettes + impayes;
    return du > 0 ? Math.round(recettes / du * 100) : 0;
  }

  public List<Map<String, Object>> topContribuables(int year, int limit) {
    List<Map<String, Object>> top = tableau.meilleursContribuables(year, limit + 5);
    List<Map<String, Object>> results = new ArrayList<>();
    for (Map<String, Object> tx : top) {
      String id = Db.str(tx, "contribuableId");
      if (id == null || id.isEmpty()) continue;
      Map<String, Object> contribuable = tableau.contribuable(id);
      if (contribuable != null) {
        results.add(Api.map("id", contribuable.get("id"), "prenom", contribuable.get("prenom") == null ? "" : contribuable.get("prenom"),
            "nom", contribuable.get("nom") == null ? "" : contribuable.get("nom"), "montantTotal", Db.num(tx, "montant")));
        if (results.size() >= limit) break;
      }
    }
    return results;
  }
}

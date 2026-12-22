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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.modules.motos.MotoReglement;
import sn.kafountine.gestionmunicipale.modules.motos.MotoRepository;
import sn.kafountine.gestionmunicipale.modules.recouvrement.SuiviImpayes;
import sn.kafountine.gestionmunicipale.modules.transactions.CategoryLabels;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Indicateurs du tableau de bord ; SQL dans {@link DashboardRepository}. */
@Service
public class DashboardService {
  private static final Logger LOG = LoggerFactory.getLogger(DashboardService.class);
  private static final String[] MONTHS = {"Janv.", "Févr.", "Mars", "Avr.", "Mai", "Juin", "Juil.", "Août", "Sept.", "Oct.", "Nov.", "Déc."};

  private final DashboardRepository tableau;
  private final CategoryLabels labels;
  private final SuiviImpayes recouvrement;
  private final MotoRepository motos;

  public DashboardService(DashboardRepository tableau, CategoryLabels labels, SuiviImpayes recouvrement, MotoRepository motos) {
    this.tableau = tableau;
    this.labels = labels;
    this.recouvrement = recouvrement;
    this.motos = motos;
  }

  private static <T> T orElse(Supplier<T> supplier, T fallback) {
    try {
      return supplier.get();
    } catch (RuntimeException e) {
      LOG.warn("Indicateur du tableau de bord indisponible, valeur par défaut affichée", e);
      return fallback;
    }
  }

  private static Instant startOfToday() {
    return LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant();
  }

  /** Liste puis relations, pour un ordre stable entre tickets de même date. */
  private List<DashboardVues.TicketRecent> recentTransactions(int year) {
    List<DashboardRepository.Ticket> rows = tableau.derniersTickets(year);
    Map<String, DashboardRepository.Identite> contribuables = tableau.contribuablesParId(
        rows.stream().map(DashboardRepository.Ticket::contribuableId).distinct().toList());
    Map<String, DashboardRepository.Identite> agents = tableau.utilisateursParId(rows.stream().map(DashboardRepository.Ticket::agentId).distinct().toList());
    List<DashboardVues.TicketRecent> items = new ArrayList<>();
    for (DashboardRepository.Ticket t : rows) {
      DashboardRepository.Identite c = contribuables.get(t.contribuableId());
      DashboardRepository.Identite a = agents.get(t.agentId());
      items.add(new DashboardVues.TicketRecent(t.id(), t.numero(), t.montant(), t.categorie(), t.service(), t.statut(), JacksonConfig.iso(t.createdAt()),
          c == null ? null : new DashboardVues.Personne(c.id(), c.nom(), c.prenom(), c.nin(), c.telephone()),
          a == null ? null : new DashboardVues.Agent(a.nom(), a.prenom())));
    }
    return items;
  }

  private static long countWhere(List<String> statuts, String statut) {
    return statuts.stream().filter(statut::equals).count();
  }

  private DashboardVues.Motos motos(int year) {
    // Même règle que la page des motos : échéance dépassée ou retard signalé.
    List<MotoRepository.Echeance> fiches = motos.fichesPourStatistiques(year);
    Instant now = Instant.now();
    long enRetard = fiches.stream().filter(m -> MotoReglement.estEnRetard(m.enRetard(), m.prochainPaiement(), now)).count();
    return new DashboardVues.Motos(fiches.size(), enRetard);
  }

  private DashboardVues.Marche marche(int year) {
    List<String> places = tableau.statutsPlaces(year);
    return new DashboardVues.Marche(places.size(), countWhere(places, "OCCUPEE"));
  }

  /** Initiales affichées pour un agent : prénom et nom, sinon le nom seul, « A » s'il est inconnu. */
  static String initiale(DashboardRepository.Identite user) {
    if (user == null) return "A";
    String nom = user.nom();
    String prenom = user.prenom();
    String initials = ((prenom == null || prenom.isEmpty() ? "" : prenom.substring(0, 1)) + (nom == null || nom.isEmpty() ? "" : nom.substring(0, 1))).strip();
    return initials.isEmpty() ? (nom == null || nom.isEmpty() ? null : nom.substring(0, 1)) : initials;
  }

  private List<DashboardVues.MeilleurAgent> meilleursAgents(int year) {
    List<DashboardRepository.AgentClasse> classement = orElse(() -> tableau.meilleursAgents(year), List.of());
    List<DashboardVues.MeilleurAgent> result = new ArrayList<>();
    if (classement.isEmpty()) return result;
    List<String> ids = new ArrayList<>();
    for (DashboardRepository.AgentClasse item : classement) ids.add(item.agentId());
    Map<String, DashboardRepository.Identite> users = tableau.utilisateursParId(ids);
    for (DashboardRepository.AgentClasse item : classement) {
      DashboardRepository.Identite user = users.get(item.agentId());
      String nom = user == null ? null : user.nom();
      String prenom = user == null ? null : user.prenom();
      result.add(new DashboardVues.MeilleurAgent(nom == null || nom.isEmpty() ? "Agent" : nom, prenom == null ? "" : prenom, initiale(user),
          item.montant(), item.nombre()));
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
    Map<Integer, DashboardRepository.RecetteMois> byMonth = new LinkedHashMap<>();
    for (DashboardRepository.RecetteMois row : tableau.recettesParMois(year)) byMonth.put(row.mois(), row);
    List<DashboardVues.Mois> evolutionMensuelle = new ArrayList<>();
    for (int m = 0; m < 12; m++) {
      DashboardRepository.RecetteMois row = byMonth.get(m + 1);
      evolutionMensuelle.add(row == null ? new DashboardVues.Mois(MONTHS[m], 0, 0) : new DashboardVues.Mois(MONTHS[m], row.montant(), row.nombre()));
    }

    // Les indicateurs des autres modules ne doivent jamais empêcher l'affichage du tableau de bord.
    long totalUsers = orElse(() -> tableau.nombreUtilisateurs(null), 0L);
    long totalAdmins = orElse(() -> tableau.nombreUtilisateurs("ADMIN"), 0L);
    long totalAgents = orElse(() -> tableau.nombreUtilisateurs("AGENT"), 0L);
    Map<String, Long> utilisateursParRole = orElse(tableau::utilisateursParRole, Map.of());
    long totalFormations = orElse(() -> tableau.nombreFormations(year), 0L);
    DashboardVues.Motos motos = orElse(() -> motos(year), new DashboardVues.Motos(0, 0));
    DashboardVues.Marche marche = orElse(() -> marche(year), new DashboardVues.Marche(0, 0));
    long etatCivil = orElse(() -> countWhere(tableau.statutsEtatCivil(year), "EN_ATTENTE"), 0L);
    List<String> dossiers = orElse(() -> tableau.statutsUrbanisme(year), List.of());
    long quaiPeche = orElse(() -> countWhere(tableau.statutsCommissions(year), "ENREGISTREE"), 0L);
    long budget = orElse(() -> countWhere(tableau.statutsBudget(year), "EN_ATTENTE"), 0L);

    List<DashboardVues.Source> recettesParSource = new ArrayList<>();
    for (DashboardRepository.RecetteSource row : tableau.recettesParSource(year)) {
      recettesParSource.add(new DashboardVues.Source(row.source(), row.montant(), row.nombre()));
    }
    UnaryOperator<String> label = labels.labeler();
    Map<String, Double> byCategory = new LinkedHashMap<>();
    for (DashboardRepository.RecetteCategorie item : tableau.recettesParCategorie(year)) {
      byCategory.merge(label.apply(item.categorie()), item.montant(), Double::sum);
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
        new DashboardVues.EnAttente(countWhere(dossiers, "EN_ATTENTE")), new DashboardVues.EnAttente(budget),
        new DashboardVues.EnAttente(quaiPeche), new DashboardVues.Total(dossiers.size()));
    long impayes = (long) orElse(() -> recouvrement.impayes(100_000).total(), 0d).doubleValue();

    return new DashboardVues.Statistiques(totalContribuables, totalRecettes, totalFormations, transactionsAujourdhui, transactionsSemaine,
        transactionsMois, recettesAujourdhui, recettesMois, tauxRecouvrement(totalRecettes, impayes), totalTransactions, totalUsers, totalAdmins,
        totalAgents, utilisateursParRole, alertes, stats, recettesParSource, categories, recentTransactions(year), meilleursAgents(year), evolutionSemaine,
        evolutionMensuelle);
  }

  /** Part de ce qui était dû qui a été enregistré : recettes ÷ (recettes + impayés restants), en pourcentage. */
  static long tauxRecouvrement(double recettes, double impayes) {
    double du = recettes + impayes;
    return du > 0 ? Math.round(recettes / du * 100) : 0;
  }

  public List<DashboardVues.MeilleurContribuable> topContribuables(int year, int limit) {
    List<DashboardVues.MeilleurContribuable> results = new ArrayList<>();
    for (DashboardRepository.ContribuableClasse tx : tableau.meilleursContribuables(year, limit + 5)) {
      String id = tx.contribuableId();
      if (id == null || id.isEmpty()) continue;
      DashboardRepository.Identite contribuable = tableau.contribuable(id);
      if (contribuable != null) {
        results.add(new DashboardVues.MeilleurContribuable(contribuable.id(), contribuable.prenom() == null ? "" : contribuable.prenom(),
            contribuable.nom() == null ? "" : contribuable.nom(), tx.montant()));
        if (results.size() >= limit) break;
      }
    }
    return results;
  }
}

package sn.kafountine.gestionmunicipale.modules.dashboard;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.modules.motos.MotoRepository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Requêtes du tableau de bord : recettes de tous les modules et compteurs des autres. */
@Repository
public class DashboardRepository {
  /**
   * Toutes les recettes encaissées de l'année, quel que soit le module qui les enregistre :
   * tickets payés, paiements du marché et des motos, actes délivrés, dossiers d'urbanisme validés.
   */
  private static final String LEDGER = """
      WITH recettes AS (
        SELECT 'Taxes et tickets'::text AS source, "categorie"::text AS categorie, "montant", "createdAt" AS d
          FROM "Transaction" WHERE "year" = :year AND "statut" = 'PAYE'
        UNION ALL
        SELECT 'Marché', 'Marché', "montant", COALESCE("datePaiement", "createdAt")
          FROM "MarketPayment" WHERE "year" = :year AND "statut" = 'PAYE'
        UNION ALL
        SELECT 'Motos', 'Motos', "montant", COALESCE("datePaiement", "createdAt")
          FROM "MotoPayment" WHERE "year" = :year AND "statut" = 'PAYE'
        UNION ALL
        SELECT 'État civil', 'État civil', "montant", COALESCE("encaisseLe", "createdAt")
          FROM "EtatCivilRequest" WHERE "year" = :year AND "statut" IN ('DELIVREE', 'VALIDE')
        UNION ALL
        SELECT 'Urbanisme', 'Urbanisme', "montant", COALESCE("encaisseLe", "createdAt")
          FROM "UrbanismeCase" WHERE "year" = :year AND "statut" = 'VALIDE'
      )""";

  public record Totaux(double montant, long nombre) {}

  public record RecetteSource(String source, double montant, long nombre) {}

  public record RecetteCategorie(String categorie, double montant) {}

  public record RecetteMois(int mois, double montant, long nombre) {}

  /** Ticket récent, avec les identifiants de son contribuable et de son agent. */
  public record Ticket(String id, String numero, double montant, String categorie, String service, String statut, Instant createdAt,
      String contribuableId, String agentId) {}

  public record AgentClasse(String agentId, double montant, long nombre) {}

  public record ContribuableClasse(String contribuableId, double montant) {}

  /** Identité d'un contribuable ou d'un compte ; NIN et téléphone seulement pour un contribuable. */
  public record Identite(String id, String nom, String prenom, String nin, String telephone) {
    static Identite depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Identite(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "nin"), Db.str(r, "telephone"));
    }
  }

  public record EcheanceMoto(boolean enRetard, Instant prochainPaiement) {}

  private final Db db;

  public DashboardRepository(Db db) {
    this.db = db;
  }

  // --- Recettes ----------------------------------------------------------------------------------

  public double totalRecettes(int year) {
    return Db.num(db.one(LEDGER + " SELECT COALESCE(SUM(montant), 0)::float8 AS montant FROM recettes", Db.params("year", year)), "montant");
  }

  /** Recettes de l'année encaissées à partir de `from`, et avant `to` s'il est donné. */
  public Totaux recettesEntre(int year, Instant from, Instant to) {
    Map<String, Object> row = db.one(LEDGER + " SELECT COALESCE(SUM(montant), 0)::float8 AS montant, COUNT(*)::int AS nombre"
        + " FROM recettes WHERE d >= :from AND (CAST(:to AS timestamp) IS NULL OR d < CAST(:to AS timestamp))",
        Db.params("year", year, "from", Timestamp.from(from), "to", to == null ? null : Timestamp.from(to)));
    return new Totaux(Db.num(row, "montant"), (long) Db.num(row, "nombre"));
  }

  /** Recettes par source (module), de la plus forte à la plus faible. */
  public List<RecetteSource> recettesParSource(int year) {
    return db.list(LEDGER + " SELECT source, SUM(montant)::float8 AS montant, COUNT(*)::int AS nombre FROM recettes GROUP BY source ORDER BY 2 DESC",
        Db.params("year", year)).stream()
        .map(r -> new RecetteSource(Db.str(r, "source"), Db.num(r, "montant"), (long) Db.num(r, "nombre"))).toList();
  }

  /** Recettes par catégorie stockée. */
  public List<RecetteCategorie> recettesParCategorie(int year) {
    return db.list(LEDGER + " SELECT categorie, SUM(montant)::float8 AS montant FROM recettes GROUP BY categorie", Db.params("year", year)).stream()
        .map(r -> new RecetteCategorie(Db.str(r, "categorie"), Db.num(r, "montant"))).toList();
  }

  /** Recettes par mois (1 à 12) ; un mois sans recette est absent. */
  public List<RecetteMois> recettesParMois(int year) {
    return db.list(LEDGER + " SELECT EXTRACT(MONTH FROM d)::int AS mois, SUM(montant)::float8 AS montant, COUNT(*)::int AS nombre FROM recettes GROUP BY 1",
        Db.params("year", year)).stream()
        .map(r -> new RecetteMois((int) Db.num(r, "mois"), Db.num(r, "montant"), (long) Db.num(r, "nombre"))).toList();
  }

  // --- Tickets -----------------------------------------------------------------------------------

  public long nombreTickets(int year) {
    return db.count("SELECT COUNT(*) FROM \"Transaction\" WHERE \"year\" = :year", Db.params("year", year));
  }

  /** Tickets de l'année créés depuis `from`. */
  public long nombreTicketsDepuis(int year, Instant from) {
    return db.count("SELECT COUNT(*) FROM \"Transaction\" WHERE \"year\" = :year AND \"createdAt\" >= :from", Db.params("year", year, "from", Timestamp.from(from)));
  }

  /** Les dix derniers tickets de l'année. */
  public List<Ticket> derniersTickets(int year) {
    return db.list("SELECT * FROM \"Transaction\" WHERE \"year\" = :year ORDER BY \"createdAt\" DESC LIMIT 10", Db.params("year", year)).stream()
        .map(r -> new Ticket(Db.str(r, "id"), Db.str(r, "numero"), Db.num(r, "montant"), Db.str(r, "categorie"), Db.str(r, "service"),
            Db.str(r, "statut"), Db.date(r, "createdAt"), Db.str(r, "contribuableId"), Db.str(r, "agentId")))
        .toList();
  }

  /** Les cinq agents qui ont le plus encaissé en tickets. */
  public List<AgentClasse> meilleursAgents(int year) {
    return db.list("""
        SELECT "agentId", SUM("montant") AS montant, COUNT(*) AS nombre FROM "Transaction"
        WHERE "year" = :year AND "statut" = 'PAYE' GROUP BY "agentId" ORDER BY SUM("montant") DESC LIMIT 5
        """, Db.params("year", year)).stream()
        .map(r -> new AgentClasse(Db.str(r, "agentId"), Db.num(r, "montant"), (long) Db.num(r, "nombre"))).toList();
  }

  /** Les contribuables qui ont le plus payé en tickets. */
  public List<ContribuableClasse> meilleursContribuables(int year, int nombre) {
    return db.list("""
        SELECT "contribuableId", SUM("montant") AS montant FROM "Transaction"
        WHERE "year" = :year AND "statut" = 'PAYE' GROUP BY "contribuableId" ORDER BY SUM("montant") DESC LIMIT :take
        """, Db.params("year", year, "take", nombre)).stream()
        .map(r -> new ContribuableClasse(Db.str(r, "contribuableId"), Db.num(r, "montant"))).toList();
  }

  // --- Personnes ---------------------------------------------------------------------------------

  public long nombreContribuables() {
    return db.count("SELECT COUNT(*) FROM \"Contribuable\"", Db.params());
  }

  /** Nombre de comptes, d'un seul rôle si `role` est donné. */
  public long nombreUtilisateurs(String role) {
    return role == null ? db.count("SELECT COUNT(*) FROM \"User\"", Db.params())
        : db.count("SELECT COUNT(*) FROM \"User\" WHERE \"role\" = :role", Db.params("role", role));
  }

  public Identite contribuable(String id) {
    return Identite.depuis(db.one("SELECT \"id\", \"nom\", \"prenom\" FROM \"Contribuable\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  /** Identité des contribuables (id, nom, prénom, NIN, téléphone), par id. */
  public Map<String, Identite> contribuablesParId(Collection<String> ids) {
    return parId("SELECT \"id\", \"nom\", \"prenom\", \"nin\", \"telephone\" FROM \"Contribuable\" WHERE \"id\" IN (:ids)", ids);
  }

  /** Nom et prénom des comptes, par id. */
  public Map<String, Identite> utilisateursParId(Collection<String> ids) {
    return parId("SELECT \"id\", \"nom\", \"prenom\" FROM \"User\" WHERE \"id\" IN (:ids)", ids);
  }

  private Map<String, Identite> parId(String sql, Collection<String> ids) {
    Map<String, Identite> result = new LinkedHashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row : db.list(sql, Db.params("ids", new ArrayList<>(ids)))) result.put(Db.str(row, "id"), Identite.depuis(row));
    return result;
  }

  // --- Autres modules ----------------------------------------------------------------------------

  public long nombreFormations(int year) {
    return db.count("SELECT COUNT(*) FROM \"TrainingProgram\" WHERE \"year\" = :year", Db.params("year", year));
  }

  /** Retard et échéance des motos visibles de l'année. */
  public List<EcheanceMoto> motos(int year) {
    return db.list("SELECT \"enRetard\", \"prochainPaiement\" FROM \"MotoRegistration\" m WHERE \"year\" = :year AND " + MotoRepository.VISIBLE,
        Db.params("year", year)).stream()
        .map(r -> new EcheanceMoto(Boolean.TRUE.equals(r.get("enRetard")), Db.date(r, "prochainPaiement"))).toList();
  }

  /** Statut de chaque élément de l'année d'une table (places, demandes, dossiers, commissions…). */
  private List<String> statuts(String table, int year) {
    return db.list("SELECT \"statut\" FROM \"" + table + "\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> Db.str(r, "statut")).toList();
  }

  public List<String> statutsPlaces(int year) {
    return statuts("MarketPlace", year);
  }

  public List<String> statutsEtatCivil(int year) {
    return statuts("EtatCivilRequest", year);
  }

  public List<String> statutsUrbanisme(int year) {
    return statuts("UrbanismeCase", year);
  }

  public List<String> statutsCommissions(int year) {
    return statuts("FishCommission", year);
  }

  public List<String> statutsBudget(int year) {
    return statuts("BudgetRequest", year);
  }
}

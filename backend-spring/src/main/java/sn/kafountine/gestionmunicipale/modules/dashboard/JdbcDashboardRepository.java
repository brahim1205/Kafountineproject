package sn.kafountine.gestionmunicipale.modules.dashboard;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.modules.motos.JdbcMotoRepository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link DashboardRepository}. */
@Repository
public class JdbcDashboardRepository implements DashboardRepository {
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

  private final Db db;

  public JdbcDashboardRepository(Db db) {
    this.db = db;
  }

  @Override
  public double totalRecettes(int year) {
    return Db.num(db.one(LEDGER + " SELECT COALESCE(SUM(montant), 0)::float8 AS montant FROM recettes", Db.params("year", year)), "montant");
  }

  @Override
  public Totaux recettesEntre(int year, Instant from, Instant to) {
    Map<String, Object> row = db.one(LEDGER + " SELECT COALESCE(SUM(montant), 0)::float8 AS montant, COUNT(*)::int AS nombre"
        + " FROM recettes WHERE d >= :from AND (CAST(:to AS timestamp) IS NULL OR d < CAST(:to AS timestamp))",
        Db.params("year", year, "from", Timestamp.from(from), "to", to == null ? null : Timestamp.from(to)));
    return new Totaux(Db.num(row, "montant"), (long) Db.num(row, "nombre"));
  }

  @Override
  public List<RecetteSource> recettesParSource(int year) {
    return db.list(LEDGER + " SELECT source, SUM(montant)::float8 AS montant, COUNT(*)::int AS nombre FROM recettes GROUP BY source ORDER BY 2 DESC",
        Db.params("year", year)).stream()
        .map(r -> new RecetteSource(Db.str(r, "source"), Db.num(r, "montant"), (long) Db.num(r, "nombre"))).toList();
  }

  @Override
  public List<RecetteCategorie> recettesParCategorie(int year) {
    return db.list(LEDGER + " SELECT categorie, SUM(montant)::float8 AS montant FROM recettes GROUP BY categorie", Db.params("year", year)).stream()
        .map(r -> new RecetteCategorie(Db.str(r, "categorie"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<RecetteMois> recettesParMois(int year) {
    return db.list(LEDGER + " SELECT EXTRACT(MONTH FROM d)::int AS mois, SUM(montant)::float8 AS montant, COUNT(*)::int AS nombre FROM recettes GROUP BY 1",
        Db.params("year", year)).stream()
        .map(r -> new RecetteMois((int) Db.num(r, "mois"), Db.num(r, "montant"), (long) Db.num(r, "nombre"))).toList();
  }

  @Override
  public long nombreTickets(int year) {
    return db.count("SELECT COUNT(*) FROM \"Transaction\" WHERE \"year\" = :year", Db.params("year", year));
  }

  @Override
  public long nombreTicketsDepuis(int year, Instant from) {
    return db.count("SELECT COUNT(*) FROM \"Transaction\" WHERE \"year\" = :year AND \"createdAt\" >= :from", Db.params("year", year, "from", Timestamp.from(from)));
  }

  @Override
  public List<Ticket> derniersTickets(int year) {
    return db.list("SELECT * FROM \"Transaction\" WHERE \"year\" = :year ORDER BY \"createdAt\" DESC LIMIT 10", Db.params("year", year)).stream()
        .map(r -> new Ticket(Db.str(r, "id"), Db.str(r, "numero"), Db.num(r, "montant"), Db.str(r, "categorie"), Db.str(r, "service"),
            Db.str(r, "statut"), Db.date(r, "createdAt"), Db.str(r, "contribuableId"), Db.str(r, "agentId")))
        .toList();
  }

  @Override
  public List<AgentClasse> meilleursAgents(int year) {
    return db.list("""
        SELECT "agentId", SUM("montant") AS montant, COUNT(*) AS nombre FROM "Transaction"
        WHERE "year" = :year AND "statut" = 'PAYE' GROUP BY "agentId" ORDER BY SUM("montant") DESC LIMIT 5
        """, Db.params("year", year)).stream()
        .map(r -> new AgentClasse(Db.str(r, "agentId"), Db.num(r, "montant"), (long) Db.num(r, "nombre"))).toList();
  }

  @Override
  public List<ContribuableClasse> meilleursContribuables(int year, int nombre) {
    return db.list("""
        SELECT "contribuableId", SUM("montant") AS montant FROM "Transaction"
        WHERE "year" = :year AND "statut" = 'PAYE' GROUP BY "contribuableId" ORDER BY SUM("montant") DESC LIMIT :take
        """, Db.params("year", year, "take", nombre)).stream()
        .map(r -> new ContribuableClasse(Db.str(r, "contribuableId"), Db.num(r, "montant"))).toList();
  }

  @Override
  public long nombreContribuables() {
    return db.count("SELECT COUNT(*) FROM \"Contribuable\"", Db.params());
  }

  @Override
  public long nombreUtilisateurs(String role) {
    return role == null ? db.count("SELECT COUNT(*) FROM \"User\"", Db.params())
        : db.count("SELECT COUNT(*) FROM \"User\" WHERE \"role\" = :role", Db.params("role", role));
  }

  @Override
  public Identite contribuable(String id) {
    return Identite.depuis(db.one("SELECT \"id\", \"nom\", \"prenom\" FROM \"Contribuable\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  @Override
  public Map<String, Identite> contribuablesParId(Collection<String> ids) {
    return parId("SELECT \"id\", \"nom\", \"prenom\", \"nin\", \"telephone\" FROM \"Contribuable\" WHERE \"id\" IN (:ids)", ids);
  }

  @Override
  public Map<String, Identite> utilisateursParId(Collection<String> ids) {
    return parId("SELECT \"id\", \"nom\", \"prenom\" FROM \"User\" WHERE \"id\" IN (:ids)", ids);
  }

  private Map<String, Identite> parId(String sql, Collection<String> ids) {
    Map<String, Identite> result = new LinkedHashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row : db.list(sql, Db.params("ids", new ArrayList<>(ids)))) result.put(Db.str(row, "id"), Identite.depuis(row));
    return result;
  }

  @Override
  public long nombreFormations(int year) {
    return db.count("SELECT COUNT(*) FROM \"TrainingProgram\" WHERE \"year\" = :year", Db.params("year", year));
  }

  @Override
  public List<EcheanceMoto> motos(int year) {
    return db.list("SELECT \"enRetard\", \"prochainPaiement\" FROM \"MotoRegistration\" m WHERE \"year\" = :year AND " + JdbcMotoRepository.VISIBLE,
        Db.params("year", year)).stream()
        .map(r -> new EcheanceMoto(Boolean.TRUE.equals(r.get("enRetard")), Db.date(r, "prochainPaiement"))).toList();
  }

  /** Statut de chaque élément de l'année d'une table (places, demandes, dossiers, commissions…). */
  private List<String> statuts(String table, int year) {
    return db.list("SELECT \"statut\" FROM \"" + table + "\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> Db.str(r, "statut")).toList();
  }

  @Override
  public List<String> statutsPlaces(int year) {
    return statuts("MarketPlace", year);
  }

  @Override
  public List<String> statutsEtatCivil(int year) {
    return statuts("EtatCivilRequest", year);
  }

  @Override
  public List<String> statutsUrbanisme(int year) {
    return statuts("UrbanismeCase", year);
  }

  @Override
  public List<String> statutsCommissions(int year) {
    return statuts("FishCommission", year);
  }

  @Override
  public List<String> statutsBudget(int year) {
    return statuts("BudgetRequest", year);
  }
}

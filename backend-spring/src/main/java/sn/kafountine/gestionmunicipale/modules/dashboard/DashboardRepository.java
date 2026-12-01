package sn.kafountine.gestionmunicipale.modules.dashboard;

import java.sql.Timestamp;
import java.time.Instant;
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

  /** Recettes par source (module), de la plus forte à la plus faible : source, montant, nombre. */
  public List<Map<String, Object>> recettesParSource(int year) {
    return db.list(LEDGER + " SELECT source, SUM(montant)::float8 AS montant, COUNT(*)::int AS nombre FROM recettes GROUP BY source ORDER BY 2 DESC",
        Db.params("year", year));
  }

  /** Recettes par catégorie stockée : categorie, montant. */
  public List<Map<String, Object>> recettesParCategorie(int year) {
    return db.list(LEDGER + " SELECT categorie, SUM(montant)::float8 AS montant FROM recettes GROUP BY categorie", Db.params("year", year));
  }

  /** Recettes par mois (1 à 12) : mois, montant, nombre. */
  public List<Map<String, Object>> recettesParMois(int year) {
    return db.list(LEDGER + " SELECT EXTRACT(MONTH FROM d)::int AS mois, SUM(montant)::float8 AS montant, COUNT(*)::int AS nombre FROM recettes GROUP BY 1",
        Db.params("year", year));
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
  public List<Map<String, Object>> derniersTickets(int year) {
    return db.list("SELECT * FROM \"Transaction\" WHERE \"year\" = :year ORDER BY \"createdAt\" DESC LIMIT 10", Db.params("year", year));
  }

  /** Les cinq agents qui ont le plus encaissé en tickets : agentId, montant, nombre. */
  public List<Map<String, Object>> meilleursAgents(int year) {
    return db.list("""
        SELECT "agentId", SUM("montant") AS montant, COUNT(*) AS nombre FROM "Transaction"
        WHERE "year" = :year AND "statut" = 'PAYE' GROUP BY "agentId" ORDER BY SUM("montant") DESC LIMIT 5
        """, Db.params("year", year));
  }

  /** Les contribuables qui ont le plus payé en tickets : contribuableId, montant. */
  public List<Map<String, Object>> meilleursContribuables(int year, int nombre) {
    return db.list("""
        SELECT "contribuableId", SUM("montant") AS montant FROM "Transaction"
        WHERE "year" = :year AND "statut" = 'PAYE' GROUP BY "contribuableId" ORDER BY SUM("montant") DESC LIMIT :take
        """, Db.params("year", year, "take", nombre));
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

  public Map<String, Object> contribuable(String id) {
    return db.one("SELECT \"id\", \"nom\", \"prenom\" FROM \"Contribuable\" WHERE \"id\" = :id", Db.params("id", id));
  }

  /** Identité des contribuables (id, nom, prénom, NIN, téléphone), par id. */
  public Map<String, Map<String, Object>> contribuablesParId(Collection<?> ids) {
    return parId("SELECT \"id\", \"nom\", \"prenom\", \"nin\", \"telephone\" FROM \"Contribuable\" WHERE \"id\" IN (:ids)", ids);
  }

  /** Nom et prénom des comptes, par id. */
  public Map<String, Map<String, Object>> utilisateursParId(Collection<?> ids) {
    return parId("SELECT \"id\", \"nom\", \"prenom\" FROM \"User\" WHERE \"id\" IN (:ids)", ids);
  }

  private Map<String, Map<String, Object>> parId(String sql, Collection<?> ids) {
    Map<String, Map<String, Object>> result = new LinkedHashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row : db.list(sql, Db.params("ids", new java.util.ArrayList<>(ids)))) result.put(Db.str(row, "id"), row);
    return result;
  }

  // --- Autres modules ----------------------------------------------------------------------------

  public List<Map<String, Object>> formations(int year) {
    return db.list("SELECT \"budget\", \"statut\" FROM \"TrainingProgram\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public long nombreJeunes(int year) {
    return db.list("SELECT \"id\" FROM \"YouthProfile\" WHERE \"year\" = :year", Db.params("year", year)).size();
  }

  /** Statut final de chaque inscription aux formations de l'année. */
  public List<Map<String, Object>> inscriptions(int year) {
    return db.list("""
        SELECT e."statutFinal" FROM "YouthEnrollment" e INNER JOIN "TrainingProgram" f ON f."id" = e."formationId" WHERE f."year" = :year
        """, Db.params("year", year));
  }

  /** Retard et échéance des motos visibles de l'année. */
  public List<Map<String, Object>> motos(int year) {
    return db.list("SELECT \"enRetard\", \"prochainPaiement\" FROM \"MotoRegistration\" m WHERE \"year\" = :year AND " + MotoRepository.VISIBLE,
        Db.params("year", year));
  }

  public List<Map<String, Object>> places(int year) {
    return db.list("SELECT \"statut\", \"occupantId\" FROM \"MarketPlace\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public List<Map<String, Object>> demandesEtatCivil(int year) {
    return db.list("SELECT \"montant\", \"statut\" FROM \"EtatCivilRequest\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public List<Map<String, Object>> dossiersUrbanisme(int year) {
    return db.list("SELECT \"montant\", \"statut\" FROM \"UrbanismeCase\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public List<Map<String, Object>> commissions(int year) {
    return db.list("SELECT \"poids\", \"statut\" FROM \"FishCommission\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public List<Map<String, Object>> demandesBudget(int year) {
    return db.list("SELECT \"statut\" FROM \"BudgetRequest\" WHERE \"year\" = :year", Db.params("year", year));
  }
}

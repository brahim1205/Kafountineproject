package sn.kafountine.gestionmunicipale.modules.transactions;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/** Accès SQL aux tickets de recettes (table "Transaction") : aucune règle métier ici. */
@Repository
public class TransactionRepository {
  /** Champs du compte d'un agent rendus avec ses tickets : jamais le mot de passe. */
  private static final String AGENT_PUBLIC = "\"id\", \"email\", \"nom\", \"prenom\", \"role\", \"telephone\", \"isActive\", \"lastLogin\", \"createdAt\", \"updatedAt\"";
  private static final String FROM = " FROM \"Transaction\" t";
  private static final long DAY_MS = 24L * 60 * 60 * 1000;

  public record Totaux(double montant, long nombre) {}

  /** Numéro, montant et service d'un ticket, pour le journal d'audit. */
  public record Resume(String numero, double montant, String service) {}

  /** Année et caisse d'origine d'un ticket : elles décident s'il est encore modifiable. */
  public record Origine(int year, String agentId, Instant createdAt) {}

  /** Ce qui fixe le montant d'un ticket délivré. */
  public record Tarification(String categorie, String service, int quantite, double montant) {}

  public record Nouveau(String id, String numero, String contribuableId, String agentId, String categorie, String service, int quantite,
      double montant, String modePaiement, String statut, Instant date, int year, Instant now) {}

  private final Db db;

  public TransactionRepository(Db db) {
    this.db = db;
  }

  // --- Filtres -----------------------------------------------------------------------------------

  /** Clause WHERE des critères (FROM "Transaction" t) ; les valeurs vont dans params. */
  private static String where(TransactionCriteria criteria, MapSqlParameterSource params) {
    List<String> clauses = new ArrayList<>();
    String[] words = criteria.search() == null ? new String[0] : criteria.search().strip().split("\\s+");
    int i = 0;
    for (String word : words) {
      if (word.isEmpty() || i >= 5) continue;
      String name = "w" + i++;
      // Prisma « contains » n'échappe ni % ni _ ; le NIN est comparé en respectant la casse.
      // Filtres sur la relation écrits comme Prisma (sous-requêtes IN), pour un plan et un ordre identiques.
      String sub = "t.\"contribuableId\" IN (SELECT c.\"id\" FROM \"Contribuable\" c WHERE c.";
      clauses.add("(t.\"numero\" ILIKE :" + name + " OR t.\"service\" ILIKE :" + name + " OR t.\"categorie\" ILIKE :" + name
          + " OR " + sub + "\"nom\" ILIKE :" + name + ") OR " + sub + "\"prenom\" ILIKE :" + name + ") OR " + sub + "\"nin\" LIKE :" + name + "))");
      params.addValue(name, "%" + word + "%");
    }
    if (criteria.categories() != null && !criteria.categories().isEmpty()) {
      clauses.add("t.\"categorie\" IN (:categories)");
      params.addValue("categories", criteria.categories());
    } else if (criteria.categorie() != null && !criteria.categorie().isEmpty()) {
      clauses.add("t.\"categorie\" = :categorie");
      params.addValue("categorie", criteria.categorie());
    }
    if (criteria.excludeEtatCivil()) {
      clauses.add("t.\"categorie\" !~* '^[eé]tat[ _-]?civil'");
    }
    if (criteria.statut() != null && !criteria.statut().isEmpty()) {
      clauses.add("t.\"statut\" = :statut");
      params.addValue("statut", criteria.statut());
    }
    if (criteria.year() != null && criteria.year() != 0) {
      clauses.add("t.\"year\" = :year");
      params.addValue("year", criteria.year());
    }
    if (criteria.agentId() != null && !criteria.agentId().isEmpty()) {
      clauses.add("t.\"agentId\" = :agentId");
      params.addValue("agentId", criteria.agentId());
    }
    Instant from = Js.utcDay(criteria.startDate());
    Instant until = Js.utcDay(criteria.endDate());
    if (from != null) {
      clauses.add("t.\"date\" >= :from");
      params.addValue("from", Timestamp.from(from));
    }
    if (until != null) {
      clauses.add("t.\"date\" < :until");
      params.addValue("until", Timestamp.from(until.plusMillis(DAY_MS)));
    }
    return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
  }

  // --- Lecture -----------------------------------------------------------------------------------

  /** Nombre de tickets par catégorie stockée (toutes années si year est null ou 0). */
  public List<Map<String, Object>> compteParCategorie(Integer year) {
    if (year != null && year != 0) {
      return db.list("SELECT \"categorie\", COUNT(*) AS nombre FROM \"Transaction\" WHERE \"year\" = :year GROUP BY \"categorie\"", Db.params("year", year));
    }
    return db.list("SELECT \"categorie\", COUNT(*) AS nombre FROM \"Transaction\" GROUP BY \"categorie\"");
  }

  /** Une page de tickets, du plus récent au plus ancien. */
  public List<Map<String, Object>> page(TransactionCriteria criteria, int limit, long offset) {
    MapSqlParameterSource params = new MapSqlParameterSource();
    String where = where(criteria, params);
    params.addValue("limit", limit).addValue("offset", offset);
    return db.list("SELECT t.*" + FROM + where + " ORDER BY t.\"createdAt\" DESC LIMIT :limit OFFSET :offset", params);
  }

  public long compter(TransactionCriteria criteria) {
    MapSqlParameterSource params = new MapSqlParameterSource();
    return db.count("SELECT COUNT(*)" + FROM + where(criteria, params), params);
  }

  /** Montant et nombre des tickets payés parmi ceux qui répondent aux critères. */
  public Totaux totauxPayes(TransactionCriteria criteria) {
    MapSqlParameterSource params = new MapSqlParameterSource();
    String where = where(criteria, params);
    String paidWhere = where.isEmpty() ? " WHERE t.\"statut\" = 'PAYE'" : where + " AND t.\"statut\" = 'PAYE'";
    Map<String, Object> row = db.one("SELECT COALESCE(SUM(t.\"montant\"), 0) AS montant, COUNT(*) AS nombre" + FROM + paidWhere, params);
    return new Totaux(Db.num(row, "montant"), (long) Db.num(row, "nombre"));
  }

  public Map<String, Map<String, Object>> contribuablesParId(Collection<String> ids) {
    return parId("SELECT * FROM \"Contribuable\" WHERE \"id\" IN (:ids)", ids);
  }

  public Map<String, Map<String, Object>> agentsParId(Collection<String> ids) {
    return parId("SELECT " + AGENT_PUBLIC + " FROM \"User\" WHERE \"id\" IN (:ids)", ids);
  }

  private Map<String, Map<String, Object>> parId(String sql, Collection<String> ids) {
    Map<String, Map<String, Object>> result = new LinkedHashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row : db.list(sql, Db.params("ids", new ArrayList<>(ids)))) result.put(Db.str(row, "id"), row);
    return result;
  }

  /** Recettes payées d'une année par catégorie, éventuellement limitées à [from, to). */
  public List<Map<String, Object>> payesParCategorie(int year, Instant from, Instant to) {
    String range = from != null ? " AND \"date\" >= :from AND \"date\" < :to" : "";
    return db.list("SELECT \"categorie\", COALESCE(SUM(\"montant\"), 0) AS montant, COUNT(*) AS nombre FROM \"Transaction\""
        + " WHERE \"year\" = :year AND \"statut\" = 'PAYE'" + range + " GROUP BY \"categorie\"",
        Db.params("year", year, "from", from, "to", to));
  }

  /** Tous les tickets d'une année, quel que soit leur statut. */
  public Totaux totauxAnnee(int year) {
    Map<String, Object> row = db.one("SELECT COUNT(*) AS nombre, COALESCE(SUM(\"montant\"), 0) AS montant FROM \"Transaction\" WHERE \"year\" = :year",
        Db.params("year", year));
    return new Totaux(Db.num(row, "montant"), (long) Db.num(row, "nombre"));
  }

  /** Lot d'export trié (createdAt, id) décroissant, après le curseur s'il est donné. */
  public List<Map<String, Object>> lotExport(TransactionCriteria criteria, Instant cursorCreatedAt, String cursorId, int taille) {
    MapSqlParameterSource params = new MapSqlParameterSource();
    String where = where(criteria, params);
    if (cursorId != null) {
      where += (where.isEmpty() ? " WHERE " : " AND ") + "(t.\"createdAt\" < :cursorCreatedAt OR (t.\"createdAt\" = :cursorCreatedAt AND t.\"id\" < :cursorId))";
      params.addValue("cursorCreatedAt", Timestamp.from(cursorCreatedAt)).addValue("cursorId", cursorId);
    }
    params.addValue("limit", taille);
    return db.list("SELECT t.\"id\", t.\"numero\", t.\"date\", t.\"categorie\", t.\"service\", t.\"montant\", t.\"statut\","
        + " t.\"modePaiement\", t.\"createdAt\", c.\"nom\" AS \"cNom\", c.\"prenom\" AS \"cPrenom\", c.\"nin\" AS \"cNin\","
        + " a.\"nom\" AS \"aNom\", a.\"prenom\" AS \"aPrenom\"" + FROM + " LEFT JOIN \"Contribuable\" c ON c.\"id\" = t.\"contribuableId\" LEFT JOIN \"User\" a ON a.\"id\" = t.\"agentId\""
        + where + " ORDER BY t.\"createdAt\" DESC, t.\"id\" DESC LIMIT :limit", params);
  }

  /** Ligne complète d'un ticket, telle que stockée. */
  public Map<String, Object> ligne(String id) {
    return db.one("SELECT * FROM \"Transaction\" WHERE \"id\" = :id", Db.params("id", id));
  }

  public Optional<Resume> resume(String id) {
    Map<String, Object> row = db.one("SELECT \"numero\", \"montant\", \"service\" FROM \"Transaction\" WHERE \"id\" = :id", Db.params("id", id));
    return row == null ? Optional.empty() : Optional.of(new Resume(Db.str(row, "numero"), Db.num(row, "montant"), Db.str(row, "service")));
  }

  public Optional<Origine> origine(String id) {
    Map<String, Object> row = db.one("SELECT \"year\", \"agentId\", \"createdAt\" FROM \"Transaction\" WHERE \"id\" = :id", Db.params("id", id));
    return row == null ? Optional.empty() : Optional.of(new Origine((int) Db.num(row, "year"), Db.str(row, "agentId"), Db.date(row, "createdAt")));
  }

  public Optional<Tarification> tarification(String id) {
    Map<String, Object> row = db.one("SELECT \"categorie\", \"service\", \"quantite\", \"montant\" FROM \"Transaction\" WHERE \"id\" = :id", Db.params("id", id));
    return row == null ? Optional.empty()
        : Optional.of(new Tarification(Db.str(row, "categorie"), Db.str(row, "service"), (int) Db.num(row, "quantite"), Db.num(row, "montant")));
  }

  public String statut(String id) {
    return Db.str(db.one("SELECT \"statut\" FROM \"Transaction\" WHERE \"id\" = :id", Db.params("id", id)), "statut");
  }

  /** Montant d'une pénalité du barème, absent si le type est inconnu. */
  public Optional<Double> montantPenalite(String type) {
    Map<String, Object> row = db.one("SELECT \"montant\" FROM \"AppSettingPenalty\" WHERE \"type\" = :type LIMIT 1", Db.params("type", type));
    return row == null ? Optional.empty() : Optional.of(Db.num(row, "montant"));
  }

  // --- Écritures ---------------------------------------------------------------------------------

  public void inserer(Nouveau t) {
    db.update("""
        INSERT INTO "Transaction" ("id", "numero", "contribuableId", "agentId", "categorie", "service", "quantite", "tarifUnitaire", "montant",
          "modePaiement", "statut", "date", "year", "createdAt", "updatedAt")
        VALUES (:id, :numero, :contribuableId, :agentId, :categorie, :service, :quantite, :montant, :montant, :modePaiement, :statut, :date, :year, :now, :now)
        """, Db.params("id", t.id(), "numero", t.numero(), "contribuableId", t.contribuableId(), "agentId", t.agentId(), "categorie", t.categorie(),
        "service", t.service(), "quantite", t.quantite(), "montant", t.montant(), "modePaiement", t.modePaiement(),
        "statut", t.statut(), "date", t.date(), "year", t.year(), "now", t.now()));
  }

  /** Met à jour les colonnes données (noms fixés par le service) ; renvoie le nombre de lignes modifiées. */
  public int modifier(String id, Map<String, Object> colonnes, Instant updatedAt) {
    MapSqlParameterSource params = new MapSqlParameterSource("id", id).addValue("updatedAt", Timestamp.from(updatedAt));
    StringBuilder set = new StringBuilder("\"updatedAt\" = :updatedAt");
    colonnes.forEach((key, value) -> {
      set.append(", \"").append(key).append("\" = :").append(key);
      params.addValue(key, value);
    });
    return db.update("UPDATE \"Transaction\" SET " + set + " WHERE \"id\" = :id", params);
  }

  /** Passe le ticket en ANNULE ; 0 s'il l'était déjà ou n'existe pas. */
  public int annuler(String id) {
    return db.update("UPDATE \"Transaction\" SET \"statut\" = 'ANNULE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id AND \"statut\" <> 'ANNULE'",
        Db.params("id", id));
  }
}

package sn.kafountine.gestionmunicipale.modules.caisse;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/**
 * Accès SQL aux encaissements de tous les modules et aux clôtures de caisse ("CashClosure").
 * `sansEtatCivil` écarte l'état civil, hors du périmètre du régisseur.
 */
@Repository
public class CaisseRepository {
  private static final String ENCAISSEMENTS = """
      WITH encaissements AS (
        -- Les anciens tickets d'acte d'état civil comptent comme état civil, comme dans l'activité des agents.
        SELECT CASE WHEN "categorie" ~* '^[eé]tat[ _-]?civil' THEN 'État civil' ELSE 'Tickets' END AS source, "numero"::text AS numero, "service"::text AS libelle, "montant", "modePaiement" AS mode, "createdAt" AS d, "agentId"
          FROM "Transaction" WHERE "statut" = 'PAYE'
        UNION ALL
        SELECT 'Marché', COALESCE("numeroRecu", "reference", "id"), "periode", "montant", "modePaiement", COALESCE("datePaiement", "createdAt"), "agentId"
          FROM "MarketPayment" WHERE "statut" = 'PAYE'
        UNION ALL
        SELECT 'Motos', COALESCE("numeroRecu", "id"), "type", "montant", "modePaiement", COALESCE("datePaiement", "createdAt"), "agentId"
          FROM "MotoPayment" WHERE "statut" = 'PAYE'
        UNION ALL
        SELECT 'État civil', "numero", "typeDocument", "montant", "modePaiement", COALESCE("encaisseLe", "createdAt"), COALESCE("encaissePar", "agentId")
          FROM "EtatCivilRequest" WHERE "statut" IN ('DELIVREE', 'VALIDE')
        UNION ALL
        SELECT 'Urbanisme', "numero", "type", "montant", "modePaiement", COALESCE("encaisseLe", "createdAt"), COALESCE("encaissePar", "agentId")
          FROM "UrbanismeCase" WHERE "statut" = 'VALIDE'
      )
      """;

  private static final String RECETTES_PAR_MODULE = """
      WITH recettes AS (
        SELECT CASE WHEN "categorie" ~* '^[eé]tat[ _-]?civil' THEN 'État civil' ELSE 'Taxes' END AS module, "montant", "createdAt" AS d, "agentId"
          FROM "Transaction" WHERE "statut" = 'PAYE'
        UNION ALL
        SELECT 'Marché', "montant", COALESCE("datePaiement", "createdAt"), "agentId" FROM "MarketPayment" WHERE "statut" = 'PAYE'
        UNION ALL
        SELECT 'Motos', "montant", COALESCE("datePaiement", "createdAt"), "agentId" FROM "MotoPayment" WHERE "statut" = 'PAYE'
        UNION ALL
        SELECT 'État civil', "montant", COALESCE("encaisseLe", "createdAt"), COALESCE("encaissePar", "agentId")
          FROM "EtatCivilRequest" WHERE "statut" IN ('DELIVREE', 'VALIDE')
        UNION ALL
        SELECT 'Urbanisme', "montant", COALESCE("encaisseLe", "createdAt"), COALESCE("encaissePar", "agentId")
          FROM "UrbanismeCase" WHERE "statut" = 'VALIDE'
      )
      SELECT r."agentId", TRIM(COALESCE(u."prenom", '') || ' ' || COALESCE(u."nom", '')) AS "agent", u."role", r.module,
             SUM(r."montant") AS "montant", COUNT(*)::int AS "nombre"
      FROM recettes r INNER JOIN "User" u ON u."id" = r."agentId"
      WHERE r.d >= CAST(:debut AS timestamp) AND r.d < CAST(:fin AS timestamp)
      GROUP BY 1, 2, 3, 4
      """;

  private static final String SELECT_CLOTURE = """
      SELECT c.*, TRIM(COALESCE(u."prenom", '') || ' ' || COALESCE(u."nom", '')) AS "agent"
      FROM "CashClosure" c INNER JOIN "User" u ON u."id" = c."agentId"
      """;

  /** Encaissement d'une journée, tous modules confondus. */
  public record Encaissement(String source, String numero, String libelle, double montant, String mode, Instant date) {}

  /** Total encaissé par un agent dans la journée. */
  public record TotalAgent(String agentId, String agent, double montant, Integer nombre) {}

  /** Recettes d'un agent pour un module sur une période. */
  public record RecetteModule(String agentId, String agent, String role, String module, double montant, long nombre) {}

  public record NouvelleCloture(String id, LocalDate jour, String agentId, double attendu, double compte, double ecart, Object nombre,
      String observations, String par) {}

  private final Db db;

  public CaisseRepository(Db db) {
    this.db = db;
  }

  private static MapSqlParameterSource periode(LocalDate debut, LocalDate fin) {
    return Db.params("debut", Timestamp.from(debut.atStartOfDay().toInstant(ZoneOffset.UTC)),
        "fin", Timestamp.from(fin.atStartOfDay().toInstant(ZoneOffset.UTC)));
  }

  public boolean estCloturee(String agentId, LocalDate jour) {
    return db.count("SELECT COUNT(*) FROM \"CashClosure\" WHERE \"agentId\" = :agentId AND \"jour\" = CAST(:jour AS date)",
        Db.params("agentId", agentId, "jour", jour.toString())) > 0;
  }

  /** Clôture d'un agent pour un jour, avec le nom de l'agent ; null si la caisse est ouverte. */
  public ClotureCaisse cloture(String agentId, LocalDate jour) {
    return ClotureCaisse.depuis(db.one(SELECT_CLOTURE + " WHERE c.\"agentId\" = :agentId AND c.\"jour\" = CAST(:jour AS date)",
        Db.params("agentId", agentId, "jour", jour.toString())));
  }

  public ClotureCaisse clotureParId(String id) {
    return ClotureCaisse.depuis(db.one(SELECT_CLOTURE + " WHERE c.\"id\" = :id", Db.params("id", id)));
  }

  /** Encaissements d'un agent sur une journée, du plus ancien au plus récent. */
  public List<Encaissement> encaissements(String agentId, LocalDate jour, boolean sansEtatCivil) {
    return db.list(ENCAISSEMENTS + " SELECT * FROM encaissements WHERE d >= CAST(:debut AS timestamp) AND d < CAST(:fin AS timestamp)"
        + " AND \"agentId\" = :agentId" + (sansEtatCivil ? " AND source <> 'État civil'" : "") + " ORDER BY d ASC",
        periode(jour, jour.plusDays(1)).addValue("agentId", agentId)).stream()
        .map(r -> new Encaissement(Db.str(r, "source"), Db.str(r, "numero"), Db.str(r, "libelle"), Db.num(r, "montant"), Db.str(r, "mode"), Db.date(r, "d")))
        .toList();
  }

  /** Prénom et nom de l'agent, absent s'il n'existe pas. */
  public Optional<String> nomAgent(String id) {
    Map<String, Object> row = db.one("SELECT TRIM(COALESCE(\"prenom\", '') || ' ' || COALESCE(\"nom\", '')) AS \"nom\" FROM \"User\" WHERE \"id\" = :id",
        Db.params("id", id));
    return row == null ? Optional.empty() : Optional.of(Db.str(row, "nom"));
  }

  /** Total et nombre d'encaissements de la journée, par agent, du plus gros total au plus petit. */
  public List<TotalAgent> totauxParAgent(LocalDate jour, boolean sansEtatCivil) {
    return db.list(ENCAISSEMENTS + """
         SELECT e."agentId", TRIM(COALESCE(u."prenom", '') || ' ' || COALESCE(u."nom", '')) AS "agent", SUM(e."montant") AS "montant", COUNT(*)::int AS "nombre"
         FROM encaissements e INNER JOIN "User" u ON u."id" = e."agentId"
         WHERE e.d >= CAST(:debut AS timestamp) AND e.d < CAST(:fin AS timestamp)""" + (sansEtatCivil ? " AND e.source <> 'État civil'" : "") + """
         GROUP BY 1, 2 ORDER BY 3 DESC
        """, periode(jour, jour.plusDays(1))).stream()
        .map(r -> new TotalAgent(Db.str(r, "agentId"), Db.str(r, "agent"), Db.num(r, "montant"), r.get("nombre") instanceof Number n ? n.intValue() : null))
        .toList();
  }

  /** Clôtures d'une journée ; sans celles des agents d'état civil si demandé. */
  public List<ClotureCaisse> cloturesDuJour(LocalDate jour, boolean sansEtatCivil) {
    return db.list(SELECT_CLOTURE + " WHERE c.\"jour\" = CAST(:jour AS date)" + (sansEtatCivil ? " AND u.\"role\" <> 'ETAT_CIVIL'" : ""),
        Db.params("jour", jour.toString())).stream().map(ClotureCaisse::depuis).toList();
  }

  /** Recettes par agent et par module sur [debut, fin[. */
  public List<RecetteModule> recettesParModule(LocalDate debut, LocalDate fin) {
    return db.list(RECETTES_PAR_MODULE, periode(debut, fin)).stream()
        .map(r -> new RecetteModule(Db.str(r, "agentId"), Db.str(r, "agent"), Db.str(r, "role"), Db.str(r, "module"), Db.num(r, "montant"),
            (long) Db.num(r, "nombre")))
        .toList();
  }

  /** Dernières clôtures, filtrées par agent et statut s'ils sont donnés. */
  public List<ClotureCaisse> clotures(String agentId, String statut, int limit) {
    StringBuilder where = new StringBuilder(" WHERE 1 = 1");
    MapSqlParameterSource params = Db.params("limit", limit);
    if (agentId != null) {
      where.append(" AND c.\"agentId\" = :agentId");
      params.addValue("agentId", agentId);
    }
    if (statut != null) {
      where.append(" AND c.\"statut\" = :statut");
      params.addValue("statut", statut);
    }
    return db.list(SELECT_CLOTURE + where + " ORDER BY c.\"jour\" DESC, c.\"createdAt\" DESC LIMIT :limit", params).stream()
        .map(ClotureCaisse::depuis).toList();
  }

  /** Insère la clôture ; lève DuplicateKeyException si la journée est déjà clôturée. */
  public void inserer(NouvelleCloture c) {
    db.update("""
        INSERT INTO "CashClosure" ("id", "jour", "agentId", "montantAttendu", "montantCompte", "ecart", "nombre", "observations", "cloturePar")
        VALUES (:id, CAST(:jour AS date), :agentId, :attendu, :compte, :ecart, :nombre, :observations, :par)
        """, Db.params("id", c.id(), "jour", c.jour().toString(), "agentId", c.agentId(), "attendu", c.attendu(), "compte", c.compte(),
        "ecart", c.ecart(), "nombre", c.nombre(), "observations", c.observations(), "par", c.par()));
  }

  /** Clôture verrouillée jusqu'à la fin de la transaction (FOR UPDATE). */
  public Optional<ClotureCaisse> verrouiller(String id) {
    return Optional.ofNullable(ClotureCaisse.depuis(db.one("SELECT * FROM \"CashClosure\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id))));
  }

  public void valider(String id, String par) {
    db.update("UPDATE \"CashClosure\" SET \"statut\" = 'VALIDEE', \"validePar\" = :par, \"valideLe\" = CURRENT_TIMESTAMP, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("id", id, "par", par));
  }

  public void supprimer(String id) {
    db.update("DELETE FROM \"CashClosure\" WHERE \"id\" = :id", Db.params("id", id));
  }
}

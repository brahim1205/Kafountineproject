package sn.kafountine.gestionmunicipale.modules.parametres;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux paramètres : tarifs officiels, pénalités et anciennes tables de paramètres. */
@Repository
public class ParametresRepository {
  private static final String SELECT_TARIFF = """
      SELECT i."id", c."id" AS "categoryId", c."nom" AS "categorie", i."nom", i."tarif" AS "montant", i."unite",
             c."description" AS "description", i."isActive" AS "actif", i."createdAt", i."updatedAt"
      FROM "MunicipalTariffItem" i
      INNER JOIN "MunicipalTariffCategory" c ON c."id" = i."categoryId"
      """;

  /** Tarif officiel tel que lu en base, avec le nom et la description de sa catégorie. */
  public record TarifOfficiel(String id, String categoryId, String categorie, String nom, double montant, String unite, String description,
      Boolean actif) {
    static TarifOfficiel depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new TarifOfficiel(Db.str(r, "id"), Db.str(r, "categoryId"), Db.str(r, "categorie"), Db.str(r, "nom"), Db.num(r, "montant"),
          Db.str(r, "unite"), Db.str(r, "description"), r.get("actif") instanceof Boolean b ? b : null);
    }
  }

  /** Pénalité du barème. */
  public record PenaliteBareme(String id, String type, String description, double montant, String delai, Boolean actif) {
    static PenaliteBareme depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new PenaliteBareme(Db.str(r, "id"), Db.str(r, "type"), Db.str(r, "description"), Db.num(r, "montant"), Db.str(r, "delai"),
          r.get("actif") instanceof Boolean b ? b : null);
    }
  }

  public record Tarif(String categoryId, String nom, double montant, String unite, boolean actif) {}

  public record Penalite(String type, String description, double montant, String delai, boolean actif) {}

  private final Db db;

  public ParametresRepository(Db db) {
    this.db = db;
  }

  // --- Tarifs ------------------------------------------------------------------------------------

  public List<TarifOfficiel> tarifs() {
    return db.list(SELECT_TARIFF + " ORDER BY c.\"sortOrder\" ASC, i.\"sortOrder\" ASC, i.\"nom\" ASC").stream().map(TarifOfficiel::depuis).toList();
  }

  public TarifOfficiel tarif(String id) {
    return TarifOfficiel.depuis(db.one(SELECT_TARIFF + " WHERE i.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  /** Id de la catégorie de ce nom (sans tenir compte de la casse), null si elle n'existe pas. */
  public String idCategorieParNom(String nom) {
    Map<String, Object> row = db.one("SELECT \"id\", \"nom\" FROM \"MunicipalTariffCategory\" WHERE LOWER(\"nom\") = LOWER(:nom) LIMIT 1", Db.params("nom", nom));
    return row == null ? null : Db.str(row, "id");
  }

  public boolean categorieExiste(String id) {
    return db.one("SELECT \"id\", \"nom\" FROM \"MunicipalTariffCategory\" WHERE \"id\" = :id LIMIT 1", Db.params("id", id)) != null;
  }

  /** Nouvelle catégorie active, placée après les autres. */
  public void insererCategorie(String id, String nom) {
    Map<String, Object> max = db.one("SELECT MAX(\"sortOrder\")::int AS \"max\" FROM \"MunicipalTariffCategory\"", Db.params());
    db.update("INSERT INTO \"MunicipalTariffCategory\" (\"id\", \"nom\", \"sortOrder\", \"isActive\", \"createdAt\", \"updatedAt\")"
        + " VALUES (:id, :nom, :sortOrder, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", Db.params("id", id, "nom", nom, "sortOrder", suivant(max)));
  }

  private static int suivant(Map<String, Object> max) {
    return (max == null || max.get("max") == null ? -1 : (int) Db.num(max, "max")) + 1;
  }

  public void changerDescriptionCategorie(String id, Object description) {
    db.update("UPDATE \"MunicipalTariffCategory\" SET \"description\" = :description, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("description", description, "id", id));
  }

  /** Nouveau tarif, placé après les autres tarifs de sa catégorie. */
  public void insererTarif(String id, Tarif t) {
    Map<String, Object> max = db.one("SELECT MAX(\"sortOrder\")::int AS \"max\" FROM \"MunicipalTariffItem\" WHERE \"categoryId\" = :id", Db.params("id", t.categoryId()));
    db.update("""
        INSERT INTO "MunicipalTariffItem" ("id", "categoryId", "nom", "tarif", "unite", "calcul", "legalSource", "effectiveDate", "sortOrder", "isActive", "createdAt", "updatedAt")
        VALUES (:id, :categoryId, :nom, :montant, :unite, NULL, NULL, NULL, :sortOrder, :actif, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """, Db.params("id", id, "categoryId", t.categoryId(), "nom", t.nom(), "montant", t.montant(), "unite", t.unite(), "sortOrder", suivant(max), "actif", t.actif()));
  }

  public void modifierTarif(String id, Tarif t) {
    db.update("""
        UPDATE "MunicipalTariffItem" SET "categoryId" = :categoryId, "nom" = :nom, "tarif" = :montant, "unite" = :unite, "isActive" = :actif,
          "updatedAt" = CURRENT_TIMESTAMP WHERE "id" = :id
        """, Db.params("id", id, "categoryId", t.categoryId(), "nom", t.nom(), "montant", t.montant(), "unite", t.unite(), "actif", t.actif()));
  }

  public void supprimerTarif(String id) {
    db.update("DELETE FROM \"MunicipalTariffItem\" WHERE \"id\" = :id", Db.params("id", id));
  }

  // --- Pénalités ---------------------------------------------------------------------------------

  public List<PenaliteBareme> penalites() {
    return db.list("SELECT * FROM \"AppSettingPenalty\" ORDER BY \"type\" ASC").stream().map(PenaliteBareme::depuis).toList();
  }

  public PenaliteBareme penalite(String id) {
    return PenaliteBareme.depuis(db.one("SELECT * FROM \"AppSettingPenalty\" WHERE \"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public PenaliteBareme insererPenalite(String id, Penalite p) {
    return PenaliteBareme.depuis(db.one("""
        INSERT INTO "AppSettingPenalty" ("id", "type", "description", "montant", "delai", "actif", "createdAt", "updatedAt")
        VALUES (:id, :type, :description, :montant, :delai, :actif, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING *
        """, Db.params("id", id, "type", p.type(), "description", p.description(), "montant", p.montant(), "delai", p.delai(), "actif", p.actif())));
  }

  public PenaliteBareme modifierPenalite(String id, Penalite p) {
    return PenaliteBareme.depuis(db.one("""
        UPDATE "AppSettingPenalty" SET "type" = :type, "description" = :description, "montant" = :montant, "delai" = :delai, "actif" = :actif,
          "updatedAt" = CURRENT_TIMESTAMP WHERE "id" = :id RETURNING *
        """, Db.params("id", id, "type", p.type(), "description", p.description(), "montant", p.montant(), "delai", p.delai(), "actif", p.actif())));
  }

  public void supprimerPenalite(String id) {
    db.update("DELETE FROM \"AppSettingPenalty\" WHERE \"id\" = :id", Db.params("id", id));
  }

  // --- Valeurs par défaut des anciennes tables ---------------------------------------------------

  public boolean anciensTarifsVides() {
    return db.count("SELECT COUNT(*)::bigint AS count FROM \"AppSettingTariff\"", Db.params()) == 0;
  }

  public boolean penalitesVides() {
    return db.count("SELECT COUNT(*)::bigint AS count FROM \"AppSettingPenalty\"", Db.params()) == 0;
  }

  public boolean permissionsVides() {
    return db.count("SELECT COUNT(*)::bigint AS count FROM \"AppSettingPermission\"", Db.params()) == 0;
  }

  public void insererPermission(String module, String role, boolean enabled) {
    db.update("INSERT INTO \"AppSettingPermission\" (\"id\", \"module\", \"role\", \"enabled\", \"createdAt\", \"updatedAt\")"
        + " VALUES (:id, :module, :role, :enabled, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", Db.params("id", Db.uuid(), "module", module, "role", role, "enabled", enabled));
  }

  /** Anciens tarifs par défaut : catégorie, nom, montant, unité, description. Actifs. */
  public void insererAnciensTarifs(String[][] lignes) {
    insererActifs("AppSettingTariff", "\"categorie\", \"nom\", \"montant\", \"unite\", \"description\"", lignes);
  }

  /** Pénalités par défaut : type, description, montant, délai. Actives. */
  public void insererPenalitesParDefaut(String[][] lignes) {
    insererActifs("AppSettingPenalty", "\"type\", \"description\", \"montant\", \"delai\"", lignes);
  }

  /** Les montants (3e valeur) sont numériques ; la colonne « actif » vaut true. */
  private void insererActifs(String table, String columns, String[][] rows) {
    StringBuilder sql = new StringBuilder("INSERT INTO \"" + table + "\" (\"id\", " + columns + ", \"actif\", \"createdAt\", \"updatedAt\") VALUES ");
    MapSqlParameterSource params = new MapSqlParameterSource();
    for (int r = 0; r < rows.length; r++) {
      if (r > 0) sql.append(", ");
      sql.append("(:id").append(r);
      params.addValue("id" + r, Db.uuid());
      for (int c = 0; c < rows[r].length; c++) {
        String name = "v" + r + "_" + c;
        sql.append(", :").append(name);
        params.addValue(name, c == 2 ? (Object) Integer.parseInt(rows[r][c]) : rows[r][c]);
      }
      sql.append(", true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
    }
    db.update(sql.toString(), params);
  }
}

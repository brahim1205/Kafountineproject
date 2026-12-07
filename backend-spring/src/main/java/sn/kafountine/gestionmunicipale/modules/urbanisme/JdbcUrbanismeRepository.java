package sn.kafountine.gestionmunicipale.modules.urbanisme;

import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link UrbanismeRepository}. */
@Repository
public class JdbcUrbanismeRepository implements UrbanismeRepository {
  private static final String SELECT_WITH_RELATIONS = """
      SELECT u.*, c."nom" AS "contribuableNom", c."prenom" AS "contribuablePrenom", c."nin" AS "contribuableNin",
             c."telephone" AS "contribuableTelephone", c."adresse" AS "contribuableAdresse", a."nom" AS "agentNom", a."prenom" AS "agentPrenom"
      FROM "UrbanismeCase" u
      INNER JOIN "Contribuable" c ON c."id" = u."contribuableId"
      LEFT JOIN "User" a ON a."id" = u."agentId"
      """;

  private static final String FILTER = " WHERE u.\"year\" = :year AND (CAST(:statut AS text) IS NULL OR u.\"statut\" = :statut)"
      + " AND (CAST(:type AS text) IS NULL OR u.\"type\" = :type)";

  private final Db db;

  public JdbcUrbanismeRepository(Db db) {
    this.db = db;
  }

  private static MapSqlParameterSource filtre(int year, String statut) {
    return Db.params("year", year, "statut", statut == null || statut.isEmpty() ? null : statut, "type", null);
  }

  @Override
  public List<DossierUrbanisme> page(int year, String statut, int limit, long offset) {
    MapSqlParameterSource params = filtre(year, statut).addValue("offset", offset).addValue("limit", limit);
    return db.list(SELECT_WITH_RELATIONS + FILTER + " ORDER BY u.\"createdAt\" DESC, u.\"id\" DESC OFFSET :offset LIMIT :limit", params).stream()
        .map(DossierUrbanisme::depuis).toList();
  }

  @Override
  public long compter(int year, String statut) {
    return db.count("SELECT COUNT(*)::int AS \"total\" FROM \"UrbanismeCase\" u" + FILTER, filtre(year, statut));
  }

  @Override
  public DossierUrbanisme parId(String id) {
    return DossierUrbanisme.depuis(db.one(SELECT_WITH_RELATIONS + " WHERE u.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  @Override
  public DossierUrbanisme inserer(String id, String numero, Object contribuableId, String agentId, int year, Dossier d) {
    return DossierUrbanisme.depuis(db.one("""
        INSERT INTO "UrbanismeCase" ("id", "numero", "contribuableId", "agentId", "type", "description", "surface", "localisation", "nature", "montant", "statut", "year", "modePaiement", "encaisseLe", "encaissePar", "createdAt", "updatedAt")
        VALUES (:id, :numero, :contribuableId, :agentId, :type, :description, :surface, :localisation, :nature, :montant, :statut, :year, :mode, :encaisseLe, :encaissePar, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params("id", id, "numero", numero, "contribuableId", contribuableId, "agentId", agentId, "type", d.type(),
        "description", d.description(), "surface", d.surface(), "localisation", d.localisation(), "nature", d.nature(), "montant", d.montant(),
        "statut", d.statut(), "year", year, "mode", d.modePaiement(), "encaisseLe", d.encaisseLe(), "encaissePar", d.encaissePar())));
  }

  @Override
  public DossierUrbanisme modifier(String id, Object numero, Dossier d) {
    return DossierUrbanisme.depuis(db.one("""
        UPDATE "UrbanismeCase" SET "numero" = :numero, "type" = :type, "description" = :description, "surface" = :surface,
          "localisation" = :localisation, "nature" = :nature, "montant" = :montant, "statut" = :statut, "encaisseLe" = :encaisseLe, "encaissePar" = :encaissePar,
          "modePaiement" = COALESCE(:mode, "modePaiement"), "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *
        """, Db.params("id", id, "numero", numero, "type", d.type(), "description", d.description(), "surface", d.surface(),
        "localisation", d.localisation(), "nature", d.nature(), "montant", d.montant(), "statut", d.statut(), "encaisseLe", d.encaisseLe(),
        "encaissePar", d.encaissePar(), "mode", d.modePaiement())));
  }

  @Override
  public void supprimer(String id) {
    db.update("DELETE FROM \"UrbanismeCase\" WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public List<Resume> pourStatistiques(int year) {
    return db.list("SELECT \"type\", \"montant\", \"statut\", \"createdAt\", \"encaisseLe\" FROM \"UrbanismeCase\" WHERE \"year\" = :year",
        Db.params("year", year)).stream()
        .map(r -> new Resume(Db.str(r, "type"), Db.num(r, "montant"), Db.str(r, "statut"), Db.date(r, "createdAt"), Db.date(r, "encaisseLe"))).toList();
  }
}

package sn.kafountine.gestionmunicipale.modules.incidents;

import sn.kafountine.gestionmunicipale.shared.persistence.Sql;
import sn.kafountine.gestionmunicipale.shared.text.Texte;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link IncidentRepository}. */
@Repository
public class JdbcIncidentRepository implements IncidentRepository {
  private static final String FILTRE = """
       WHERE (CAST(:statut AS text) IS NULL OR "statut" = :statut)
        AND (CAST(:source AS text) IS NULL OR "source" = :source)
        AND (CAST(:search AS text) IS NULL OR ("lieu" || ' ' || "message" || ' ' || COALESCE("userName", '')) ILIKE :search ESCAPE '\\')
      """;

  private final Db db;

  public JdbcIncidentRepository(Db db) {
    this.db = db;
  }

  @Override
  public String nomUtilisateur(String userId) {
    Map<String, Object> user = db.one("SELECT \"nom\", \"prenom\" FROM \"User\" WHERE \"id\" = :id", Db.params("id", userId));
    return user == null ? null : Texte.nomComplet(Db.str(user, "prenom"), Db.str(user, "nom"));
  }

  @Override
  public void enregistrer(Occurrence o) {
    db.update("""
        INSERT INTO "Incident" ("id", "signature", "source", "lieu", "message", "requestId", "userId", "userName", "role")
        VALUES (:id, :signature, :source, :lieu, :message, :requestId, :userId, :userName, :role)
        ON CONFLICT ("signature") DO UPDATE SET
          "occurrences" = "Incident"."occurrences" + 1,
          "derniereFois" = CURRENT_TIMESTAMP,
          "lieu" = EXCLUDED."lieu",
          "message" = EXCLUDED."message",
          "requestId" = EXCLUDED."requestId",
          "userId" = EXCLUDED."userId",
          "userName" = EXCLUDED."userName",
          "role" = EXCLUDED."role",
          "statut" = CASE WHEN "Incident"."statut" = 'traite' THEN 'nouveau' ELSE "Incident"."statut" END
        """, Db.params("id", o.id(), "signature", o.signature(), "source", o.source(), "lieu", o.lieu(), "message", o.message(),
        "requestId", o.requestId(), "userId", o.userId(), "userName", o.userName(), "role", o.role()));
  }

  private static MapSqlParameterSource filtre(String statut, String source, String search) {
    return Db.params("statut", statut, "source", source,
        "search", search == null ? null : Sql.contient(search));
  }

  @Override
  public List<Incident> page(String statut, String source, String search, int limit, long offset) {
    MapSqlParameterSource params = filtre(statut, source, search).addValue("offset", offset).addValue("limit", limit);
    return db.list("SELECT * FROM \"Incident\"" + FILTRE
        + " ORDER BY CASE \"statut\" WHEN 'nouveau' THEN 0 WHEN 'en_cours' THEN 1 ELSE 2 END, \"derniereFois\" DESC, \"id\" OFFSET :offset LIMIT :limit", params).stream()
        .map(Incident::depuis).toList();
  }

  @Override
  public long compter(String statut, String source, String search) {
    return db.count("SELECT COUNT(*) FROM \"Incident\"" + FILTRE, filtre(statut, source, search));
  }

  @Override
  public Compteurs compteurs() {
    Map<String, Object> c = db.one("""
        SELECT COUNT(*) FILTER (WHERE "statut" = 'nouveau')::int AS "nouveau",
               COUNT(*) FILTER (WHERE "statut" = 'en_cours')::int AS "enCours",
               COUNT(*) FILTER (WHERE "statut" = 'traite')::int AS "traite",
               COALESCE(SUM("occurrences") FILTER (WHERE "derniereFois" >= CURRENT_TIMESTAMP - INTERVAL '24 hours'), 0)::int AS "occurrences24h"
        FROM "Incident"
        """, Db.params());
    return new Compteurs((long) Db.num(c, "nouveau"), (long) Db.num(c, "enCours"), (long) Db.num(c, "traite"), (long) Db.num(c, "occurrences24h"));
  }

  @Override
  public Incident parId(String id) {
    return Incident.depuis(db.one("SELECT * FROM \"Incident\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  @Override
  public void changerStatut(String id, String statut, String note, String traitePar) {
    boolean traite = "traite".equals(statut);
    db.update("""
        UPDATE "Incident" SET "statut" = :statut, "note" = :note,
          "traitePar" = CASE WHEN :traite THEN :nom ELSE NULL END,
          "traiteLe" = CASE WHEN :traite THEN CURRENT_TIMESTAMP ELSE NULL END
        WHERE "id" = :id
        """, Db.params("id", id, "statut", statut, "note", note, "traite", traite, "nom", traitePar));
  }

  @Override
  public int purger(int jours) {
    return db.update("DELETE FROM \"Incident\" WHERE \"derniereFois\" < CURRENT_TIMESTAMP - make_interval(days => :jours)", Db.params("jours", jours));
  }
}

package sn.kafountine.gestionmunicipale.modules.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Lecture du journal d'audit ("AuditLog"). */
@Repository
public class AuditRepository {
  private static final String FILTER = """
       WHERE "year" = :year
        AND (CAST(:module AS text) IS NULL OR "module" = :module)
        AND (CAST(:status AS text) IS NULL OR "status" = :status)
        AND (CAST(:search AS text) IS NULL OR ("userName" || ' ' || "action" || ' ' || "details") ILIKE :search ESCAPE '\\')
      """;

  /** Entrée du journal d'audit. */
  public record Entree(String id, String userName, String role, String action, String module, String details, String status, String ipAddress,
      Instant timestamp) {
    static Entree depuis(Map<String, Object> r) {
      return new Entree(Db.str(r, "id"), Db.str(r, "userName"), Db.str(r, "role"), Db.str(r, "action"), Db.str(r, "module"), Db.str(r, "details"),
          Db.str(r, "status"), Db.str(r, "ipAddress"), Db.date(r, "timestamp"));
    }
  }

  public record Compteurs(long total, long success, long warning, long error) {}

  private final Db db;

  public AuditRepository(Db db) {
    this.db = db;
  }

  /** Motif ILIKE « contient », en neutralisant les jokers saisis. */
  private static String contains(String text) {
    return "%" + text.replaceAll("([\\\\%_])", "\\\\$1") + "%";
  }

  /** Filtre : module, statut et recherche à null pour « tous ». */
  private static MapSqlParameterSource filtre(int year, String module, String status, String search) {
    return Db.params("year", year, "module", module, "status", status, "search", search == null ? null : contains(search));
  }

  /** Entrées filtrées, les plus récentes d'abord. */
  public List<Entree> page(int year, String module, String status, String search, int limit, long offset) {
    MapSqlParameterSource params = filtre(year, module, status, search).addValue("offset", offset).addValue("limit", limit);
    return db.list("SELECT * FROM \"AuditLog\"" + FILTER + " ORDER BY \"timestamp\" DESC, \"id\" DESC OFFSET :offset LIMIT :limit", params).stream().map(Entree::depuis).toList();
  }

  /** Nombre d'entrées filtrées : total, success, warning, error. */
  public Compteurs compteurs(int year, String module, String status, String search) {
    Map<String, Object> c = db.one("""
        SELECT COUNT(*)::int AS "total", COUNT(*) FILTER (WHERE "status" = 'success')::int AS "success",
               COUNT(*) FILTER (WHERE "status" = 'warning')::int AS "warning", COUNT(*) FILTER (WHERE "status" = 'error')::int AS "error"
        FROM "AuditLog"
        """ + FILTER, filtre(year, module, status, search));
    return new Compteurs((long) Db.num(c, "total"), (long) Db.num(c, "success"), (long) Db.num(c, "warning"), (long) Db.num(c, "error"));
  }

  public List<Entree> annee(int year) {
    return db.list("SELECT * FROM \"AuditLog\" WHERE \"year\" = :year ORDER BY \"timestamp\" DESC, \"id\" DESC", Db.params("year", year)).stream()
        .map(Entree::depuis).toList();
  }
}

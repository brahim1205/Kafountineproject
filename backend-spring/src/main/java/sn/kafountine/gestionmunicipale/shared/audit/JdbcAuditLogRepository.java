package sn.kafountine.gestionmunicipale.shared.audit;

import java.time.Year;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link AuditLogRepository}. */
@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {
  private final Db db;

  public JdbcAuditLogRepository(Db db) {
    this.db = db;
  }

  @Override
  public Auteur compte(String userId) {
    Map<String, Object> r = db.one("SELECT \"id\", \"nom\", \"prenom\", \"role\" FROM \"User\" WHERE \"id\" = :id", Db.params("id", userId));
    return r == null ? null : new Auteur(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "role"));
  }

  @Override
  public void ecrire(Entree e) {
    db.update("""
        INSERT INTO "AuditLog" ("id", "userId", "userName", "role", "action", "module", "details", "status", "ipAddress", "year", "timestamp")
        VALUES (:id, :userId, :userName, :role, :action, :module, :details, :status, :ip, :year, CURRENT_TIMESTAMP)
        """, Db.params("id", Db.uuid(), "userId", e.userId(), "userName", e.userName(), "role", e.role(), "action", e.action(), "module", e.module(),
        "details", e.details(), "status", e.status(), "ip", e.ip(), "year", Year.now().getValue()));
  }
}

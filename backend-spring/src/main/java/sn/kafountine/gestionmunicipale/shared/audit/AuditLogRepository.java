package sn.kafountine.gestionmunicipale.shared.audit;

import java.time.Year;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Écriture du journal d'audit ("AuditLog") et identité des comptes qui y figurent. */
@Repository
public class AuditLogRepository {
  public record Entree(String userId, String userName, String role, String action, String module, String details, String status, String ip) {}

  private final Db db;

  public AuditLogRepository(Db db) {
    this.db = db;
  }

  /** Compte (id, nom, prénom, rôle), null s'il n'existe pas. */
  public Map<String, Object> compte(String userId) {
    return db.one("SELECT \"id\", \"nom\", \"prenom\", \"role\" FROM \"User\" WHERE \"id\" = :id", Db.params("id", userId));
  }

  /** Ajoute l'entrée dans la transaction en cours, horodatée par la base. */
  public void ecrire(Entree e) {
    db.update("""
        INSERT INTO "AuditLog" ("id", "userId", "userName", "role", "action", "module", "details", "status", "ipAddress", "year", "timestamp")
        VALUES (:id, :userId, :userName, :role, :action, :module, :details, :status, :ip, :year, CURRENT_TIMESTAMP)
        """, Db.params("id", Db.uuid(), "userId", e.userId(), "userName", e.userName(), "role", e.role(), "action", e.action(), "module", e.module(),
        "details", e.details(), "status", e.status(), "ip", e.ip(), "year", Year.now().getValue()));
  }
}

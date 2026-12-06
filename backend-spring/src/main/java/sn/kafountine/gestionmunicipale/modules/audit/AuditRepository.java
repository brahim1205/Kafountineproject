package sn.kafountine.gestionmunicipale.modules.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Lecture du journal d'audit ("AuditLog"). */
public interface AuditRepository {
  /** Entrée du journal d'audit. */
  record Entree(String id, String userName, String role, String action, String module, String details, String status, String ipAddress,
      Instant timestamp) {
    static Entree depuis(Map<String, Object> r) {
      return new Entree(Db.str(r, "id"), Db.str(r, "userName"), Db.str(r, "role"), Db.str(r, "action"), Db.str(r, "module"), Db.str(r, "details"),
          Db.str(r, "status"), Db.str(r, "ipAddress"), Db.date(r, "timestamp"));
    }
  }

  record Compteurs(long total, long success, long warning, long error) {}

  /** Entrées filtrées, les plus récentes d'abord. */
  List<Entree> page(int year, String module, String status, String search, int limit, long offset);

  /** Nombre d'entrées filtrées : total, success, warning, error. */
  Compteurs compteurs(int year, String module, String status, String search);

  List<Entree> annee(int year);
}

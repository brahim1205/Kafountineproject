package sn.kafountine.gestionmunicipale.modules.audit;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API du journal d'audit : DTO typés. */
public final class AuditVues {
  /** toLocaleDateString / toLocaleTimeString('fr-FR') sur l'heure du serveur. */
  static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());
  static final DateTimeFormatter TIME_FR = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

  private AuditVues() {}

  public record Entree(Object id, String date, String time, String timestamp, Object user, Object role, Object action, Object module, Object details,
      Object ipAddress, Object status) {}

  public record Statistiques(long total, long success, long warning, long error) {}

  public record Pagination(int page, int limit, long total, long totalPages) {}

  public record Journal(List<Entree> logs, Statistiques stats, Pagination pagination) {}

  public static Entree entree(Map<String, Object> row) {
    Instant at = Db.date(row, "timestamp");
    return new Entree(row.get("id"), DATE_FR.format(at), TIME_FR.format(at), JacksonConfig.iso(at), row.get("userName"), row.get("role"),
        row.get("action"), row.get("module"), row.get("details"), row.get("ipAddress"), row.get("status"));
  }
}

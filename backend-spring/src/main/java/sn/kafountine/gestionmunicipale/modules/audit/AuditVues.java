package sn.kafountine.gestionmunicipale.modules.audit;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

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

  public static Entree entree(AuditRepository.Entree e) {
    Instant at = e.timestamp();
    return new Entree(e.id(), DATE_FR.format(at), TIME_FR.format(at), JacksonConfig.iso(at), e.userName(), e.role(), e.action(), e.module(), e.details(),
        e.ipAddress(), e.status());
  }
}

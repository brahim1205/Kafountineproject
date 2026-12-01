package sn.kafountine.gestionmunicipale.modules.incidents;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API des incidents : DTO typés. */
public final class IncidentVues {
  private IncidentVues() {}

  public record Incident(Object id, Object source, Object lieu, Object message, Object requestId, Object userName, Object role, Object statut,
      Object note, Object traitePar, long occurrences, String premiereFois, String derniereFois, String traiteLe) {}

  public record Statistiques(long nouveau, long enCours, long traite, long occurrences24h) {}

  public record Pagination(int page, int limit, long total, long totalPages) {}

  public record Liste(List<Incident> incidents, Statistiques stats, Pagination pagination) {}

  public static Incident incident(Map<String, Object> row) {
    Instant traiteLe = row.get("traiteLe") == null ? null : Db.date(row, "traiteLe");
    return new Incident(row.get("id"), row.get("source"), row.get("lieu"), row.get("message"), row.get("requestId"), row.get("userName"),
        row.get("role"), row.get("statut"), row.get("note"), row.get("traitePar"), (long) Db.num(row, "occurrences"),
        JacksonConfig.iso(Db.date(row, "premiereFois")), JacksonConfig.iso(Db.date(row, "derniereFois")),
        traiteLe == null ? null : JacksonConfig.iso(traiteLe));
  }
}

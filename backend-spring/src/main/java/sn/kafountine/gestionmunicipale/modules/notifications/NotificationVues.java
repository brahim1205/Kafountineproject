package sn.kafountine.gestionmunicipale.modules.notifications;

import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API des notifications et des années : DTO typés. */
public final class NotificationVues {
  private NotificationVues() {}

  public record Notification(Object id, Object userId, Object type, Object titre, Object message, Double montant, Object contribuable, Object agent,
      Object lu, String timestamp) {}

  public record Annee(int annee, boolean estActive) {}

  /** Notification ; celles adressées à tous portent l'utilisateur « system ». */
  public static Notification notification(Map<String, Object> row) {
    return new Notification(row.get("id"), row.get("userId") == null || row.get("userId").toString().isEmpty() ? "system" : row.get("userId"),
        row.get("type"), row.get("titre"), row.get("message"), row.get("montant") == null ? null : Db.num(row, "montant"), row.get("contribuable"),
        row.get("agent"), row.get("lu"), JacksonConfig.iso(Db.date(row, "createdAt")));
  }
}

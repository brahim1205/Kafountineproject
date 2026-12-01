package sn.kafountine.gestionmunicipale.modules.notifications;

import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Notifications et années ; SQL dans {@link NotificationRepository}. */
@Service
public class NotificationService {
  private final NotificationRepository notifications;
  private final AuditTrail auditTrail;

  public NotificationService(NotificationRepository notifications, AuditTrail auditTrail) {
    this.notifications = notifications;
    this.auditTrail = auditTrail;
  }

  /** Trois notifications de départ pour une année qui n'en a aucune. */
  void ensureSeed(int year) {
    if (notifications.compter(year) > 0) return;
    notifications.insererDepart(year, Instant.now(), "L’année " + year + " est disponible pour la saisie et la consultation.");
  }

  public List<Map<String, Object>> list(Object year, Object limit, String userId) {
    // Paramètres non validés côté Node : une valeur non numérique échoue en base.
    ensureSeedLoose(year);
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : notifications.visibles(year, limit, userId)) {
      result.add(view(row));
    }
    return result;
  }

  private void ensureSeedLoose(Object year) {
    if (year instanceof Integer y) {
      ensureSeed(y);
    } else {
      throw new IllegalArgumentException("Année invalide : " + year);
    }
  }

  @Transactional
  public void markRead(String id, String userId) {
    if (notifications.marquerLue(id, userId) == 0) throw AppException.notFound("Notification introuvable.");
  }

  public void markAllRead(int year, String userId) {
    notifications.marquerToutesLues(year, userId);
  }

  public List<Map<String, Object>> listYears() {
    List<Integer> years = notifications.annees();
    int current = Year.now().getValue();
    if (years.isEmpty()) years.add(current);
    List<Map<String, Object>> result = new ArrayList<>();
    for (int year : years) result.add(Api.map("annee", year, "estActive", year == current));
    return result;
  }

  public Map<String, Object> currentYear() {
    return Api.map("annee", Year.now().getValue(), "estActive", true);
  }

  @Transactional
  public Map<String, Object> openCurrentYear(Actor actor) {
    int current = Year.now().getValue();
    ensureSeed(current);
    auditTrail.record(actor, "Disponibilisation année", "Paramètres", "Année " + current + " rendue disponible dans l’application");
    return Api.map("annee", current, "estActive", true);
  }

  private static Map<String, Object> view(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("userId", row.get("userId") == null || row.get("userId").toString().isEmpty() ? "system" : row.get("userId"));
    view.put("type", row.get("type"));
    view.put("titre", row.get("titre"));
    view.put("message", row.get("message"));
    view.put("montant", row.get("montant") == null ? null : Db.num(row, "montant"));
    view.put("contribuable", row.get("contribuable"));
    view.put("agent", row.get("agent"));
    view.put("lu", row.get("lu"));
    view.put("timestamp", JacksonConfig.iso(Db.date(row, "createdAt")));
    return view;
  }
}

package sn.kafountine.gestionmunicipale.modules.notifications;

import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Notifications et années ; SQL dans {@link NotificationRepository}. */
@Service
public class NotificationService implements AlerteRoles {
  private final NotificationRepository notifications;
  private final AuditTrail auditTrail;
  private final NotificationFlux flux;

  public NotificationService(NotificationRepository notifications, AuditTrail auditTrail, NotificationFlux flux) {
    this.notifications = notifications;
    this.auditTrail = auditTrail;
    this.flux = flux;
  }

  @Override
  public void alerter(Set<String> roles, String type, String titre, String message, Double montant, String contribuable, String agent) {
    List<String> notifies = notifications.insererPourRoles(roles, type, titre, message, montant, contribuable, agent, Year.now().getValue(), Instant.now());
    flux.signaler(notifies);
  }

  /** Trois notifications de départ pour une année qui n'en a aucune. */
  void ensureSeed(int year) {
    if (notifications.compter(year) > 0) return;
    notifications.insererDepart(year, Instant.now(), "L’année " + year + " est disponible pour la saisie et la consultation.");
  }

  public List<NotificationVues.Notification> list(int year, int limit, String userId) {
    ensureSeed(year);
    List<NotificationVues.Notification> result = new ArrayList<>();
    for (NotificationRepository.Notification row : notifications.visibles(year, limit, userId)) {
      result.add(NotificationVues.notification(row));
    }
    return result;
  }


  @Transactional
  public void markRead(String id, String userId) {
    if (notifications.marquerLue(id, userId) == 0) throw AppException.notFound("Notification introuvable.");
  }

  public void markAllRead(int year, String userId) {
    notifications.marquerToutesLues(year, userId);
  }

  public List<NotificationVues.Annee> listYears() {
    List<Integer> years = notifications.annees();
    int current = Year.now().getValue();
    if (years.isEmpty()) years.add(current);
    List<NotificationVues.Annee> result = new ArrayList<>();
    for (int year : years) result.add(new NotificationVues.Annee(year, year == current));
    return result;
  }

  public NotificationVues.Annee currentYear() {
    return new NotificationVues.Annee(Year.now().getValue(), true);
  }

  @Transactional
  public NotificationVues.Annee openCurrentYear(Actor actor) {
    int current = Year.now().getValue();
    ensureSeed(current);
    auditTrail.record(actor, "Disponibilisation année", "Paramètres", "Année " + current + " rendue disponible dans l’application");
    return new NotificationVues.Annee(current, true);
  }
}

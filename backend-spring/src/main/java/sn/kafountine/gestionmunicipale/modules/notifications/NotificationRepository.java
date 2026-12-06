package sn.kafountine.gestionmunicipale.modules.notifications;

import java.time.Instant;
import java.util.List;

/** Accès SQL aux notifications ("AppNotification") et aux années présentes en base. */
public interface NotificationRepository {
  /** Notification lue en base ; sans destinataire, elle s'adresse à tous. */
  record Notification(String id, String userId, String type, String titre, String message, Double montant, String contribuable, String agent,
      Boolean lu, Instant createdAt) {}

  long compter(int year);

  /** Les trois notifications de départ d'une année. */
  void insererDepart(int year, Instant now, String messageAnnee);

  /** Notifications de l'année visibles par l'utilisateur (les siennes et celles de tous), plus récentes d'abord. */
  List<Notification> visibles(Object year, Object limit, String userId);

  /** Nombre de notifications marquées lues (0 si elle n'existe pas ou n'est pas visible). */
  int marquerLue(String id, String userId);

  void marquerToutesLues(int year, String userId);

  /** Années présentes dans les données, de la plus récente à la plus ancienne. */
  List<Integer> annees();
}

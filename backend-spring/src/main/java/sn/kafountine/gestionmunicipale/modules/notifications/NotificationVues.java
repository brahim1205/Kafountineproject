package sn.kafountine.gestionmunicipale.modules.notifications;

import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API des notifications et des années : DTO typés. */
public final class NotificationVues {
  private NotificationVues() {}

  public record Notification(String id, String userId, String type, String titre, String message, Double montant, String contribuable, String agent,
      Boolean lu, String timestamp) {}

  public record Annee(int annee, boolean estActive) {}

  /** Notification ; celles adressées à tous portent l'utilisateur « system ». */
  public static Notification notification(NotificationRepository.Notification n) {
    return new Notification(n.id(), n.userId() == null || n.userId().isEmpty() ? "system" : n.userId(), n.type(), n.titre(), n.message(), n.montant(),
        n.contribuable(), n.agent(), n.lu(), JacksonConfig.iso(n.createdAt()));
  }
}

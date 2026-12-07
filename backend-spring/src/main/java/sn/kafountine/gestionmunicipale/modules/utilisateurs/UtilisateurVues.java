package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import java.time.Instant;

/** Réponses de l'API des comptes : jamais le mot de passe. */
public final class UtilisateurVues {
  private UtilisateurVues() {}

  public record Compte(String id, String email, String nom, String prenom, String role, String telephone, boolean isActive, Instant lastLogin,
      Instant createdAt) {}

  public static Compte compte(sn.kafountine.gestionmunicipale.shared.domain.Compte user) {
    return new Compte(user.id(), user.email(), user.nom(), user.prenom(), user.role(), user.telephone(), user.isActive(), null, user.createdAt());
  }
}

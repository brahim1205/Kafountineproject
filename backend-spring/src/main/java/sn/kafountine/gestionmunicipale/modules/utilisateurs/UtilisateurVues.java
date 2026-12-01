package sn.kafountine.gestionmunicipale.modules.utilisateurs;


/** Réponses de l'API des comptes : jamais le mot de passe. */
public final class UtilisateurVues {
  private UtilisateurVues() {}

  public record Compte(Object id, Object email, Object nom, Object prenom, Object role, Object telephone, Object isActive, Object lastLogin,
      Object createdAt) {}

  public static Compte compte(sn.kafountine.gestionmunicipale.shared.domain.Compte user) {
    return new Compte(user.id(), user.email(), user.nom(), user.prenom(), user.role(), user.telephone(), user.isActive(), null, user.createdAt());
  }
}

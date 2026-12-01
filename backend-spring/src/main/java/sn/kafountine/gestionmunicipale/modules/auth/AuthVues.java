package sn.kafountine.gestionmunicipale.modules.auth;


/** Compte connecté, tel que l'interface le reçoit : jamais le mot de passe. */
public final class AuthVues {
  private AuthVues() {}

  public record Utilisateur(Object id, Object email, Object nom, Object prenom, Object role) {}

  public static Utilisateur utilisateur(sn.kafountine.gestionmunicipale.shared.domain.Compte user) {
    return new Utilisateur(user.id(), user.email(), user.nom(), user.prenom(), user.role());
  }
}

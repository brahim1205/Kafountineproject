package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import java.util.Map;

/** Réponses de l'API des comptes : jamais le mot de passe. */
public final class UtilisateurVues {
  private UtilisateurVues() {}

  public record Compte(Object id, Object email, Object nom, Object prenom, Object role, Object telephone, Object isActive, Object lastLogin,
      Object createdAt) {}

  public static Compte compte(Map<String, Object> user) {
    return new Compte(user.get("id"), user.get("email"), user.get("nom"), user.get("prenom"), user.get("role"), user.get("telephone"),
        user.get("isActive"), null, user.get("createdAt"));
  }
}

package sn.kafountine.gestionmunicipale.modules.auth;

import java.util.Map;

/** Compte connecté, tel que l'interface le reçoit : jamais le mot de passe. */
public final class AuthVues {
  private AuthVues() {}

  public record Utilisateur(Object id, Object email, Object nom, Object prenom, Object role) {}

  public static Utilisateur utilisateur(Map<String, Object> user) {
    return new Utilisateur(user.get("id"), user.get("email"), user.get("nom"), user.get("prenom"), user.get("role"));
  }
}

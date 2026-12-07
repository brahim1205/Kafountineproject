package sn.kafountine.gestionmunicipale.modules.auth;

/** Déconnexion de toutes les sessions d'un compte (changement de rôle, de mot de passe, désactivation). */
public interface RevocationSessions {
  /** Invalide toutes les sessions ouvertes du compte ; renvoie la nouvelle génération. */
  long revokeAll(String userId);
}

package sn.kafountine.gestionmunicipale.shared.security;

import java.util.Map;

/**
 * Contrôle, à chaque requête, qu'un jeton d'accès valide n'appartient pas à une session révoquée
 * (déconnexion, ou génération de jetons dépassée). Implémentation dans le module auth.
 */
public interface SessionsRevoquees {
  boolean estRevoquee(Map<String, Object> accessPayload);
}

package sn.kafountine.gestionmunicipale.modules.auth;

import java.time.Instant;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.domain.Compte;

/** Comptes pour l'authentification ("User") et alertes de réinitialisation adressées aux administrateurs. */
public interface AuthRepository {
  Compte parEmail(String email);

  Compte parId(String id);

  void changerMotDePasse(String id, String hash);

  /** Identifiants des administrateurs et super administrateurs actifs. */
  List<String> administrateursActifs();

  /** Notification « Réinitialisation mot de passe » pour un administrateur. */
  void alerterReinitialisation(String adminId, String message, String agent, Instant now);
}

package sn.kafountine.gestionmunicipale.modules.utilisateurs;

import java.time.Instant;
import java.util.List;
import sn.kafountine.gestionmunicipale.shared.domain.Compte;

/** Accès SQL aux comptes ("User"). Le mot de passe n'y circule que sous forme de hachage. */
public interface UtilisateurRepository {
  /** Valeurs d'un compte à écrire. */
  record Fiche(String email, String nom, String prenom, String role, String telephone, boolean isActive) {}

  Compte parId(String id);

  Compte parEmail(String email);

  /** Comptes dont l'email, le nom, le prénom ou le téléphone contient le terme (tous si vide). */
  List<Compte> rechercher(String terme);

  /** Nouveau compte actif. */
  void inserer(String id, Fiche c, String motDePasseHache, Instant now);

  /** Met à jour le compte ; le mot de passe n'est changé que si un hachage est fourni. */
  void modifier(String id, Fiche c, String motDePasseHache);

  long nombreDeTickets(String agentId);

  void desactiver(String id);

  void supprimer(String id);
}

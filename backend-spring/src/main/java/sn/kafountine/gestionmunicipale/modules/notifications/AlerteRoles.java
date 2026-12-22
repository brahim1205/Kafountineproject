package sn.kafountine.gestionmunicipale.modules.notifications;

import java.util.Set;

/** Prévenir sur-le-champ les comptes actifs de certains rôles (cloche et flux en temps réel). */
public interface AlerteRoles {
  void alerter(Set<String> roles, String type, String titre, String message, Double montant, String contribuable, String agent);
}

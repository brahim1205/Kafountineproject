package sn.kafountine.gestionmunicipale.shared.errors;

/**
 * Où la gestion des erreurs consigne un incident (erreur serveur ou erreur remontée par le navigateur).
 * La couche partagée ne dépend ainsi d'aucun module ; implémentation dans le module incidents.
 */
public interface JournalIncidents {
  void enregistrer(String source, String lieu, String message, String requestId, String userId, String role);
}

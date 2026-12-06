package sn.kafountine.gestionmunicipale.shared.web;


/** Clés d'idempotence ("IdempotencyKey") : une requête POST rejouée reçoit la réponse de la première. */
public interface IdempotencyRepository {
  /** Réserve la clé ; faux si elle existait déjà (requête déjà reçue). */
  boolean reserver(String key);

  /** Oublie les clés de plus de deux jours. */
  void purger();

  void memoriserReponse(String key, int status, String contentType, String body);

  void liberer(String key);

  /** Réponse mémorisée ; status vaut 0 tant que la première requête n'a pas répondu. */
  record Reponse(int status, String contentType, String body) {}

  /** Réponse mémorisée, null si la clé n'existe plus. */
  Reponse reponse(String key);
}

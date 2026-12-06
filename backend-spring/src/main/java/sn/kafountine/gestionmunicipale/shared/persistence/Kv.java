package sn.kafountine.gestionmunicipale.shared.persistence;

/** Stockage clé-valeur (sessions, compteurs de limitation, codes OTP). Implémentation : {@link KvRedisOuMemoire}, Redis ou repli en mémoire. */
public interface Kv {
  boolean usesRedis();

  boolean ping();

  String get(String key);

  void set(String key, String value, long ttlSeconds);

  void delete(String key);

  /** INCR + expiration posée au premier incrément (fenêtre fixe), comme rateLimit côté Node. */
  long incrementInWindow(String key, long windowMs);

  /** Temps restant en millisecondes (≤ 0 si la clé n'expire pas ou n'existe pas). */
  long ttlMs(String key);
}

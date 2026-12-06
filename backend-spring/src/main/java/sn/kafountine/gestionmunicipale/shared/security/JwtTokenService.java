package sn.kafountine.gestionmunicipale.shared.security;

import java.util.Map;

/** Émission et vérification des jetons d'accès et de rafraîchissement. Implémentation : {@link JwtHs256}. */
public interface JwtTokenService {
  String signAccessToken(String userId, String sessionId, String role, long generation);

  String signRefreshToken(String userId, String sessionId, long generation);

  long refreshTtlSeconds();

  Map<String, Object> verifyAccessToken(String token);

  Map<String, Object> verifyRefreshToken(String token);
}

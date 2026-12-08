package sn.kafountine.gestionmunicipale.shared.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.KeyLengthException;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import sn.kafountine.gestionmunicipale.shared.config.Env;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/**
 * Jetons JWT HS256 signés et vérifiés par Nimbus JOSE (la bibliothèque de Spring Security). Le format est
 * resté celui d'origine (champs userId, sessionId, role, type, gen, iat, exp) : les sessions ouvertes restent
 * valides. Un jeton n'est accepté que signé en HS256 par la bonne clé, non expiré et du type attendu.
 */
@Component
public class JwtHs256 implements JwtTokenService {
  private static final JWSHeader HEADER = new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build();
  private final Cle acces;
  private final Cle refresh;
  private final long accessTtlSeconds;
  private final long refreshTtlSeconds;

  /** Une clé HMAC : signature et vérification. Nimbus exige au moins 256 bits. */
  private record Cle(MACSigner signer, MACVerifier verifier) {
    static Cle depuis(String secret, String nom) {
      byte[] octets = secret.getBytes(StandardCharsets.UTF_8);
      try {
        return new Cle(new MACSigner(octets), new MACVerifier(octets));
      } catch (KeyLengthException e) {
        throw new IllegalStateException(nom + " doit contenir au moins 32 octets.", e);
      } catch (JOSEException e) {
        throw new IllegalStateException(nom + " inutilisable.", e);
      }
    }
  }

  /** Clés et durées lues dans l'environnement. */
  @Autowired
  public JwtHs256() {
    this(Env.JWT_SECRET, Env.JWT_REFRESH_SECRET,
        Env.durationSeconds(Env.JWT_EXPIRES_IN, 900), Env.durationSeconds(Env.JWT_REFRESH_EXPIRES_IN, 7L * 24 * 3600));
  }

  JwtHs256(String accessSecret, String refreshSecret, long accessTtlSeconds, long refreshTtlSeconds) {
    this.acces = Cle.depuis(accessSecret, "JWT_SECRET");
    this.refresh = Cle.depuis(refreshSecret, "JWT_REFRESH_SECRET");
    this.accessTtlSeconds = accessTtlSeconds;
    this.refreshTtlSeconds = refreshTtlSeconds;
  }

  @Override
  public String signAccessToken(String userId, String sessionId, String role, long generation) {
    Map<String, Object> claims = new LinkedHashMap<>();
    claims.put("userId", userId);
    claims.put("sessionId", sessionId);
    claims.put("role", role);
    claims.put("type", "access");
    claims.put("gen", generation);
    return sign(claims, acces, accessTtlSeconds);
  }

  @Override
  public String signRefreshToken(String userId, String sessionId, long generation) {
    Map<String, Object> claims = new LinkedHashMap<>();
    claims.put("userId", userId);
    claims.put("sessionId", sessionId);
    claims.put("type", "refresh");
    claims.put("gen", generation);
    return sign(claims, refresh, refreshTtlSeconds);
  }

  @Override
  public long refreshTtlSeconds() {
    return refreshTtlSeconds;
  }

  @Override
  public Map<String, Object> verifyAccessToken(String token) {
    return verify(token, acces, "access", "Token invalide");
  }

  @Override
  public Map<String, Object> verifyRefreshToken(String token) {
    return verify(token, refresh, "refresh", "Refresh token invalide");
  }

  private static String sign(Map<String, Object> claims, Cle cle, long ttlSeconds) {
    long now = System.currentTimeMillis() / 1000;
    JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder();
    claims.forEach(builder::claim);
    builder.issueTime(new Date(now * 1000)).expirationTime(new Date((now + ttlSeconds) * 1000));
    SignedJWT jwt = new SignedJWT(HEADER, builder.build());
    try {
      jwt.sign(cle.signer());
    } catch (JOSEException e) {
      throw new IllegalStateException("Signature du jeton impossible", e);
    }
    return jwt.serialize();
  }

  /** Les dates (iat, exp) sont rendues en secondes, comme dans le jeton. */
  private static Map<String, Object> verify(String token, Cle cle, String type, String errorMessage) {
    try {
      SignedJWT jwt = SignedJWT.parse(token);
      if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(cle.verifier())) {
        throw AppException.unauthorized(errorMessage);
      }
      JWTClaimsSet claims = jwt.getJWTClaimsSet();
      Date exp = claims.getExpirationTime();
      if (exp == null || exp.getTime() / 1000 <= System.currentTimeMillis() / 1000 || !type.equals(claims.getClaim("type"))) {
        throw AppException.unauthorized(errorMessage);
      }
      return new LinkedHashMap<>(claims.toJSONObject());
    } catch (AppException e) {
      throw e;
    } catch (ParseException | JOSEException | RuntimeException e) {
      // Jeton illisible ou forgé, quelle qu'en soit la forme : refus, jamais d'erreur 500.
      throw AppException.unauthorized(errorMessage);
    }
  }
}

package sn.kafountine.gestionmunicipale.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Un jeton n'est accepté que signé par le bon secret, non expiré, avec l'algorithme et le type attendus. */
class JwtHs256Test {
  /** Clés tirées au hasard à chaque exécution : aucune valeur fixe dans le dépôt. */
  private static final String CLE_ACCES = cle();
  private static final String CLE_REFRESH = cle();
  private final JwtHs256 jwt = new JwtHs256(CLE_ACCES, CLE_REFRESH, 900, 3600);

  private static String cle() {
    return UUID.randomUUID() + "-" + UUID.randomUUID();
  }

  private static String b64(String json) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }

  private static void refuse(Runnable verification) {
    AppException erreur = assertThrows(AppException.class, verification::run);
    assertEquals(401, erreur.status());
  }

  @Test
  void unJetonValideRendSesInformations() {
    Map<String, Object> payload = jwt.verifyAccessToken(jwt.signAccessToken("u1", "s1", "REGISSEUR", 2));
    assertEquals("u1", payload.get("userId"));
    assertEquals("REGISSEUR", payload.get("role"));
    assertEquals("access", payload.get("type"));
  }

  @Test
  void unRoleModifieDansLeJetonEstRefuse() {
    String[] parties = jwt.signAccessToken("u1", "s1", "AGENT", 1).split("\\.");
    String falsifie = new String(Base64.getUrlDecoder().decode(parties[1]), StandardCharsets.UTF_8).replace("AGENT", "SUPER_ADMIN");
    refuse(() -> jwt.verifyAccessToken(parties[0] + "." + b64(falsifie) + "." + parties[2]));
  }

  @Test
  void unJetonSigneParUnAutreSecretEstRefuse() {
    JwtHs256 autre = new JwtHs256(cle(), CLE_REFRESH, 900, 3600);
    refuse(() -> jwt.verifyAccessToken(autre.signAccessToken("u1", "s1", "SUPER_ADMIN", 1)));
  }

  @Test
  void unJetonSansSignatureAlgNoneEstRefuse() {
    String[] parties = jwt.signAccessToken("u1", "s1", "SUPER_ADMIN", 1).split("\\.");
    refuse(() -> jwt.verifyAccessToken(b64("{\"alg\":\"none\",\"typ\":\"JWT\"}") + "." + parties[1] + "."));
    refuse(() -> jwt.verifyAccessToken(b64("{\"alg\":\"none\",\"typ\":\"JWT\"}") + "." + parties[1] + "." + parties[2]));
  }

  @Test
  void unJetonExpireEstRefuse() {
    JwtHs256 expire = new JwtHs256(CLE_ACCES, CLE_REFRESH, -1, -1);
    refuse(() -> jwt.verifyAccessToken(expire.signAccessToken("u1", "s1", "AGENT", 1)));
  }

  @Test
  void unJetonDeRafraichissementNeSertPasDAcces() {
    refuse(() -> jwt.verifyAccessToken(jwt.signRefreshToken("u1", "s1", 1)));
    refuse(() -> jwt.verifyRefreshToken(jwt.signAccessToken("u1", "s1", "AGENT", 1)));
  }

  @Test
  void unJetonMalForme() {
    refuse(() -> jwt.verifyAccessToken("pas-un-jeton"));
    refuse(() -> jwt.verifyAccessToken("a.b.c"));
  }

  @Test
  void unJetonAuFormatDOrigineResteValide() {
    // Format des jetons émis avant Nimbus (en-tête et champs écrits à la main) : les sessions ouvertes survivent.
    String cle = CLE_ACCES;
    long exp = System.currentTimeMillis() / 1000 + 600;
    String entete = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
    String corps = b64("{\"userId\":\"u1\",\"sessionId\":\"s1\",\"role\":\"AGENT\",\"type\":\"access\",\"gen\":3,\"iat\":1,\"exp\":" + exp + "}");
    String jeton = entete + "." + corps + "." + hmac(entete + "." + corps, cle);
    Map<String, Object> payload = jwt.verifyAccessToken(jeton);
    assertEquals("AGENT", payload.get("role"));
    assertEquals(3L, ((Number) payload.get("gen")).longValue());
    assertEquals(exp, ((Number) payload.get("exp")).longValue());
  }

  @Test
  void uneCleTropCourteEstRefuseeAuDemarrage() {
    assertThrows(IllegalStateException.class, () -> new JwtHs256("courte", CLE_REFRESH, 900, 3600));
  }

  @Test
  void unJetonVideOuNulEstRefuseSansErreurServeur() {
    refuse(() -> jwt.verifyAccessToken(""));
    refuse(() -> jwt.verifyAccessToken(null));
    refuse(() -> jwt.verifyAccessToken("@@@.###.$$$"));
  }

  private static String hmac(String entree, String cle) {
    try {
      javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
      mac.init(new javax.crypto.spec.SecretKeySpec(cle.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(entree.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}

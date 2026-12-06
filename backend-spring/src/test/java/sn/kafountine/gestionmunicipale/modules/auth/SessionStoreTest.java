package sn.kafountine.gestionmunicipale.modules.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.shared.persistence.Kv;

/** Un jeton d'accès encore valide est refusé si sa session a été déconnectée ou révoquée. */
class SessionStoreTest {
  private Kv kv;
  private SessionStore sessions;

  @BeforeEach
  void preparer() {
    kv = mock(Kv.class);
    sessions = new SessionStore(kv);
  }

  private static Map<String, Object> jeton(long generation) {
    return Map.of("userId", "u1", "sessionId", "s1", "gen", generation);
  }

  @Test
  void unJetonDeLaGenerationCouranteEstAccepte() {
    when(kv.get("auth:generation:u1")).thenReturn("2");
    assertFalse(sessions.estRevoquee(jeton(2)));
  }

  @Test
  void unJetonDUneGenerationAnterieureEstRefuse() {
    when(kv.get("auth:generation:u1")).thenReturn("3");
    assertTrue(sessions.estRevoquee(jeton(2)));
  }

  @Test
  void uneSessionDeconnecteeEstRefusee() {
    when(kv.get("auth:logged-out:s1")).thenReturn("1");
    assertTrue(sessions.estRevoquee(jeton(0)));
  }

  @Test
  void revoquerToutAvanceLaGeneration() {
    when(kv.get("auth:generation:u1")).thenReturn("4");
    assertEquals(5L, sessions.revokeAll("u1"));
    verify(kv).set("auth:generation:u1", "5", 90L * 24 * 3600);
  }
}

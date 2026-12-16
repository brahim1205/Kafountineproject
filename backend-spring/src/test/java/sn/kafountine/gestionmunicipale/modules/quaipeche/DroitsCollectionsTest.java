package sn.kafountine.gestionmunicipale.modules.quaipeche;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import sn.kafountine.gestionmunicipale.modules.quaipeche.QuaiPecheService.Collection;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

class DroitsCollectionsTest {
  private static Actor acteur(String role) {
    return new Actor("u1", role, "127.0.0.1");
  }

  @Test
  void leRegisseurNeVoitQueLesRecettes() {
    for (Collection c : new Collection[] {Collection.camions, Collection.expeditions}) {
      assertEquals(c, QuaiPecheService.collectionPermise(acteur("REGISSEUR"), c));
    }
    for (Collection c : new Collection[] {Collection.pecheurs, Collection.embarcations, Collection.commissions}) {
      assertEquals(403, assertThrows(AppException.class, () -> QuaiPecheService.collectionPermise(acteur("REGISSEUR"), c)).status());
    }
  }

  @Test
  void leQuaiVoitTout() {
    for (Collection c : Collection.values()) assertEquals(c, QuaiPecheService.collectionPermise(acteur("QUAI_PECHE"), c));
  }
}

package sn.kafountine.gestionmunicipale.modules.transactions;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DroitsQuaiTest {
  @Test
  void leQuaiEnregistreSesDroits() {
    assertTrue(TransactionService.droitQuai("stationnement-transport", "Transport maritime - Pecheurs saisonniers"));
    assertTrue(TransactionService.droitQuai("stationnement-transport", "Transport poisson - Moto chargeant poisson"));
    assertTrue(TransactionService.droitQuai("marche", "Etals - Poissonnerie (etalage)"));
  }

  @Test
  void leQuaiNeTouchePasAuxAutresTaxesNiAuxCamions() {
    assertFalse(TransactionService.droitQuai("stationnement-transport", "Camions frigorifiques charge - 1-10 tonnes"));
    assertFalse(TransactionService.droitQuai("marche", "Etals - Petit etalage"));
    assertFalse(TransactionService.droitQuai("urbanisme", "Permis - Permis construire habitation"));
    assertFalse(TransactionService.droitQuai(null, null));
  }
}

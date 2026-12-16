package sn.kafountine.gestionmunicipale.shared.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TelephoneTest {
  @ParameterizedTest
  @ValueSource(strings = {"771234567", "77 123 45 67", "+221 77 123 45 67", "00221771234567", "33-991-00-00", "+220 765 4321", "(221) 77.123.45.67"})
  void numerosAcceptes(String numero) {
    assertTrue(Telephone.valide(numero));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "abc", "12345", "77 123 45 6O", "77+1234567", "1234567890123456", "+", "771234567 ou 78"})
  void numerosRefuses(String numero) {
    assertFalse(Telephone.valide(numero));
  }

  @ParameterizedTest
  @ValueSource(strings = {"771234567", "77 123 45 67", "+221 77 123 45 67", "00221771234567", "221771234567"})
  void lesEcrituresDUnMemeNumeroSeValent(String numero) {
    assertEquals("771234567", Telephone.cle(numero));
  }

  @Test
  void deuxPaysNeSeConfondentPas() {
    assertNotEquals(Telephone.cle("+220 7654321"), Telephone.cle("+221 777654321"));
    assertEquals(Telephone.cle("002207654321"), Telephone.cle("+220 765 43 21"));
  }

  @Test
  void unJourInexistantNEstPasUneDate() {
    assertNull(Formats.parseDate("2026-02-31"));
    assertNull(Formats.parseDate("2026-02-29"));
    assertEquals("2028-02-29T00:00:00Z", Formats.parseDate("2028-02-29").toString());
  }
}

package sn.kafountine.gestionmunicipale.shared.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

class ControlesSaisieTest {
  /** Paramètre de requête « ?champ=valeur ». */
  private static Input champ(String valeur) {
    return Input.query(Map.of("champ", new String[] {valeur}));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1765198500123", "1 765 1985 00123", "SN-2024-001", "F123456", "A01234567"})
  void piecesAcceptees(String piece) {
    assertTrue(PieceIdentite.Validateur.valide(piece));
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "AUCUNE", "123", "-----", "12345;DROP"})
  void piecesRefusees(String piece) {
    assertFalse(PieceIdentite.Validateur.valide(piece));
  }

  @Test
  void unChampFacultatifVideResteAccepte() {
    Input input = champ("");
    assertEquals("", input.str("champ").max(20).telephone().optional());
    assertTrue(PieceIdentite.Validateur.valide(""));
    assertDoesNotThrow(input::check);
  }

  @Test
  void unTelephoneInvalideEstSignale() {
    Input input = champ("abc");
    input.str("champ").trimmed(1, 20, "Téléphone requis").telephone().required();
    assertEquals(400, assertThrows(AppException.class, input::check).status());
  }

  @Test
  void laDateDeNaissanceEstPlausible() {
    LocalDate aujourdhui = LocalDate.now(java.time.ZoneOffset.UTC);
    assertDoesNotThrow(() -> Common.dateNaissance(aujourdhui.toString()));
    assertDoesNotThrow(() -> Common.dateNaissance("1985-03-15"));
    for (String date : new String[] {aujourdhui.plusDays(1).toString(), "1899-12-31", "0985-03-15", "pas une date"}) {
      assertEquals(400, assertThrows(AppException.class, () -> Common.dateNaissance(date), date).status());
    }
  }
}

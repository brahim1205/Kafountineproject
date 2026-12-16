package sn.kafountine.gestionmunicipale.shared.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

class ControlesSaisieTest {
  private static Input champ(String valeur) {
    return Input.body(JsonNodeFactory.instance.objectNode().put("champ", valeur));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1765198500123", "1 765 1985 00123", "SN-2024-001", "F123456", "A01234567"})
  void piecesAcceptees(String piece) {
    Input input = champ(piece);
    assertEquals(piece, input.str("champ").max(30).pieceIdentite().optional());
    assertDoesNotThrow(input::check);
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "AUCUNE", "123", "-----", "12345;DROP"})
  void piecesRefusees(String piece) {
    Input input = champ(piece);
    input.str("champ").max(30).pieceIdentite().optional();
    assertEquals(400, assertThrows(AppException.class, input::check).status());
  }

  @Test
  void unChampFacultatifVideResteAccepte() {
    Input input = champ("");
    assertEquals("", input.str("champ").max(20).telephone().optional());
    assertEquals("", input.str("champ").max(30).pieceIdentite().optional());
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

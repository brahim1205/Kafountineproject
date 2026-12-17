package sn.kafountine.gestionmunicipale.shared.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Écriture des nombres (sans « .0 » ni troncature) et slugs. */
class FormatsNombresSlugsTest {
  @Test
  void lesNombresSontEcritsSansZeroInutile() {
    assertEquals("100", Formats.num(100));
    assertEquals("100.5", Formats.num(100.5));
    assertEquals("-2500", Formats.num(-2500));
    assertEquals("12345678.5", Formats.num(12345678.5));
    assertEquals("0", Formats.num(0));
    assertEquals("0", Formats.num(-0.0));
    assertEquals("0.05", Formats.num(0.05));
  }

  @Test
  void unTresGrandEntierNEstPasTronque() {
    // Plus grand qu'un long (9,2 × 10^18) : l'ancienne conversion écrivait 9223372036854775807.
    assertEquals("100000000000000000000", Formats.num(1e20));
    assertEquals("9007199254740992", Formats.num(9007199254740992d));
  }

  @Test
  void unSlugEstEnMinusculesSansAccentsNiTiretsAuxBouts() {
    assertEquals("etat-civil", Formats.slugify("  État civil ! "));
    assertEquals("marche-central-2026", Formats.slugify("--Marché   central 2026--"));
    assertEquals("", Formats.slugify("---"));
    assertEquals("", Formats.slugify(null));
  }

  @Test
  void unSlugPiegeEstCalculeEnTempsLineaire() {
    String piege = "-".repeat(200_000) + "a" + "-".repeat(200_000) + "!";
    assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertEquals("a", Formats.slugify(piege)));
  }
}

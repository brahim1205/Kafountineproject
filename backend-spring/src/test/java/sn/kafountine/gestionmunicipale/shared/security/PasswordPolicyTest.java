package sn.kafountine.gestionmunicipale.shared.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Mot de passe fort : 12 caractères, majuscule, minuscule, chiffre et caractère spécial. */
class PasswordPolicyTest {
  @ParameterizedTest
  @ValueSource(strings = {"MotDePasse-2026", "Kafountine#2026", "  Espaces-Autour9  ", "Évité-mais-1aZ"})
  void unMotDePasseFortEstAccepte(String motDePasse) {
    assertTrue(PasswordPolicy.fort(motDePasse));
    assertDoesNotThrow(() -> PasswordPolicy.validateStrong(motDePasse));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Court-1a", "sansmajuscule-2026", "SANSMINUSCULE-2026", "SansChiffre-Kaf", "SansSpecial2026Kaf", "   Ab1-   "})
  void unMotDePasseFaibleEstRefuse(String motDePasse) {
    assertFalse(PasswordPolicy.fort(motDePasse));
    assertThrows(AppException.class, () -> PasswordPolicy.validateStrong(motDePasse));
  }

  @Test
  void absentEstRefuse() {
    assertFalse(PasswordPolicy.fort(null));
  }

  @Test
  void uneTresLongueSaisieEstTraiteeEnTempsLineaire() {
    String piege = "a".repeat(2_000_000);
    assertTimeoutPreemptively(Duration.ofSeconds(1), () -> assertFalse(PasswordPolicy.fort(piege)));
  }
}

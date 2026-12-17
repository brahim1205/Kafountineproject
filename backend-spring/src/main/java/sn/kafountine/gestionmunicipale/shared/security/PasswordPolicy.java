package sn.kafountine.gestionmunicipale.shared.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/** Politique de mot de passe fort et hachage bcrypt. */
public final class PasswordPolicy {
  /** Coût bcrypt 10. */
  private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(10);

  private PasswordPolicy() {}

  public static void validateStrong(String password) {
    if (!fort(password)) {
      throw AppException.validation("Le mot de passe doit contenir au moins 12 caractères, avec majuscule, minuscule, chiffre et caractère spécial.");
    }
  }

  /**
   * Au moins 12 caractères, avec une majuscule, une minuscule, un chiffre et un caractère spécial (tout ce qui n'est
   * pas une lettre ASCII ni un chiffre). Un seul passage sur le texte : pas d'expression régulière, dont le temps
   * peut exploser sur une saisie piégée (ReDoS).
   */
  static boolean fort(String password) {
    String value = password == null ? "" : password.trim();
    if (value.length() < 12) return false;
    boolean majuscule = false;
    boolean minuscule = false;
    boolean chiffre = false;
    boolean special = false;
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c >= 'A' && c <= 'Z') majuscule = true;
      else if (c >= 'a' && c <= 'z') minuscule = true;
      else if (c >= '0' && c <= '9') chiffre = true;
      else special = true;
    }
    return majuscule && minuscule && chiffre && special;
  }

  public static String hash(String password) {
    return ENCODER.encode(password);
  }

  public static boolean matches(String password, String hash) {
    if (password == null || hash == null || hash.isBlank()) return false;
    try {
      return ENCODER.matches(password, hash);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }
}

package sn.kafountine.gestionmunicipale.shared.text;

import java.util.regex.Pattern;

/**
 * Numéros de téléphone. Les numéros étrangers sont acceptés (pêcheurs et transporteurs des pays voisins) :
 * 7 à 15 chiffres, avec ou sans indicatif, écrits avec espaces, points, tirets ou parenthèses.
 */
public final class Telephone {
  private static final Pattern ECRITURE = Pattern.compile("^\\+?[0-9 .()\\-]+$");

  private Telephone() {}

  public static boolean valide(String numero) {
    if (numero == null || !ECRITURE.matcher(numero.strip()).matches()) return false;
    int chiffres = chiffres(numero).length();
    return chiffres >= 7 && chiffres <= 15;
  }

  /**
   * Forme comparable d'un numéro : « 77 123 45 67 », « 771234567 » et « +221 77 123 45 67 » désignent la même
   * ligne. Même règle que {@link sn.kafountine.gestionmunicipale.shared.persistence.Sql#cleTelephone}.
   */
  public static String cle(String numero) {
    return numero == null ? "" : chiffres(numero).replaceFirst("^00", "").replaceFirst("^221([0-9]{9})$", "$1");
  }

  private static String chiffres(String numero) {
    return numero.replaceAll("[^0-9]", "");
  }
}

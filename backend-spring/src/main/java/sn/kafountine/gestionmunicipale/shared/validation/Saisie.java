package sn.kafountine.gestionmunicipale.shared.validation;

/** Aides pour les DTO de requête : textes rognés et messages communs des contraintes. */
public final class Saisie {
  /** Message d'une chaîne trop longue ; {max} est remplacé par Bean Validation. */
  public static final String TROP_LONG = "Trop grand : chaîne de caractères doit avoir <={max} caractères";
  /** Message d'un nombre négatif. */
  public static final String NEGATIF = "Trop petit : nombre doit être >=0";

  private Saisie() {}

  /** Texte sans espaces autour ; null reste null (champ absent). */
  public static String rogne(String valeur) {
    return valeur == null ? null : valeur.strip();
  }
}

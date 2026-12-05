package sn.kafountine.gestionmunicipale.shared.text;

/** Règles de texte communes à tous les modules : champ rempli, valeur par défaut, nom affiché. */
public final class Texte {
  private Texte() {}

  /** Vrai si le texte n'est ni null ni vide. */
  public static boolean rempli(String value) {
    return value != null && !value.isEmpty();
  }

  /** Le texte s'il est rempli, sinon null. */
  public static String ouNull(String value) {
    return rempli(value) ? value : null;
  }

  /** Le texte s'il est rempli, sinon la valeur par défaut. */
  public static String ou(String value, String defaut) {
    return rempli(value) ? value : defaut;
  }

  /** La valeur en texte, ou "" si elle est null. */
  public static String ouVide(Object value) {
    return value == null ? "" : value.toString();
  }

  /** « Prénom Nom », sans espace superflu quand l'un des deux manque. */
  public static String nomComplet(String prenom, String nom) {
    return (ouVide(prenom) + " " + ouVide(nom)).strip();
  }
}

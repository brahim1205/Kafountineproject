package sn.kafountine.gestionmunicipale.shared.validation;

/**
 * Expressions régulières partagées par l'ancienne validation ({@link Str}) et par les contraintes Bean Validation
 * des DTO. Des constantes (et non des {@link java.util.regex.Pattern}) : une annotation comme
 * {@code @Pattern(regexp = Motifs.EMAIL)} n'accepte qu'une constante de compilation.
 */
public final class Motifs {
  /** Adresse email. */
  public static final String EMAIL = "^(?:[A-Za-z0-9_'+\\-]+\\.)*[A-Za-z0-9_'+\\-]*[A-Za-z0-9_+-]@(?:[A-Za-z0-9][A-Za-z0-9\\-]*\\.)+[A-Za-z]{2,}$";
  /** Pièce d'identité : au moins 5 lettres ou chiffres, dont un chiffre, séparés au besoin par espaces, tirets, points ou barres. */
  public static final String PIECE_IDENTITE = "^(?=.*[0-9])(?:[A-Za-z0-9][ ./\\-]*){5,}$";

  private Motifs() {}
}

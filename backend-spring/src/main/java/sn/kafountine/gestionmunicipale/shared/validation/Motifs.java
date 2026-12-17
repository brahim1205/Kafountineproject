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

  /** Identifiant UUID : version 1 à 8, variante RFC, ou UUID nul / max. */
  public static final String UUID = "^([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"
      + "|00000000-0000-0000-0000-000000000000|ffffffff-ffff-ffff-ffff-ffffffffffff)$";

  private Motifs() {}
}

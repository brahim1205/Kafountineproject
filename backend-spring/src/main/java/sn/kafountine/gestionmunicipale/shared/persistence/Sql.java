package sn.kafountine.gestionmunicipale.shared.persistence;

/** Aides SQL. */
public final class Sql {
  private Sql() {}

  /**
   * Recherche « contient » : les jokers de LIKE « % » et « _ » saisis sont cherchés comme du texte
   * (le caractère d'échappement par défaut de PostgreSQL est « \ »).
   */
  public static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  /** Motif ILIKE « contient » : le texte cherché tel quel, jokers neutralisés. */
  public static String contient(String value) {
    return "%" + escapeLike(value) + "%";
  }

  /** Forme comparable d'une colonne téléphone : même règle que {@link sn.kafountine.gestionmunicipale.shared.text.Telephone#cle}. */
  public static String cleTelephone(String colonne) {
    return "regexp_replace(regexp_replace(regexp_replace(" + colonne + ", '[^0-9]', '', 'g'), '^00', ''), '^221([0-9]{9})$', '\\1')";
  }

  /** Expression SQL « prénom nom » d'une table aliasée (personne absente : chaîne vide). */
  public static String nomComplet(String alias) {
    return "TRIM(COALESCE(" + alias + ".\"prenom\", '') || ' ' || COALESCE(" + alias + ".\"nom\", ''))";
  }
}

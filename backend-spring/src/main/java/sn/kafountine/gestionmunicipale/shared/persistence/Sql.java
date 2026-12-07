package sn.kafountine.gestionmunicipale.shared.persistence;

/** Aides SQL. */
public final class Sql {
  private Sql() {}

  /**
   * Prisma « contains » échappe les jokers de LIKE : « % » et « _ » saisis sont cherchés comme du texte
   * (le caractère d'échappement par défaut de PostgreSQL est « \ »).
   */
  public static String escapeLike(String value) {
    return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  /** Motif ILIKE « contient » : le texte cherché tel quel, jokers neutralisés. */
  public static String contient(String value) {
    return "%" + escapeLike(value) + "%";
  }

  /** Expression SQL « prénom nom » d'une table aliasée (personne absente : chaîne vide). */
  public static String nomComplet(String alias) {
    return "TRIM(COALESCE(" + alias + ".\"prenom\", '') || ' ' || COALESCE(" + alias + ".\"nom\", ''))";
  }
}

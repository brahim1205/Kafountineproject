package sn.kafountine.gestionmunicipale.shared.validation;

/**
 * Groupes Bean Validation : un même DTO sert à la création et à la modification. Une contrainte marquée
 * {@code groups = Groupes.Creation.class} ne s'applique qu'avec {@code @Validated({Default.class, Groupes.Creation.class})}.
 * Sans groupe, une contrainte appartient au groupe Default et s'applique toujours.
 */
public final class Groupes {
  private Groupes() {}

  /** Contraintes de la création : champs obligatoires. */
  public interface Creation {}

  /** Contraintes de la modification : champs qui ne se modifient plus. */
  public interface Modification {}

  /** Message d'un champ envoyé en modification alors qu'il ne se modifie pas. */
  public static final String NON_MODIFIABLE = "Ce champ ne se modifie pas";
}

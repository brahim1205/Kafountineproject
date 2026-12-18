package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

/**
 * Contrainte de classe, sur un record : au moins un des textes {@code champs} est rempli. L'erreur est rattachée au
 * premier champ de la liste, comme le faisait l'ancienne validation. Exemple : une place de marché a un
 * « numeroPlace » ou un « numero ».
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = AuMoinsUn.Validateur.class)
public @interface AuMoinsUn {
  String[] champs();

  String message();

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<AuMoinsUn, Record> {
    private List<String> champs;

    @Override
    public void initialize(AuMoinsUn annotation) {
      champs = Arrays.asList(annotation.champs());
    }

    @Override
    public boolean isValid(Record valeur, ConstraintValidatorContext context) {
      if (valeur == null) return true;
      for (RecordComponent composant : valeur.getClass().getRecordComponents()) {
        if (champs.contains(composant.getName()) && rempli(lire(composant, valeur))) return true;
      }
      context.disableDefaultConstraintViolation();
      context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
          .addPropertyNode(champs.get(0)).addConstraintViolation();
      return false;
    }

    private static boolean rempli(Object valeur) {
      return valeur instanceof String texte && !texte.isBlank();
    }

    private static Object lire(RecordComponent composant, Record valeur) {
      try {
        return composant.getAccessor().invoke(valeur);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("Champ illisible : " + composant.getName(), e);
      }
    }
  }
}

package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import sn.kafountine.gestionmunicipale.shared.text.Formats;

/** Contrainte Bean Validation : date que {@link Formats#parseDate} sait lire. Absent est accepté. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DateLisible.Validateur.class)
public @interface DateLisible {
  String message() default "Date invalide";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<DateLisible, String> {
    @Override
    public boolean isValid(String valeur, ConstraintValidatorContext context) {
      return valeur == null || Formats.parseDate(valeur) != null;
    }
  }
}

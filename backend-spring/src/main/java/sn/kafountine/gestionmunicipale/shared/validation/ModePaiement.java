package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Arrays;

/** Contrainte Bean Validation : mode de paiement parmi {@link Common#MODES_PAIEMENT}. Absent est accepté. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ModePaiement.Validateur.class)
public @interface ModePaiement {
  String message() default "";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<ModePaiement, String> {
    @Override
    public boolean isValid(String valeur, ConstraintValidatorContext context) {
      if (valeur == null || Arrays.asList(Common.MODES_PAIEMENT).contains(valeur)) return true;
      context.disableDefaultConstraintViolation();
      context.buildConstraintViolationWithTemplate(ValeurParmi.Validateur.message(Common.MODES_PAIEMENT)).addConstraintViolation();
      return false;
    }
  }
}

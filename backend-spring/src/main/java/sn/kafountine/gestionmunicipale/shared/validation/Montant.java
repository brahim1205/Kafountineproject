package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Contrainte Bean Validation : montant positif ou nul. Jackson accepte les textes « NaN » et « Infinity » pour un
 * Double ; une seule contrainte permet de ne donner qu'un message, adapté au cas (pas un nombre, ou négatif).
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Montant.Validateur.class)
public @interface Montant {
  String message() default Saisie.NEGATIF;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<Montant, Double> {
    @Override
    public boolean isValid(Double valeur, ConstraintValidatorContext context) {
      if (valeur == null) return true;
      if (!Double.isFinite(valeur)) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate("Entrée invalide : nombre attendu").addConstraintViolation();
        return false;
      }
      return valeur >= 0;
    }
  }
}

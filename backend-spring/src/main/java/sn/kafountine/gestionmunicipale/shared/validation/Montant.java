package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Contrainte Bean Validation : montant positif ou nul. Absent est accepté. Le message se change par {@code message}. */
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
      // NaN et Infinity sont déjà refusés à la conversion du JSON (LiaisonCorps).
      return valeur == null || valeur >= 0;
    }
  }
}

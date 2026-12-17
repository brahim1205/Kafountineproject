package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import sn.kafountine.gestionmunicipale.shared.text.Telephone;

/**
 * Contrainte Bean Validation : numéro de téléphone plausible (voir {@link Telephone#valide}). Absent ou « » est
 * accepté : c'est à {@code @NotBlank} de dire si le champ est obligatoire.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NumeroTelephone.Validateur.class)
public @interface NumeroTelephone {
  String message() default "Numéro de téléphone invalide";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<NumeroTelephone, String> {
    @Override
    public boolean isValid(String valeur, ConstraintValidatorContext context) {
      return valeur == null || valeur.isEmpty() || Telephone.valide(valeur);
    }
  }
}

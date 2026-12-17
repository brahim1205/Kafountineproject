package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.regex.Pattern;

/** Contrainte Bean Validation : identifiant UUID d'une fiche (voir {@link Motifs#UUID}). Absent est accepté. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Identifiant.Validateur.class)
public @interface Identifiant {
  String message() default "Identifiant invalide";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<Identifiant, String> {
    private static final Pattern UUID = Pattern.compile(Motifs.UUID);

    @Override
    public boolean isValid(String valeur, ConstraintValidatorContext context) {
      return valeur == null || UUID.matcher(valeur).matches();
    }
  }
}

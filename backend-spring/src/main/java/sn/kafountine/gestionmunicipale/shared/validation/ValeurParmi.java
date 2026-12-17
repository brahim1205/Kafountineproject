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
import java.util.List;
import java.util.stream.Collectors;

/**
 * Contrainte Bean Validation : texte égal à l'une des valeurs données (« liste fermée »). Le message liste les
 * valeurs permises, comme l'ancienne validation : Option invalide : une valeur parmi "A"|"B" attendue.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValeurParmi.Validateur.class)
public @interface ValeurParmi {
  String[] value();

  /** Vide : message construit à partir des valeurs permises. */
  String message() default "";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<ValeurParmi, String> {
    private List<String> permises;
    private String message;

    @Override
    public void initialize(ValeurParmi annotation) {
      permises = Arrays.asList(annotation.value());
      message = annotation.message().isEmpty() ? message(annotation.value()) : annotation.message();
    }

    /** Message de l'ancienne validation pour une liste fermée. */
    public static String message(String... valeurs) {
      return "Option invalide : une valeur parmi " + Arrays.stream(valeurs).map(v -> "\"" + v + "\"").collect(Collectors.joining("|")) + " attendue";
    }

    @Override
    public boolean isValid(String valeur, ConstraintValidatorContext context) {
      if (valeur == null || permises.contains(valeur)) return true;
      context.disableDefaultConstraintViolation();
      // Le message est un texte fixe : on échappe ce que Bean Validation interpréterait ({ } $ \).
      context.buildConstraintViolationWithTemplate(message.replaceAll("([{}$\\\\])", "\\\\$1")).addConstraintViolation();
      return false;
    }
  }
}

package sn.kafountine.gestionmunicipale.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Contrainte composée : année d'exercice entre 2000 et 2100. Composée de {@code @Min} et {@code @Max} : chacune garde
 * son propre message (« Trop petit : nombre doit être >=2000 »). Absent est accepté.
 */
@Min(value = 2000, message = "Trop petit : nombre doit être >={value}")
@Max(value = 2100, message = "Trop grand : nombre doit être <={value}")
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface Annee {
  String message() default "Année invalide";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}

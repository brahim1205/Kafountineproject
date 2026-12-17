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

/**
 * Contrainte Bean Validation : numéro de pièce d'identité (NIN, CNI, passeport, pièce étrangère), voir
 * {@link Motifs#PIECE_IDENTITE}. Absent ou « » est accepté : « » veut dire « pas de pièce ».
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PieceIdentite.Validateur.class)
public @interface PieceIdentite {
  String message() default "Numéro de pièce d'identité invalide";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validateur implements ConstraintValidator<PieceIdentite, String> {
    private static final Pattern PIECE = Pattern.compile(Motifs.PIECE_IDENTITE);

    public static boolean valide(String valeur) {
      return valeur == null || valeur.isEmpty() || PIECE.matcher(valeur).matches();
    }

    @Override
    public boolean isValid(String valeur, ConstraintValidatorContext context) {
      return valide(valeur);
    }
  }
}

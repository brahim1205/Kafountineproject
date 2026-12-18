package sn.kafountine.gestionmunicipale.shared.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.errors.ErreursSaisie;

/**
 * Conversion et Bean Validation d'un corps JSON, appelées par le contrôleur lui-même, avec les mêmes règles et le même
 * format d'erreur que {@code @Body @Valid}. Sert quand un contrôle doit passer avant la validation : la connexion
 * compte d'abord la tentative (limites anti force brute), même si le corps est invalide.
 */
@Component
public class LectureCorps {
  private final LiaisonCorps liaison;
  private final SpringValidatorAdapter validation;

  public LectureCorps(ObjectMapper mapper, Validator validator) {
    this.liaison = new LiaisonCorps(mapper);
    this.validation = new SpringValidatorAdapter(validator);
  }

  /** Le DTO lu dans {@code corps} ; 400 « Données invalides » si une clé, un type ou une contrainte est refusé. */
  public <T> T lire(JsonNode corps, Class<T> type) {
    T dto = liaison.convertir(corps, type);
    BeanPropertyBindingResult resultat = new BeanPropertyBindingResult(dto, "corps");
    validation.validate(dto, resultat);
    if (resultat.hasErrors()) throw AppException.validation("Données invalides", ErreursSaisie.details(resultat));
    return dto;
  }
}

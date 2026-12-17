package sn.kafountine.gestionmunicipale.shared.errors;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

/**
 * Erreurs de Bean Validation au format de l'API : [{ field, message }], dans l'ordre des champs du DTO (Bean
 * Validation ne garantit aucun ordre), comme le faisait l'ancienne validation.
 */
final class ErreursSaisie {
  private ErreursSaisie() {}

  static List<Map<String, String>> details(BindingResult resultat) {
    List<String> ordre = ordreDesChamps(resultat.getTarget());
    List<FieldError> champs = new ArrayList<>(resultat.getFieldErrors());
    champs.sort(Comparator.comparingInt((FieldError e) -> rang(ordre, e.getField())).thenComparing(e -> String.valueOf(e.getDefaultMessage())));
    // Un même message sur un même champ (« Email invalide » : trop court et mal formé) n'est donné qu'une fois.
    Set<Map<String, String>> details = new LinkedHashSet<>();
    for (FieldError erreur : champs) details.add(detail(erreur.getField(), erreur.getDefaultMessage()));
    for (ObjectError erreur : resultat.getGlobalErrors()) details.add(detail("", erreur.getDefaultMessage()));
    return new ArrayList<>(details);
  }

  private static List<String> ordreDesChamps(Object cible) {
    if (cible == null || !cible.getClass().isRecord()) return List.of();
    return Arrays.stream(cible.getClass().getRecordComponents()).map(RecordComponent::getName).toList();
  }

  private static int rang(List<String> ordre, String champ) {
    int point = champ.indexOf('.');
    int index = ordre.indexOf(point < 0 ? champ : champ.substring(0, point));
    return index < 0 ? Integer.MAX_VALUE : index;
  }

  private static Map<String, String> detail(String champ, String message) {
    Map<String, String> detail = new LinkedHashMap<>();
    detail.put("field", champ);
    detail.put("message", message);
    return detail;
  }
}

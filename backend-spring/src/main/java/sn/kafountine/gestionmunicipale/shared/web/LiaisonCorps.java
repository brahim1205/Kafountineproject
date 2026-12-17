package sn.kafountine.gestionmunicipale.shared.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.type.LogicalType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.validation.Input;

/**
 * Convertit le corps JSON, déjà décodé par {@link BodyParsing}, en DTO (un record). Les règles de forme sont celles de
 * l'ancienne validation : clés inconnues refusées, pas de nombre ni de booléen là où un texte est attendu. Les
 * contraintes du DTO (@NotBlank, @Size…) sont vérifiées ensuite par Bean Validation, dans {@link BodyParsing}.
 */
final class LiaisonCorps {
  private final ObjectMapper strict;

  LiaisonCorps(ObjectMapper mapper) {
    strict = mapper.copy();
    // Par défaut, Jackson changerait 12 en « 12 » ou « true » en true : un client qui se trompe de type est refusé.
    strict.coercionConfigFor(LogicalType.Textual)
        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    strict.coercionConfigFor(LogicalType.Boolean)
        .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
  }

  <T> T convertir(JsonNode corps, Class<T> type) {
    if (corps == null || !corps.isObject()) {
      throw invalide("", "Entrée invalide : objet attendu, " + Input.received(corps) + " reçu");
    }
    clesInconnues(corps, type);
    try {
      return strict.treeToValue(corps, type);
    } catch (MismatchedInputException e) {
      String champ = chemin(e);
      throw invalide(champ, "Entrée invalide : " + attendu(e.getTargetType()) + " attendu, " + Input.received(corps.at(pointeur(e))) + " reçu");
    } catch (JsonProcessingException | IllegalArgumentException e) {
      throw invalide("", "Entrée invalide");
    }
  }

  /** Toutes les clés que le DTO ne déclare pas, dans un seul message (comme l'ancienne validation). */
  private void clesInconnues(JsonNode corps, Class<?> type) {
    Set<String> connues = strict.getDeserializationConfig().introspect(strict.constructType(type)).findProperties().stream()
        .map(BeanPropertyDefinition::getName).collect(Collectors.toSet());
    List<String> inconnues = new ArrayList<>();
    corps.fieldNames().forEachRemaining(nom -> {
      if (!connues.contains(nom)) inconnues.add("\"" + nom + "\"");
    });
    if (!inconnues.isEmpty()) {
      throw invalide("", (inconnues.size() > 1 ? "Clés non reconnues : " : "Clé non reconnue : ") + String.join(", ", inconnues));
    }
  }

  private static String chemin(MismatchedInputException e) {
    return e.getPath().stream()
        .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : String.valueOf(ref.getIndex()))
        .collect(Collectors.joining("."));
  }

  private static String pointeur(MismatchedInputException e) {
    return e.getPath().stream()
        .map(ref -> "/" + (ref.getFieldName() != null ? ref.getFieldName().replace("~", "~0").replace("/", "~1") : ref.getIndex()))
        .collect(Collectors.joining());
  }

  private static String attendu(Class<?> type) {
    if (type == null) return "valeur";
    if (CharSequence.class.isAssignableFrom(type)) return "chaîne de caractères";
    if (Number.class.isAssignableFrom(type) || (type.isPrimitive() && type != boolean.class)) return "nombre";
    if (type == Boolean.class || type == boolean.class) return "booléen";
    if (type.isArray() || Collection.class.isAssignableFrom(type)) return "tableau";
    return "objet";
  }

  private static AppException invalide(String champ, String message) {
    Map<String, String> detail = new LinkedHashMap<>();
    detail.put("field", champ);
    detail.put("message", message);
    return AppException.validation("Données invalides", List.of(detail));
  }
}

package sn.kafountine.gestionmunicipale.shared.web;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.deser.std.NumberDeserializers;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.type.LogicalType;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    // 2.5 n'est pas un entier (Jackson tronquerait en 2).
    strict.coercionConfigFor(LogicalType.Integer).setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
    // Jackson lit les textes « NaN » et « Infinity » comme des nombres : un montant doit être fini.
    SimpleModule finis = new SimpleModule("nombres-finis");
    finis.addDeserializer(Double.class, new NumberDeserializers.DoubleDeserializer(Double.class, null) {
      @Override
      public Double deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        Double valeur = super.deserialize(p, ctxt);
        if (valeur != null && !Double.isFinite(valeur)) return (Double) ctxt.handleWeirdStringValue(Double.class, p.getText(), "nombre non fini");
        return valeur;
      }
    });
    strict.registerModule(finis);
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
    clesInconnues(corps, strict.constructType(type), "");
  }

  /** Même contrôle dans les objets imbriqués et dans chaque élément d'une liste d'objets (« modules.0 »). */
  private void clesInconnues(JsonNode objet, JavaType type, String chemin) {
    Map<String, JavaType> proprietes = new LinkedHashMap<>();
    for (BeanPropertyDefinition propriete : strict.getDeserializationConfig().introspect(type).findProperties()) {
      proprietes.put(propriete.getName(), propriete.getPrimaryType());
    }
    List<String> inconnues = new ArrayList<>();
    objet.fieldNames().forEachRemaining(nom -> {
      if (!proprietes.containsKey(nom)) inconnues.add("\"" + nom + "\"");
    });
    if (!inconnues.isEmpty()) {
      throw invalide(chemin, (inconnues.size() > 1 ? "Clés non reconnues : " : "Clé non reconnue : ") + String.join(", ", inconnues));
    }
    for (Map.Entry<String, JavaType> propriete : proprietes.entrySet()) {
      JsonNode valeur = objet.get(propriete.getKey());
      JavaType sousType = propriete.getValue();
      String sousChemin = chemin.isEmpty() ? propriete.getKey() : chemin + "." + propriete.getKey();
      if (valeur == null || sousType == null) continue;
      if (valeur.isObject() && sousType.getRawClass().isRecord()) {
        clesInconnues(valeur, sousType, sousChemin);
      } else if (valeur.isArray() && sousType.isCollectionLikeType() && sousType.getContentType().getRawClass().isRecord()) {
        for (int i = 0; i < valeur.size(); i++) {
          if (valeur.get(i).isObject()) clesInconnues(valeur.get(i), sousType.getContentType(), sousChemin + "." + i);
        }
      }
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
    if (type == Integer.class || type == int.class || type == Long.class || type == long.class) return "entier";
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

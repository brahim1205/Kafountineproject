package sn.kafountine.gestionmunicipale.shared.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/**
 * Validation des paramètres d'URL ({@code {id}}) et de requête ({@code ?year=}). Les corps JSON passent par Bean
 * Validation (voir {@code BodyParsing}). Clés inconnues refusées, chaînes nettoyées, nombres convertis, erreurs regroupées dans « details »
 * ({ field, message }) sous le message « Données invalides ».
 */
public final class Input {
  /** UUID : version 1 à 8, variante RFC, ou UUID nul / max. */
  static final Pattern UUID = Pattern.compile(Motifs.UUID);

  private final ObjectNode node;
  private final Set<String> declared = new LinkedHashSet<>();
  private final List<Map<String, String>> issues = new ArrayList<>();

  private Input(ObjectNode node) {
    this.node = node;
  }

  /** Paramètres de requête (chaînes) : les nombres et booléens sont convertis. */
  public static Input query(Map<String, String[]> parameters) {
    ObjectNode node = JsonNodeFactory.instance.objectNode();
    parameters.forEach((key, values) -> {
      if (values == null || values.length == 0) return;
      if (values.length == 1) {
        node.put(key, values[0]);
      } else {
        // ?a=1&a=2 donne un tableau.
        com.fasterxml.jackson.databind.node.ArrayNode array = node.putArray(key);
        for (String value : values) array.add(value);
      }
    });
    return new Input(node);
  }

  public static Input params(Map<String, String> pathVariables) {
    ObjectNode node = JsonNodeFactory.instance.objectNode();
    pathVariables.forEach(node::put);
    return new Input(node);
  }

  /** Erreur de type ou d'énumération. */
  void abortingIssue(String field, String message) {
    issue(field, message);
  }

  void issue(String field, String message) {
    Map<String, String> issue = new LinkedHashMap<>();
    issue.put("field", field);
    issue.put("message", message);
    issues.add(issue);
  }


  JsonNode raw(String key) {
    declared.add(key);
    JsonNode value = node.get(key);
    return value == null || value.isMissingNode() ? null : value;
  }


  public Str str(String key) {
    return new Str(this, key);
  }

  public Num num(String key) {
    return new Num(this, key);
  }


  /** Termine la validation : clés inconnues refusées (strict) puis erreurs regroupées. */
  public void check() {
    unknownKeys();
    if (!issues.isEmpty()) throw AppException.validation("Données invalides", issues);
  }

  /** Clés inconnues refusées (.strict()). */
  private void unknownKeys() {
    List<String> unknown = new ArrayList<>();
    node.fieldNames().forEachRemaining(name -> {
      if (!declared.contains(name)) unknown.add(name);
    });
    if (!unknown.isEmpty()) {
      issue("", (unknown.size() > 1 ? "Clés non reconnues : " : "Clé non reconnue : ") + String.join(", ", unknown.stream().map(k -> "\"" + k + "\"").toList()));
    }
  }

  // --- Champs -----------------------------------------------------------------------------------

  /** Nom du type reçu, en français, pour les messages d'erreur de type. */
  public static String received(JsonNode raw) {
    if (raw == null || raw.isMissingNode()) return "indéfini";
    if (raw.isNull()) return "null";
    if (raw.isTextual()) return "chaîne de caractères";
    if (raw.isNumber()) return "nombre";
    if (raw.isBoolean()) return "booléen";
    if (raw.isArray()) return "tableau";
    return "objet";
  }

  /** Nombre affiché sans « .0 » superflu (100, 0.5). */
  static String js(double v) {
    return v == Math.rint(v) && !Double.isInfinite(v) ? Long.toString((long) v) : Double.toString(v);
  }

  /** Conversion en nombre (voir Num). */
  public static double versNombre(JsonNode raw) {
    return Num.coerce(raw);
  }

  // --- Aides de conversion ----------------------------------------------------------------------

  /** Date saisie (voir Formats.parseDate) ; null si la date est invalide. */
  public static Instant parseDate(String value) {
    return sn.kafountine.gestionmunicipale.shared.text.Formats.parseDate(value);
  }
}

package sn.kafountine.gestionmunicipale.shared.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;

/**
 * Validation des entrées, équivalente aux schémas Zod « .strict() » du backend Node : clés inconnues
 * refusées, chaînes nettoyées, nombres convertis (z.coerce), erreurs regroupées dans « details »
 * ({ field, message }) sous le message « Données invalides ».
 */
public final class Input {
  /** Regex « email » de Zod v4 (core/regexes.js). */
  static final Pattern EMAIL = Pattern.compile("^(?:[A-Za-z0-9_'+\\-]+\\.)*[A-Za-z0-9_'+\\-]*[A-Za-z0-9_+-]@(?:[A-Za-z0-9][A-Za-z0-9\\-]*\\.)+[A-Za-z]{2,}$");
  /** Regex « uuid » de Zod v4 : version 1 à 8, variante RFC, ou UUID nul / max. */
  static final Pattern UUID = Pattern.compile("^([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}|00000000-0000-0000-0000-000000000000|ffffffff-ffff-ffff-ffff-ffffffffffff)$");

  private final ObjectNode node;
  private final Set<String> declared = new LinkedHashSet<>();
  private final List<Map<String, String>> issues;
  /** Chemin d'un objet imbriqué (« modules.1 »), vide à la racine. */
  private final String prefix;
  private final Input parent;
  /** Corps non-objet : Zod s'arrête à l'erreur racine. */
  private boolean rootFailed;
  /** Erreur de type (non « continuable ») : les .refine() de l'objet ne s'exécutent pas. */
  private boolean aborted;
  private final List<Object[]> refinements = new ArrayList<>();

  private Input(ObjectNode node) {
    this.node = node;
    this.issues = new ArrayList<>();
    this.prefix = "";
    this.parent = null;
  }

  /** Objet imbriqué (élément d'un tableau) : ses erreurs rejoignent celles du parent, préfixées de son chemin. */
  private Input(ObjectNode node, Input parent, String prefix) {
    this.node = node;
    this.issues = parent.issues;
    this.prefix = prefix;
    this.parent = parent;
  }

  /**
   * z.array(z.object({...}).strict()).max(max) : un tableau trop long ne donne que l'erreur de taille ;
   * sinon chaque élément est validé par {@code element} (chemins « clé.indice.champ »).
   */
  public <T> List<T> array(String key, int max, java.util.function.Function<Input, T> element) {
    JsonNode raw = raw(key);
    if (raw == null || !raw.isArray()) {
      abortingIssue(key, "Entrée invalide : tableau attendu, " + received(raw) + " reçu");
      return null;
    }
    if (raw.size() > max) {
      issue(key, "Trop grand : tableau doit avoir <=" + max + " éléments");
      return null;
    }
    List<T> result = new ArrayList<>();
    for (int i = 0; i < raw.size(); i++) {
      JsonNode item = raw.get(i);
      String path = key + "." + i;
      if (!item.isObject()) {
        abortingIssue(path, "Entrée invalide : objet attendu, " + received(item) + " reçu");
        continue;
      }
      Input nested = new Input((ObjectNode) item, this, path);
      T value = element.apply(nested);
      nested.unknownKeys();
      result.add(value);
    }
    return result;
  }

  /** Corps JSON d'une requête (absent ou non-objet : objet vide, comme express.json). */
  public static Input body(JsonNode body) {
    if (body == null || body.isNull() || body.isMissingNode()) return new Input(JsonNodeFactory.instance.objectNode());
    if (!body.isObject()) {
      Input input = new Input(JsonNodeFactory.instance.objectNode());
      input.abortingIssue("", "Entrée invalide : objet attendu, " + received(body) + " reçu");
      input.rootFailed = true;
      return input;
    }
    return new Input((ObjectNode) body);
  }

  /** Paramètres de requête (chaînes) : les nombres et booléens sont convertis comme z.coerce. */
  public static Input query(Map<String, String[]> parameters) {
    ObjectNode node = JsonNodeFactory.instance.objectNode();
    parameters.forEach((key, values) -> {
      if (values == null || values.length == 0) return;
      if (values.length == 1) {
        node.put(key, values[0]);
      } else {
        // ?a=1&a=2 donne un tableau côté Express (qs).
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

  /** Erreur de type, d'énumération ou d'union : elle interrompt les .refine() de l'objet. */
  void abortingIssue(String field, String message) {
    aborted = true;
    if (parent != null) parent.aborted = true;
    issue(field, message);
  }

  void issue(String field, String message) {
    if (rootFailed) return;
    Map<String, String> issue = new LinkedHashMap<>();
    issue.put("field", prefix.isEmpty() ? field : field.isEmpty() ? prefix : prefix + "." + field);
    issue.put("message", message);
    issues.add(issue);
  }

  /** Clé présente dans l'entrée (même à null), comme « key in body ». */
  public boolean has(String key) {
    return node.has(key);
  }

  public boolean isNull(String key) {
    return node.has(key) && node.get(key).isNull();
  }

  JsonNode raw(String key) {
    declared.add(key);
    JsonNode value = node.get(key);
    return value == null || value.isMissingNode() ? null : value;
  }

  /** .refine() de l'objet (évalué par check()). */
  public Input refine(java.util.function.BooleanSupplier ok, String field, String message) {
    refinements.add(new Object[] {ok, field, message});
    return this;
  }

  /** Déclare des clés acceptées sans contrôle de type (lues ensuite librement). */
  public Input allow(String... keys) {
    declared.addAll(Arrays.asList(keys));
    return this;
  }

  public JsonNode node(String key) {
    return raw(key);
  }

  public Str str(String key) {
    return new Str(this, key);
  }

  public Num num(String key) {
    return new Num(this, key);
  }

  public Bool bool(String key) {
    return new Bool(this, key);
  }

  /** Termine la validation : clés inconnues refusées (strict) puis erreurs regroupées. */
  public void check() {
    unknownKeys();
    // .refine() de l'objet : après les champs et les clés inconnues, sauf erreur de type.
    if (!aborted) {
      for (Object[] refinement : refinements) {
        if (!((java.util.function.BooleanSupplier) refinement[0]).getAsBoolean()) issue((String) refinement[1], (String) refinement[2]);
      }
    }
    if (!issues.isEmpty()) throw AppException.validation("Données invalides", issues);
  }

  /** z.array(trimmedString(min, max, message)).max(maxItems).optional(). */
  public List<String> optionalStrings(String key, int maxItems, int min, int max, String message) {
    JsonNode raw = raw(key);
    if (raw == null) return null;
    if (!raw.isArray()) {
      abortingIssue(key, "Entrée invalide : tableau attendu, " + received(raw) + " reçu");
      return null;
    }
    if (raw.size() > maxItems) {
      issue(key, "Trop grand : tableau doit avoir <=" + maxItems + " éléments");
      return null;
    }
    List<String> result = new ArrayList<>();
    for (int i = 0; i < raw.size(); i++) {
      JsonNode item = raw.get(i);
      if (!item.isTextual()) {
        abortingIssue(key + "." + i, "Entrée invalide : chaîne de caractères attendu, " + received(item) + " reçu");
        continue;
      }
      String value = item.asText().strip();
      if (value.length() < min) issue(key + "." + i, message);
      if (value.length() > max) issue(key + "." + i, message + " (max " + max + ")");
      result.add(value);
    }
    return result;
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

  /** Nom du type reçu, comme util.parsedType + TypeDictionary du locale fr de Zod. */
  static String received(JsonNode raw) {
    if (raw == null || raw.isMissingNode()) return "indéfini";
    if (raw.isNull()) return "null";
    if (raw.isTextual()) return "chaîne de caractères";
    if (raw.isNumber()) return "nombre";
    if (raw.isBoolean()) return "booléen";
    if (raw.isArray()) return "tableau";
    return "objet";
  }

  /** Nombre affiché comme en JavaScript (100, 0.5). */
  static String js(double v) {
    return v == Math.rint(v) && !Double.isInfinite(v) ? Long.toString((long) v) : Double.toString(v);
  }

  /** Number(valeur) de JavaScript. */
  public static double jsNumber(JsonNode raw) {
    return Num.coerce(raw);
  }

  // --- Aides de conversion ----------------------------------------------------------------------

  /** new Date(chaîne) de JavaScript (voir Js.parseDate) ; null si la date est invalide. */
  public static Instant parseDate(String value) {
    return sn.kafountine.gestionmunicipale.shared.text.Js.parseDate(value);
  }
}

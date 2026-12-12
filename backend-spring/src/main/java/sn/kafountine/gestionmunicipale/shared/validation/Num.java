package sn.kafountine.gestionmunicipale.shared.validation;

import static sn.kafountine.gestionmunicipale.shared.validation.Input.js;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Nombre saisi (texte ou nombre) converti, puis contrôles entier/min/max. */
public final class Num {
  private static final Pattern DECIMAL = Pattern.compile("^[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?$");
  private final Input input;
  private final String key;
  private final JsonNode raw;
  private boolean integer;
  private final List<java.util.function.DoubleFunction<String>> rules = new ArrayList<>();

  Num(Input input, String key) {
    this.input = input;
    this.key = key;
    this.raw = input.raw(key);
  }

  /** Conversion en nombre : texte vide = 0, texte non numérique = NaN. */
  static double coerce(JsonNode raw) {
    if (raw == null || raw.isMissingNode()) return Double.NaN;
    if (raw.isNull()) return 0;
    if (raw.isNumber()) return raw.asDouble();
    if (raw.isBoolean()) return raw.asBoolean() ? 1 : 0;
    if (raw.isArray()) {
      if (raw.size() == 0) return 0;
      if (raw.size() == 1) return coerce(raw.get(0).isArray() || raw.get(0).isObject() ? raw.get(0) : JsonNodeFactory.instance.textNode(raw.get(0).asText()));
      return Double.NaN;
    }
    if (!raw.isTextual()) return Double.NaN;
    String s = raw.asText().strip();
    if (s.isEmpty()) return 0;
    if (DECIMAL.matcher(s).matches()) return Double.parseDouble(s);
    if (s.matches("^[+-]?Infinity$")) return s.startsWith("-") ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
    try {
      if (s.matches("^0[xX][0-9a-fA-F]+$")) return Long.parseLong(s.substring(2), 16);
      if (s.matches("^0[oO][0-7]+$")) return Long.parseLong(s.substring(2), 8);
      if (s.matches("^0[bB][01]+$")) return Long.parseLong(s.substring(2), 2);
    } catch (NumberFormatException e) {
      return Double.NaN;
    }
    return Double.NaN;
  }

  public Num integer() {
    integer = true;
    return this;
  }

  public Num min(double min, String message) {
    rules.add(v -> v < min ? (message != null ? message : "Trop petit : nombre doit être >=" + js(min)) : null);
    return this;
  }

  public Num min(double min) {
    return min(min, null);
  }

  public Num positive(String message) {
    rules.add(v -> v <= 0 ? (message != null ? message : "Trop petit : nombre doit être >0") : null);
    return this;
  }

  public Num max(double max, String message) {
    rules.add(v -> v > max ? (message != null ? message : "Trop grand : nombre doit être <=" + js(max)) : null);
    return this;
  }

  public Num max(double max) {
    return max(max, null);
  }

  private Double evaluate() {
    double v = coerce(raw);
    if (Double.isNaN(v)) {
      input.abortingIssue(key, "Entrée invalide : nombre attendu, NaN reçu");
      return null;
    }
    if (Double.isInfinite(v)) {
      input.abortingIssue(key, "Entrée invalide : nombre attendu, nombre reçu");
      return null;
    }
    if (integer && v != Math.rint(v)) {
      input.abortingIssue(key, "Entrée invalide : entier attendu, nombre reçu");
      return null;
    }
    boolean ok = true;
    for (var rule : rules) {
      String message = rule.apply(v);
      if (message != null) {
        input.issue(key, message);
        ok = false;
      }
    }
    return ok ? v : null;
  }

  public boolean present() {
    return raw != null;
  }

  public Double required() {
    return evaluate();
  }

  public Double optional() {
    return raw == null ? null : evaluate();
  }

  /** .optional().default(fallback) ; en cas d'erreur, la valeur de repli (check() lèvera ensuite). */
  public double optional(double fallback) {
    if (raw == null) return fallback;
    Double v = evaluate();
    return v == null ? fallback : v;
  }

  public Integer optionalInt() {
    Double v = optional();
    return v == null ? null : (int) Math.round(v);
  }

  public int optionalInt(int fallback) {
    return (int) Math.round(optional((double) fallback));
  }

  public int requiredInt() {
    Double v = required();
    return v == null ? 0 : (int) Math.round(v);
  }
}

package sn.kafountine.gestionmunicipale.shared.validation;

import static sn.kafountine.gestionmunicipale.shared.validation.Input.EMAIL;
import static sn.kafountine.gestionmunicipale.shared.validation.Input.UUID;
import static sn.kafountine.gestionmunicipale.shared.validation.Input.received;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import sn.kafountine.gestionmunicipale.shared.text.Telephone;

/**
 * Chaîne saisie (rognée puis contrôlée). Les contrôles sont évalués à la fin, tous ensemble
 * (un « x » donne à la fois l'erreur de longueur et celle de format) ; une erreur de
 * type arrête l'évaluation. Terminaisons :
 * <ul>
 *   <li>{@link #required()} : champ obligatoire ;</li>
 *   <li>{@link #optional()} : optionalTrimmedString (union, « » conservé, null refusé « Entrée invalide ») ;</li>
 *   <li>{@link #optionalPlain()} : trimmedString(…).optional() (erreur de type détaillée) ;</li>
 *   <li>{@link #optionalOrEmpty()} : « » est traité comme absent.</li>
 * </ul>
 */
public final class Str {
  private static final Pattern PIECE = Pattern.compile("^(?=.*[0-9])(?:[A-Za-z0-9][ ./\\-]*){5,}$");

  private interface Rule {
    String test(String value);
  }

  private final Input input;
  private final String key;
  private final JsonNode raw;
  private final List<Rule> rules = new ArrayList<>();
  /** Contrôles de longueur, appliqués aussi à un tableau reçu à la place d'une chaîne. */
  private final List<java.util.function.IntFunction<String>> lengthRules = new ArrayList<>();
  private boolean nullable;
  private boolean lower;
  private boolean upper;
  private boolean trim = true;
  private String[] allowed;
  private boolean nullValue;
  private boolean present;

  Str(Input input, String key) {
    this.input = input;
    this.key = key;
    this.raw = input.raw(key);
    present = raw != null;
    nullValue = raw != null && raw.isNull();
  }

  /** Accepte null. */
  public Str nullable() {
    nullable = true;
    return this;
  }

  /** null explicitement reçu. */
  public boolean isNull() {
    return nullValue;
  }

  /** Pas de .trim() dans le schéma. */
  public Str noTrim() {
    trim = false;
    return this;
  }

  public Str min(int min, String message) {
    java.util.function.IntFunction<String> rule = n -> n < min ? (message != null ? message : "Trop petit : chaîne de caractères doit avoir >=" + min + " caractères") : null;
    lengthRules.add(rule);
    rules.add(v -> rule.apply(v.length()));
    return this;
  }

  public Str min(int min) {
    return min(min, null);
  }

  public Str max(int max, String message) {
    java.util.function.IntFunction<String> rule = n -> n > max ? (message != null ? message : "Trop grand : chaîne de caractères doit avoir <=" + max + " caractères") : null;
    lengthRules.add(rule);
    rules.add(v -> rule.apply(v.length()));
    return this;
  }

  public Str max(int max) {
    return max(max, null);
  }

  /** Texte rogné, longueur entre min et max, sinon le message donné. */
  public Str trimmed(int min, int max, String message) {
    return min(min, message).max(max, message + " (max " + max + ")");
  }

  public Str email(String message) {
    rules.add(v -> EMAIL.matcher(v).matches() ? null : (message != null ? message : "adresse e-mail invalide"));
    return this;
  }

  /** Numéro de téléphone plausible ; « » est laissé aux contrôles de longueur. */
  public Str telephone() {
    rules.add(v -> v.isEmpty() || Telephone.valide(v) ? null : "Numéro de téléphone invalide");
    return this;
  }

  /**
   * Numéro de pièce d'identité (NIN, CNI, passeport, pièce étrangère) : au moins 5 lettres ou chiffres, dont un
   * chiffre, séparés au besoin par des espaces, tirets, points ou barres. « » vaut « pas de pièce ».
   */
  public Str pieceIdentite() {
    rules.add(v -> v.isEmpty() || PIECE.matcher(v).matches() ? null : "Numéro de pièce d'identité invalide");
    return this;
  }

  public Str uuid(String message) {
    rules.add(v -> UUID.matcher(v).matches() ? null : (message != null ? message : "UUID invalide"));
    return this;
  }

  public Str pattern(String regex, String message) {
    Pattern compiled = Pattern.compile(regex);
    rules.add(v -> compiled.matcher(v).find() ? null : (message != null ? message : "Chaîne de caractères invalide : doit correspondre au motif /" + regex + "/"));
    return this;
  }

  /** Contrôle libre (prédicat, message), évalué après les autres contrôles. */
  public Str refine(java.util.function.Predicate<String> ok, String message) {
    rules.add(v -> ok.test(v) ? null : message);
    return this;
  }

  /** Liste de valeurs permises : toute autre valeur, même absente ou d'un autre type, donne « Option invalide ». */
  public Str oneOf(String... values) {
    allowed = values;
    return this;
  }

  public Str lower() {
    lower = true;
    return this;
  }

  public Str upper() {
    upper = true;
    return this;
  }

  private String enumMessage() {
    return "Option invalide : une valeur parmi " + String.join("|", Arrays.stream(allowed).map(a -> "\"" + a + "\"").toList()) + " attendue";
  }

  private String transform(String value) {
    if (lower) value = value.toLowerCase(Locale.ROOT);
    if (upper) value = value.toUpperCase(Locale.ROOT);
    return value;
  }

  /** Évalue la valeur présente ; null si une erreur a été enregistrée. */
  private String evaluate(boolean union) {
    if (allowed != null) {
      if (raw != null && raw.isTextual() && Arrays.asList(allowed).contains(raw.asText())) return raw.asText();
      input.abortingIssue(key, enumMessage());
      return null;
    }
    if (!raw.isTextual()) {
      input.abortingIssue(key, union ? "Entrée invalide" : "Entrée invalide : chaîne de caractères attendu, " + received(raw) + " reçu");
      if (!union && raw.isArray()) {
        for (var rule : lengthRules) {
          String message = rule.apply(raw.size());
          if (message != null) input.issue(key, message);
        }
      }
      return null;
    }
    String value = trim ? raw.asText().strip() : raw.asText();
    boolean ok = true;
    for (Rule rule : rules) {
      String message = rule.test(value);
      if (message != null) {
        input.issue(key, message);
        ok = false;
      }
    }
    return ok ? transform(value) : null;
  }

  public String required() {
    if (nullValue && nullable) return null;
    if (!present && allowed == null) {
      input.abortingIssue(key, "Entrée invalide : chaîne de caractères attendu, indéfini reçu");
      return null;
    }
    if (!present) {
      input.abortingIssue(key, enumMessage());
      return null;
    }
    return evaluate(false);
  }

  /** Facultatif : absent donne null, « » reste « ». */
  public String optional() {
    if (!present) return null;
    if (nullValue && nullable) return null;
    return evaluate(allowed == null);
  }

  /** Facultatif, avec erreurs de type détaillées. */
  public String optionalPlain() {
    if (!present) return null;
    if (nullValue && nullable) return null;
    return evaluate(false);
  }

  /** Facultatif : « » est traité comme absent, toute autre valeur est contrôlée. */
  public String optionalOrEmpty() {
    if (!present) return null;
    if (raw.isTextual() && raw.asText().isEmpty()) return null;
    if (!raw.isTextual()) {
      input.abortingIssue(key, "Entrée invalide");
      return null;
    }
    return evaluate(false);
  }

  /** Champ présent (même vide ou invalide). */
  public boolean present() {
    return present;
  }

  /** Champ présent, chaîne non vide. */
  public boolean provided() {
    return present && raw.isTextual() && !raw.asText().strip().isEmpty();
  }
}

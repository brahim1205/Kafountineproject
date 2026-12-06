package sn.kafountine.gestionmunicipale.shared.validation;

import static sn.kafountine.gestionmunicipale.shared.validation.Input.received;

import com.fasterxml.jackson.databind.JsonNode;

/** Booléen z.boolean(). */
public final class Bool {
  private final Input input;
  private final String key;
  private final JsonNode raw;

  Bool(Input input, String key) {
    this.input = input;
    this.key = key;
    this.raw = input.raw(key);
  }

  private Boolean evaluate() {
    if (raw != null && raw.isBoolean()) return raw.asBoolean();
    input.abortingIssue(key, "Entrée invalide : booléen attendu, " + received(raw) + " reçu");
    return null;
  }

  public Boolean required() {
    return evaluate();
  }

  public Boolean optional() {
    return raw == null ? null : evaluate();
  }
}

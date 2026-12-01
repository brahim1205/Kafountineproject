package sn.kafountine.gestionmunicipale.modules.parametres;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Réponses de l'API des paramètres : DTO typés et leur construction à partir des lignes du repository. */
public final class ParametresVues {
  private ParametresVues() {}

  public record Tarif(Object id, Object categorie, Object nom, double montant, Object unite, @JsonInclude(JsonInclude.Include.NON_NULL) Object description,
      Object actif) {}

  public record Penalite(Object id, Object type, @JsonInclude(JsonInclude.Include.NON_NULL) Object description, double montant, Object delai,
      Object actif) {}

  /** Sauvegarde enregistrée : son contenu n'est pas renvoyé dans la liste. */
  public record Sauvegarde(Object filename, Object size, String createdAt, String restoredAt) {}

  private static Object present(Map<String, Object> row, String key) {
    String value = Db.str(row, key);
    return value != null && !value.isEmpty() ? row.get(key) : null;
  }

  public static Tarif tarif(Map<String, Object> row) {
    return new Tarif(row.get("id"), row.get("categorie"), row.get("nom"), Db.num(row, "montant"), row.get("unite"), present(row, "description"),
        row.get("actif"));
  }

  public static Penalite penalite(Map<String, Object> row) {
    return new Penalite(row.get("id"), row.get("type"), present(row, "description"), Db.num(row, "montant"), row.get("delai"), row.get("actif"));
  }

  public static Sauvegarde sauvegarde(Map<String, Object> row) {
    Instant restored = Db.date(row, "restoredAt");
    return new Sauvegarde(row.get("filename"), row.get("size"), JacksonConfig.iso(Db.date(row, "createdAt")),
        restored == null ? null : JacksonConfig.iso(restored));
  }
}

package sn.kafountine.gestionmunicipale.modules.parametres;

import com.fasterxml.jackson.annotation.JsonInclude;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API des paramètres : DTO typés et leur construction à partir des lignes du repository. */
public final class ParametresVues {
  private ParametresVues() {}

  public record Tarif(Object id, Object categorie, Object nom, double montant, Object unite, @JsonInclude(JsonInclude.Include.NON_NULL) Object description,
      Object actif) {}

  public record Penalite(Object id, Object type, @JsonInclude(JsonInclude.Include.NON_NULL) Object description, double montant, Object delai,
      Object actif) {}

  /** Sauvegarde enregistrée : son contenu n'est pas renvoyé dans la liste. */
  public record Sauvegarde(Object filename, Object size, String createdAt, String restoredAt) {}

  private static String present(String value) {
    return value != null && !value.isEmpty() ? value : null;
  }

  public static Tarif tarif(ParametresRepository.TarifOfficiel t) {
    return new Tarif(t.id(), t.categorie(), t.nom(), t.montant(), t.unite(), present(t.description()), t.actif());
  }

  public static Penalite penalite(ParametresRepository.PenaliteBareme p) {
    return new Penalite(p.id(), p.type(), present(p.description()), p.montant(), p.delai(), p.actif());
  }

  public static Sauvegarde sauvegarde(BackupStore.Sauvegarde s) {
    return new Sauvegarde(s.filename(), s.size(), JacksonConfig.iso(s.createdAt()), s.restoredAt() == null ? null : JacksonConfig.iso(s.restoredAt()));
  }
}

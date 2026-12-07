package sn.kafountine.gestionmunicipale.modules.parametres;

import static sn.kafountine.gestionmunicipale.shared.text.Texte.ouNull;
import com.fasterxml.jackson.annotation.JsonInclude;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;

/** Réponses de l'API des paramètres : DTO typés et leur construction à partir des lignes du repository. */
public final class ParametresVues {
  private ParametresVues() {}

  public record Tarif(String id, String categorie, String nom, double montant, String unite, @JsonInclude(JsonInclude.Include.NON_NULL) String description,
      Boolean actif) {}

  public record Penalite(String id, String type, @JsonInclude(JsonInclude.Include.NON_NULL) String description, double montant, String delai,
      Boolean actif) {}

  /** Sauvegarde enregistrée : son contenu n'est pas renvoyé dans la liste. */
  public record Sauvegarde(String filename, Integer size, String createdAt, String restoredAt) {}

  public static Tarif tarif(ParametresRepository.TarifOfficiel t) {
    return new Tarif(t.id(), t.categorie(), t.nom(), t.montant(), t.unite(), ouNull(t.description()), t.actif());
  }

  public static Penalite penalite(ParametresRepository.PenaliteBareme p) {
    return new Penalite(p.id(), p.type(), ouNull(p.description()), p.montant(), p.delai(), p.actif());
  }

  public static Sauvegarde sauvegarde(BackupStore.Sauvegarde s) {
    return new Sauvegarde(s.filename(), s.size(), JacksonConfig.iso(s.createdAt()), s.restoredAt() == null ? null : JacksonConfig.iso(s.restoredAt()));
  }
}

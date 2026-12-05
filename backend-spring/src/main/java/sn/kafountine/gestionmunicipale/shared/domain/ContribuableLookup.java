package sn.kafountine.gestionmunicipale.shared.domain;

import sn.kafountine.gestionmunicipale.shared.text.Texte;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Fiche résumée d'un contribuable, partagée par les modules (PrismaContribuableLookup côté Node). */
@Repository
public class ContribuableLookup {
  /** Identité et coordonnées d'un contribuable ; le NIN est facultatif. */
  public record Resume(String id, String nom, String prenom, String nin, String telephone, String adresse) {
    /** Prénom et nom, ou null s'ils sont tous deux vides. */
    public String nomComplet() {
      String nomComplet = Texte.nomComplet(prenom, nom);
      return nomComplet.isEmpty() ? null : nomComplet;
    }
  }

  private final Db db;

  public ContribuableLookup(Db db) {
    this.db = db;
  }

  public Resume findById(String id) {
    if (id == null || id.isBlank()) return null;
    Map<String, Object> row = db.one("SELECT \"id\", \"nom\", \"prenom\", \"nin\", \"telephone\", \"adresse\" FROM \"Contribuable\" WHERE \"id\" = :id",
        Db.params("id", id));
    return row == null ? null
        : new Resume(Db.str(row, "id"), Db.str(row, "nom"), Db.str(row, "prenom"), Db.str(row, "nin"), Db.str(row, "telephone"), Db.str(row, "adresse"));
  }
}

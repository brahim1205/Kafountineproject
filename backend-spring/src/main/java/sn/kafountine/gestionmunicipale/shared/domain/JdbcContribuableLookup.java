package sn.kafountine.gestionmunicipale.shared.domain;

import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Implémentation JDBC de {@link ContribuableLookup}. */
@Repository
public class JdbcContribuableLookup implements ContribuableLookup {
  private final Db db;

  public JdbcContribuableLookup(Db db) {
    this.db = db;
  }

  @Override
  public Resume findById(String id) {
    if (id == null || id.isBlank()) return null;
    Map<String, Object> row = db.one("SELECT \"id\", \"nom\", \"prenom\", \"nin\", \"telephone\", \"adresse\" FROM \"Contribuable\" WHERE \"id\" = :id",
        Db.params("id", id));
    return row == null ? null
        : new Resume(Db.str(row, "id"), Db.str(row, "nom"), Db.str(row, "prenom"), Db.str(row, "nin"), Db.str(row, "telephone"), Db.str(row, "adresse"));
  }
}

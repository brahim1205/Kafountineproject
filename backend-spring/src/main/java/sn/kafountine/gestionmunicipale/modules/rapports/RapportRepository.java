package sn.kafountine.gestionmunicipale.modules.rapports;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Lecture des lignes d'une année et de leurs relations pour le journal des recettes et dépenses. */
@Repository
public class RapportRepository {
  /** Seules ces tables peuvent être lues : leur nom entre dans le SQL. */
  private static final Set<String> TABLES = Set.of("Transaction", "Contribuable", "EtatCivilRequest", "UrbanismeCase", "MarketPayment",
      "MarketPlace", "MotoPayment", "MotoRegistration", "BudgetRequest", "TrainingProgram", "YouthProfile");

  private final Db db;

  public RapportRepository(Db db) {
    this.db = db;
  }

  private static String table(String nom) {
    if (!TABLES.contains(nom)) throw new IllegalArgumentException("Table non autorisée : " + nom);
    return "\"" + nom + "\"";
  }

  /** Lignes de l'année, de la plus ancienne à la plus récente. */
  public List<Map<String, Object>> annee(String nom, int year) {
    return db.list("SELECT * FROM " + table(nom) + " WHERE \"year\" = :year ORDER BY \"createdAt\" ASC", Db.params("year", year));
  }

  /** Lignes de ces identifiants, indexées par id. */
  public Map<String, Map<String, Object>> parId(String nom, Collection<String> ids) {
    Map<String, Map<String, Object>> result = new LinkedHashMap<>();
    if (ids.isEmpty()) return result;
    for (Map<String, Object> row : db.list("SELECT * FROM " + table(nom) + " WHERE \"id\" IN (:ids)", Db.params("ids", List.copyOf(ids)))) {
      result.put(Db.str(row, "id"), row);
    }
    return result;
  }
}

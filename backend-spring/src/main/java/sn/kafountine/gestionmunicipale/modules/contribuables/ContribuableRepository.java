package sn.kafountine.gestionmunicipale.modules.contribuables;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux fiches "Contribuable". */
@Repository
public class ContribuableRepository {
  /** Éléments rattachés à un contribuable, qui empêchent d'effacer sa fiche. */
  public record Rattachements(long tickets, long etatCivil, long urbanisme, long motos) {}

  private final Db db;

  public ContribuableRepository(Db db) {
    this.db = db;
  }

  public Contribuable parId(String id) {
    return Contribuable.depuis(db.one("SELECT * FROM \"Contribuable\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  public Contribuable parNin(String nin) {
    return Contribuable.depuis(db.one("SELECT * FROM \"Contribuable\" WHERE \"nin\" = :nin", Db.params("nin", nin)));
  }

  public Contribuable parTelephone(String telephone) {
    return Contribuable.depuis(db.one("SELECT * FROM \"Contribuable\" WHERE \"telephone\" = :telephone LIMIT 1", Db.params("telephone", telephone)));
  }

  /** Chaque mot saisi doit apparaître dans le NIN, le nom, le prénom ou le téléphone. */
  private static String where(String search, Boolean isActive, MapSqlParameterSource params) {
    List<String> clauses = new ArrayList<>();
    if (isActive != null) {
      clauses.add("\"isActive\" = :isActive");
      params.addValue("isActive", isActive);
    }
    String[] words = search == null ? new String[0] : search.trim().split("\\s+");
    int i = 0;
    for (String word : words) {
      if (word.isEmpty()) continue;
      String name = "w" + i++;
      clauses.add("(\"nin\" ILIKE :" + name + " OR \"nom\" ILIKE :" + name + " OR \"prenom\" ILIKE :" + name + " OR \"telephone\" ILIKE :" + name + ")");
      // Prisma « contains » n'échappe pas % et _ : même comportement.
      params.addValue(name, "%" + word + "%");
    }
    return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
  }

  public List<Contribuable> page(String search, Boolean isActive, int limit, long offset) {
    MapSqlParameterSource params = new MapSqlParameterSource();
    String where = where(search, isActive, params);
    params.addValue("limit", limit).addValue("offset", offset);
    return db.list("SELECT * FROM \"Contribuable\"" + where + " ORDER BY \"createdAt\" DESC LIMIT :limit OFFSET :offset", params).stream().map(Contribuable::depuis).toList();
  }

  public long compter(String search, Boolean isActive) {
    MapSqlParameterSource params = new MapSqlParameterSource();
    return db.count("SELECT COUNT(*) FROM \"Contribuable\"" + where(search, isActive, params), params);
  }

  /** Insère la fiche ; les clés de `valeurs` sont les colonnes (id, nin, nom… isActive). */
  public void inserer(Map<String, Object> valeurs, Instant now) {
    MapSqlParameterSource params = Db.params(valeurs).addValue("now", Timestamp.from(now));
    db.update("""
        INSERT INTO "Contribuable" ("id", "nin", "nom", "prenom", "dateNaiss", "lieuNaiss", "adresse", "telephone", "email", "profession",
          "typeContribuable", "zone", "montantImpot", "isActive", "createdAt", "updatedAt")
        VALUES (:id, :nin, :nom, :prenom, :dateNaiss, :lieuNaiss, :adresse, :telephone, :email, :profession,
          :typeContribuable, :zone, :montantImpot, :isActive, :now, :now)
        """, params);
  }

  /** Met à jour les colonnes données (noms fixés par le service). */
  public void modifier(String id, Map<String, Object> colonnes, Instant updatedAt) {
    MapSqlParameterSource params = new MapSqlParameterSource("id", id).addValue("updatedAt", Timestamp.from(updatedAt));
    StringBuilder set = new StringBuilder("\"updatedAt\" = :updatedAt");
    colonnes.forEach((key, value) -> {
      set.append(", \"").append(key).append("\" = :").append(key);
      params.addValue(key, value instanceof Instant instant ? Timestamp.from(instant) : value);
    });
    db.update("UPDATE \"Contribuable\" SET " + set + " WHERE \"id\" = :id", params);
  }

  public Rattachements rattachements(String id) {
    Map<String, Object> counts = db.one("""
        SELECT (SELECT COUNT(*) FROM "Transaction" WHERE "contribuableId" = :id) AS tickets,
               (SELECT COUNT(*) FROM "EtatCivilRequest" WHERE "contribuableId" = :id) AS "etatCivil",
               (SELECT COUNT(*) FROM "UrbanismeCase" WHERE "contribuableId" = :id) AS urbanisme,
               (SELECT COUNT(*) FROM "MotoRegistration" WHERE "proprietaireId" = :id) AS motos
        """, Db.params("id", id));
    return new Rattachements((long) Db.num(counts, "tickets"), (long) Db.num(counts, "etatCivil"), (long) Db.num(counts, "urbanisme"),
        (long) Db.num(counts, "motos"));
  }

  public void supprimer(String id) {
    db.update("DELETE FROM \"Contribuable\" WHERE \"id\" = :id", Db.params("id", id));
  }
}

package sn.kafountine.gestionmunicipale.modules.incidents;

import sn.kafountine.gestionmunicipale.shared.persistence.Sql;
import sn.kafountine.gestionmunicipale.shared.text.Texte;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux incidents techniques ("Incident"). */
@Repository
public class IncidentRepository {
  public record Occurrence(String id, String signature, String source, String lieu, String message, String requestId, String userId,
      String userName, String role) {}

  /** Incident lu en base : regroupe les erreurs de même signature. */
  public record Incident(String id, String source, String lieu, String message, String requestId, String userName, String role, String statut,
      String note, String traitePar, long occurrences, Instant premiereFois, Instant derniereFois, Instant traiteLe) {
    static Incident depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Incident(Db.str(r, "id"), Db.str(r, "source"), Db.str(r, "lieu"), Db.str(r, "message"), Db.str(r, "requestId"), Db.str(r, "userName"),
          Db.str(r, "role"), Db.str(r, "statut"), Db.str(r, "note"), Db.str(r, "traitePar"), (long) Db.num(r, "occurrences"), Db.date(r, "premiereFois"),
          Db.date(r, "derniereFois"), r.get("traiteLe") == null ? null : Db.date(r, "traiteLe"));
    }
  }

  public record Compteurs(long nouveau, long enCours, long traite, long occurrences24h) {}

  private static final String FILTRE = """
       WHERE (CAST(:statut AS text) IS NULL OR "statut" = :statut)
        AND (CAST(:source AS text) IS NULL OR "source" = :source)
        AND (CAST(:search AS text) IS NULL OR ("lieu" || ' ' || "message" || ' ' || COALESCE("userName", '')) ILIKE :search ESCAPE '\\')
      """;

  private final Db db;

  public IncidentRepository(Db db) {
    this.db = db;
  }

  /** Prénom et nom d'un utilisateur, null s'il n'existe pas. */
  public String nomUtilisateur(String userId) {
    Map<String, Object> user = db.one("SELECT \"nom\", \"prenom\" FROM \"User\" WHERE \"id\" = :id", Db.params("id", userId));
    return user == null ? null : Texte.nomComplet(Db.str(user, "prenom"), Db.str(user, "nom"));
  }

  /**
   * Ajoute l'occurrence à l'incident de même signature, ou le crée. Un incident traité qui se
   * reproduit redevient nouveau.
   */
  public void enregistrer(Occurrence o) {
    db.update("""
        INSERT INTO "Incident" ("id", "signature", "source", "lieu", "message", "requestId", "userId", "userName", "role")
        VALUES (:id, :signature, :source, :lieu, :message, :requestId, :userId, :userName, :role)
        ON CONFLICT ("signature") DO UPDATE SET
          "occurrences" = "Incident"."occurrences" + 1,
          "derniereFois" = CURRENT_TIMESTAMP,
          "lieu" = EXCLUDED."lieu",
          "message" = EXCLUDED."message",
          "requestId" = EXCLUDED."requestId",
          "userId" = EXCLUDED."userId",
          "userName" = EXCLUDED."userName",
          "role" = EXCLUDED."role",
          "statut" = CASE WHEN "Incident"."statut" = 'traite' THEN 'nouveau' ELSE "Incident"."statut" END
        """, Db.params("id", o.id(), "signature", o.signature(), "source", o.source(), "lieu", o.lieu(), "message", o.message(),
        "requestId", o.requestId(), "userId", o.userId(), "userName", o.userName(), "role", o.role()));
  }

  private static MapSqlParameterSource filtre(String statut, String source, String search) {
    return Db.params("statut", statut, "source", source,
        "search", search == null ? null : Sql.contient(search));
  }

  /** Incidents filtrés : nouveaux, puis en cours, puis traités ; les plus récents d'abord. */
  public List<Incident> page(String statut, String source, String search, int limit, long offset) {
    MapSqlParameterSource params = filtre(statut, source, search).addValue("offset", offset).addValue("limit", limit);
    return db.list("SELECT * FROM \"Incident\"" + FILTRE
        + " ORDER BY CASE \"statut\" WHEN 'nouveau' THEN 0 WHEN 'en_cours' THEN 1 ELSE 2 END, \"derniereFois\" DESC, \"id\" OFFSET :offset LIMIT :limit", params).stream()
        .map(Incident::depuis).toList();
  }

  public long compter(String statut, String source, String search) {
    return db.count("SELECT COUNT(*) FROM \"Incident\"" + FILTRE, filtre(statut, source, search));
  }

  /** Nombre d'incidents par statut et occurrences des dernières 24 heures. */
  public Compteurs compteurs() {
    Map<String, Object> c = db.one("""
        SELECT COUNT(*) FILTER (WHERE "statut" = 'nouveau')::int AS "nouveau",
               COUNT(*) FILTER (WHERE "statut" = 'en_cours')::int AS "enCours",
               COUNT(*) FILTER (WHERE "statut" = 'traite')::int AS "traite",
               COALESCE(SUM("occurrences") FILTER (WHERE "derniereFois" >= CURRENT_TIMESTAMP - INTERVAL '24 hours'), 0)::int AS "occurrences24h"
        FROM "Incident"
        """, Db.params());
    return new Compteurs((long) Db.num(c, "nouveau"), (long) Db.num(c, "enCours"), (long) Db.num(c, "traite"), (long) Db.num(c, "occurrences24h"));
  }

  public Incident parId(String id) {
    return Incident.depuis(db.one("SELECT * FROM \"Incident\" WHERE \"id\" = :id", Db.params("id", id)));
  }

  /** Change le statut et la note ; « traité » enregistre qui et quand, sinon ces champs sont vidés. */
  public void changerStatut(String id, String statut, String note, String traitePar) {
    boolean traite = "traite".equals(statut);
    db.update("""
        UPDATE "Incident" SET "statut" = :statut, "note" = :note,
          "traitePar" = CASE WHEN :traite THEN :nom ELSE NULL END,
          "traiteLe" = CASE WHEN :traite THEN CURRENT_TIMESTAMP ELSE NULL END
        WHERE "id" = :id
        """, Db.params("id", id, "statut", statut, "note", note, "traite", traite, "nom", traitePar));
  }

  /** Supprime les incidents sans occurrence depuis `jours` jours ; renvoie leur nombre. */
  public int purger(int jours) {
    return db.update("DELETE FROM \"Incident\" WHERE \"derniereFois\" < CURRENT_TIMESTAMP - make_interval(days => :jours)", Db.params("jours", jours));
  }
}

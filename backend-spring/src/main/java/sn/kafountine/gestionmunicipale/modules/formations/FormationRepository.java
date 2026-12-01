package sn.kafountine.gestionmunicipale.modules.formations;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;

/** Accès SQL aux formations ("TrainingProgram"), aux jeunes ("YouthProfile") et à leurs inscriptions ("YouthEnrollment"). */
@Repository
public class FormationRepository {
  private static final String ZERO_COUNTS = "0::int AS \"nombreInscrits\", 0::int AS \"nombreCertifies\"";

  private final Db db;

  public FormationRepository(Db db) {
    this.db = db;
  }

  // --- Formations --------------------------------------------------------------------------------

  /** Formations de l'année avec leur nombre d'inscrits et de certifiés, les plus récentes d'abord. */
  public List<Map<String, Object>> formations(int year) {
    return db.list("""
        SELECT f.*, COALESCE(COUNT(e."id"), 0)::int AS "nombreInscrits",
               COALESCE(SUM(CASE WHEN e."statutFinal" = 'Certifié' THEN 1 ELSE 0 END), 0)::int AS "nombreCertifies"
        FROM "TrainingProgram" f
        LEFT JOIN "YouthEnrollment" e ON e."formationId" = f."id"
        WHERE f."year" = :year
        GROUP BY f."id"
        ORDER BY f."dateDebut" DESC, f."createdAt" DESC, f."id"
        """, Db.params("year", year));
  }

  public Map<String, Object> formation(String id) {
    return db.one("SELECT f.*, " + ZERO_COUNTS + " FROM \"TrainingProgram\" f WHERE f.\"id\" = :id LIMIT 1", Db.params("id", id));
  }

  /** Formation verrouillée jusqu'à la fin de la transaction (FOR UPDATE), null si elle n'existe pas. */
  public Map<String, Object> verrouillerFormation(String id) {
    return db.one("SELECT * FROM \"TrainingProgram\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id));
  }

  /** Valeurs : id, nom, domaine, duree, responsable, budget, dateDebut, dateFin, statut, year. */
  public Map<String, Object> insererFormation(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "TrainingProgram" ("id","nom","domaine","duree","responsable","budget","dateDebut","dateFin","statut","year","createdAt","updatedAt")
        VALUES (:id,:nom,:domaine,:duree,:responsable,:budget,:dateDebut,:dateFin,:statut,:year,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
        RETURNING *,
        """ + ZERO_COUNTS, Db.params(v));
  }

  public Map<String, Object> modifierFormation(Map<String, Object> v) {
    return db.one("""
        UPDATE "TrainingProgram" SET "nom" = :nom, "domaine" = :domaine, "duree" = :duree, "responsable" = :responsable, "budget" = :budget,
          "dateDebut" = :dateDebut, "dateFin" = :dateFin, "statut" = :statut, "year" = :year, "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *,
        """ + ZERO_COUNTS, Db.params(v));
  }

  public void supprimerFormation(String id) {
    db.update("DELETE FROM \"TrainingProgram\" WHERE \"id\" = :id", Db.params("id", id));
  }

  public void terminerFormation(String id) {
    db.update("UPDATE \"TrainingProgram\" SET \"statut\" = 'TERMINEE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }

  public List<Map<String, Object>> formationsPourStatistiques(int year) {
    return db.list("SELECT \"domaine\",\"statut\",\"budget\" FROM \"TrainingProgram\" WHERE \"year\" = :year", Db.params("year", year));
  }

  // --- Jeunes ------------------------------------------------------------------------------------

  public List<Map<String, Object>> sexeDesJeunes(int year) {
    return db.list("SELECT \"sexe\" FROM \"YouthProfile\" WHERE \"year\" = :year", Db.params("year", year));
  }

  /** Une ligne par jeune et par inscription (jeunes sans inscription compris), les plus récents d'abord. */
  public List<Map<String, Object>> jeunesEtInscriptions(int year) {
    return db.list("""
        SELECT j.*, e."formationId", e."dateInscription", e."tauxAssiduite", e."statutFinal", e."presences", e."absences"
        FROM "YouthProfile" j LEFT JOIN "YouthEnrollment" e ON e."jeuneId" = j."id"
        WHERE j."year" = :year ORDER BY j."createdAt" DESC
        """, Db.params("year", year));
  }

  public boolean jeuneExiste(String cni, String telephone) {
    return db.one("SELECT \"id\" FROM \"YouthProfile\" WHERE \"cni\" = :cni OR \"telephone\" = :telephone LIMIT 1", Db.params("cni", cni, "telephone", telephone)) != null;
  }

  /** Valeurs : id, nom, prenom, cni, telephone, adresse, niveauEtude, sexe, dateNaiss, photo, year. */
  public Map<String, Object> insererJeune(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "YouthProfile" ("id","nom","prenom","cni","telephone","adresse","niveauEtude","sexe","dateNaiss","photo","year","createdAt","updatedAt")
        VALUES (:id,:nom,:prenom,:cni,:telephone,:adresse,:niveauEtude,:sexe,:dateNaiss,:photo,:year,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP) RETURNING *
        """, Db.params(v));
  }

  public Map<String, Object> jeune(String id) {
    return db.one("SELECT \"id\",\"nom\",\"prenom\" FROM \"YouthProfile\" WHERE \"id\" = :id LIMIT 1", Db.params("id", id));
  }

  public void supprimerJeune(String id) {
    db.update("DELETE FROM \"YouthProfile\" WHERE \"id\" = :id", Db.params("id", id));
  }

  // --- Inscriptions ------------------------------------------------------------------------------

  public boolean estInscrit(String jeuneId, String formationId) {
    return db.one("SELECT \"id\" FROM \"YouthEnrollment\" WHERE \"jeuneId\" = :j AND \"formationId\" = :f LIMIT 1", Db.params("j", jeuneId, "f", formationId)) != null;
  }

  public void inscrire(String jeuneId, String formationId) {
    db.update("""
        INSERT INTO "YouthEnrollment" ("id","jeuneId","formationId","dateInscription","tauxAssiduite","statutFinal","presences","absences","createdAt","updatedAt")
        VALUES (:id, :j, :f, CURRENT_TIMESTAMP, 0, 'En cours', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """, Db.params("id", Db.uuid(), "j", jeuneId, "f", formationId));
  }

  /** Inscription verrouillée avec le statut de sa formation (formationStatut), null si absente. */
  public Map<String, Object> verrouillerInscription(String jeuneId, String formationId) {
    return db.one("""
        SELECT e.*, f."statut" AS "formationStatut" FROM "YouthEnrollment" e INNER JOIN "TrainingProgram" f ON f."id" = e."formationId"
        WHERE e."jeuneId" = :j AND e."formationId" = :f FOR UPDATE OF e
        """, Db.params("j", jeuneId, "f", formationId));
  }

  public void supprimerInscription(Object id) {
    db.update("DELETE FROM \"YouthEnrollment\" WHERE \"id\" = :id", Db.params("id", id));
  }

  public void enregistrerAssiduite(Object id, long presences, long absences, long taux) {
    db.update("""
        UPDATE "YouthEnrollment" SET "presences" = :p, "absences" = :a, "tauxAssiduite" = :t, "updatedAt" = CURRENT_TIMESTAMP WHERE "id" = :id
        """, Db.params("p", presences, "a", absences, "t", taux, "id", id));
  }

  public List<Map<String, Object>> inscriptionsDeLaFormation(String formationId) {
    return db.list("SELECT * FROM \"YouthEnrollment\" WHERE \"formationId\" = :f", Db.params("f", formationId));
  }

  public void enregistrerStatutFinal(Object id, String statut) {
    db.update("UPDATE \"YouthEnrollment\" SET \"statutFinal\" = :s, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("s", statut, "id", id));
  }

  /** Statut final de chaque inscription aux formations de l'année. */
  public List<Map<String, Object>> statutsFinaux(int year) {
    return db.list("""
        SELECT e."statutFinal" FROM "YouthEnrollment" e INNER JOIN "TrainingProgram" f ON f."id" = e."formationId" WHERE f."year" = :year
        """, Db.params("year", year));
  }

  /** Inscription avec le jeune et la formation, pour l'attestation ; null si absente. */
  public Map<String, Object> attestation(String jeuneId, String formationId) {
    return db.one("""
        SELECT e."id" AS "inscriptionId", e."statutFinal", e."tauxAssiduite", e."presences", e."absences",
               j."nom", j."prenom", j."cni", j."sexe", j."dateNaiss",
               f."nom" AS "formation", f."domaine", f."duree", f."responsable", f."dateDebut", f."dateFin", f."year", f."statut"
        FROM "YouthEnrollment" e INNER JOIN "YouthProfile" j ON j."id" = e."jeuneId" INNER JOIN "TrainingProgram" f ON f."id" = e."formationId"
        WHERE e."jeuneId" = :j AND e."formationId" = :f
        """, Db.params("j", jeuneId, "f", formationId));
  }
}

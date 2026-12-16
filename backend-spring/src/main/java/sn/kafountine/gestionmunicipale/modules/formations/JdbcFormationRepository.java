package sn.kafountine.gestionmunicipale.modules.formations;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;
import sn.kafountine.gestionmunicipale.shared.text.Telephone;

/** Implémentation JDBC de {@link FormationRepository}. */
@Repository
public class JdbcFormationRepository implements FormationRepository {
  private static final String ZERO_COUNTS = "0::int AS \"nombreInscrits\", 0::int AS \"nombreCertifies\"";

  private final Db db;

  public JdbcFormationRepository(Db db) {
    this.db = db;
  }

  @Override
  public List<Formation> formations(int year) {
    return db.list("""
        SELECT f.*, COALESCE(COUNT(e."id"), 0)::int AS "nombreInscrits",
               COALESCE(SUM(CASE WHEN e."statutFinal" = 'Certifié' THEN 1 ELSE 0 END), 0)::int AS "nombreCertifies"
        FROM "TrainingProgram" f
        LEFT JOIN "YouthEnrollment" e ON e."formationId" = f."id"
        WHERE f."year" = :year
        GROUP BY f."id"
        ORDER BY f."dateDebut" DESC, f."createdAt" DESC, f."id"
        """, Db.params("year", year)).stream().map(Formation::depuis).toList();
  }

  @Override
  public Formation formation(String id) {
    return Formation.depuis(db.one("SELECT f.*, " + ZERO_COUNTS + " FROM \"TrainingProgram\" f WHERE f.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  @Override
  public Formation verrouillerFormation(String id) {
    return Formation.depuis(db.one("SELECT * FROM \"TrainingProgram\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id)));
  }

  @Override
  public Formation insererFormation(String id, Programme p) {
    return Formation.depuis(db.one("""
        INSERT INTO "TrainingProgram" ("id","nom","domaine","duree","responsable","budget","dateDebut","dateFin","statut","year","createdAt","updatedAt")
        VALUES (:id,:nom,:domaine,:duree,:responsable,:budget,:dateDebut,:dateFin,:statut,:year,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
        RETURNING *,
        """ + ZERO_COUNTS, programmeParams(id, p)));
  }

  private static MapSqlParameterSource programmeParams(String id, Programme p) {
    return Db.params("id", id, "nom", p.nom(), "domaine", p.domaine(), "duree", p.duree(), "responsable", p.responsable(), "budget", p.budget(),
        "dateDebut", p.dateDebut(), "dateFin", p.dateFin(), "statut", p.statut(), "year", p.year());
  }

  @Override
  public Formation modifierFormation(String id, Programme p) {
    return Formation.depuis(db.one("""
        UPDATE "TrainingProgram" SET "nom" = :nom, "domaine" = :domaine, "duree" = :duree, "responsable" = :responsable, "budget" = :budget,
          "dateDebut" = :dateDebut, "dateFin" = :dateFin, "statut" = :statut, "year" = :year, "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *,
        """ + ZERO_COUNTS, programmeParams(id, p)));
  }

  @Override
  public void supprimerFormation(String id) {
    db.update("DELETE FROM \"TrainingProgram\" WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public void terminerFormation(String id) {
    db.update("UPDATE \"TrainingProgram\" SET \"statut\" = 'TERMINEE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public List<ProgrammeResume> formationsPourStatistiques(int year) {
    return db.list("SELECT \"domaine\",\"statut\",\"budget\" FROM \"TrainingProgram\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> new ProgrammeResume(Db.str(r, "domaine"), Db.str(r, "statut"), Db.num(r, "budget"))).toList();
  }

  @Override
  public List<String> sexeDesJeunes(int year) {
    return db.list("SELECT \"sexe\" FROM \"YouthProfile\" WHERE \"year\" = :year", Db.params("year", year)).stream().map(r -> Db.str(r, "sexe")).toList();
  }

  @Override
  public List<Jeune> jeunesEtInscriptions(int year) {
    return db.list("""
        SELECT j.*, e."formationId", e."dateInscription", e."tauxAssiduite", e."statutFinal", e."presences", e."absences"
        FROM "YouthProfile" j LEFT JOIN "YouthEnrollment" e ON e."jeuneId" = j."id"
        WHERE j."year" = :year ORDER BY j."createdAt" DESC
        """, Db.params("year", year)).stream().map(Jeune::depuis).toList();
  }

  @Override
  public boolean jeuneExiste(String cni, String telephone) {
    return db.one("SELECT \"id\" FROM \"YouthProfile\" WHERE \"cni\" = :cni OR " + Sql.cleTelephone("\"telephone\"") + " = :cle LIMIT 1",
        Db.params("cni", cni, "cle", Telephone.cle(telephone))) != null;
  }

  @Override
  public Jeune insererJeune(String id, Profil p) {
    return Jeune.depuis(db.one("""
        INSERT INTO "YouthProfile" ("id","nom","prenom","cni","telephone","adresse","niveauEtude","sexe","dateNaiss","photo","year","createdAt","updatedAt")
        VALUES (:id,:nom,:prenom,:cni,:telephone,:adresse,:niveauEtude,:sexe,:dateNaiss,:photo,:year,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP) RETURNING *
        """, Db.params("id", id, "nom", p.nom(), "prenom", p.prenom(), "cni", p.cni(), "telephone", p.telephone(), "adresse", p.adresse(),
        "niveauEtude", p.niveauEtude(), "sexe", p.sexe(), "dateNaiss", p.dateNaiss(), "photo", p.photo(), "year", p.year())));
  }

  @Override
  public Jeune jeune(String id) {
    return Jeune.depuis(db.one("SELECT \"id\",\"nom\",\"prenom\" FROM \"YouthProfile\" WHERE \"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  @Override
  public void supprimerJeune(String id) {
    db.update("DELETE FROM \"YouthProfile\" WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public boolean estInscrit(String jeuneId, String formationId) {
    return db.one("SELECT \"id\" FROM \"YouthEnrollment\" WHERE \"jeuneId\" = :j AND \"formationId\" = :f LIMIT 1", Db.params("j", jeuneId, "f", formationId)) != null;
  }

  @Override
  public void inscrire(String jeuneId, String formationId) {
    db.update("""
        INSERT INTO "YouthEnrollment" ("id","jeuneId","formationId","dateInscription","tauxAssiduite","statutFinal","presences","absences","createdAt","updatedAt")
        VALUES (:id, :j, :f, CURRENT_TIMESTAMP, 0, 'En cours', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """, Db.params("id", Db.uuid(), "j", jeuneId, "f", formationId));
  }

  @Override
  public Inscription verrouillerInscription(String jeuneId, String formationId) {
    return Inscription.depuis(db.one("""
        SELECT e.*, f."statut" AS "formationStatut" FROM "YouthEnrollment" e INNER JOIN "TrainingProgram" f ON f."id" = e."formationId"
        WHERE e."jeuneId" = :j AND e."formationId" = :f FOR UPDATE OF e
        """, Db.params("j", jeuneId, "f", formationId)));
  }

  @Override
  public void supprimerInscription(String id) {
    db.update("DELETE FROM \"YouthEnrollment\" WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public void enregistrerAssiduite(String id, long presences, long absences, long taux) {
    db.update("""
        UPDATE "YouthEnrollment" SET "presences" = :p, "absences" = :a, "tauxAssiduite" = :t, "updatedAt" = CURRENT_TIMESTAMP WHERE "id" = :id
        """, Db.params("p", presences, "a", absences, "t", taux, "id", id));
  }

  @Override
  public List<Inscription> inscriptionsDeLaFormation(String formationId) {
    return db.list("SELECT * FROM \"YouthEnrollment\" WHERE \"formationId\" = :f", Db.params("f", formationId)).stream().map(Inscription::depuis).toList();
  }

  @Override
  public void enregistrerStatutFinal(String id, String statut) {
    db.update("UPDATE \"YouthEnrollment\" SET \"statutFinal\" = :s, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("s", statut, "id", id));
  }

  @Override
  public List<String> statutsFinaux(int year) {
    return db.list("""
        SELECT e."statutFinal" FROM "YouthEnrollment" e INNER JOIN "TrainingProgram" f ON f."id" = e."formationId" WHERE f."year" = :year
        """, Db.params("year", year)).stream().map(r -> Db.str(r, "statutFinal")).toList();
  }

  @Override
  public Attestation attestation(String jeuneId, String formationId) {
    Map<String, Object> r = db.one("""
        SELECT e."id" AS "inscriptionId", e."statutFinal", e."tauxAssiduite", e."presences", e."absences",
               j."nom", j."prenom", j."cni", j."sexe", j."dateNaiss",
               f."nom" AS "formation", f."domaine", f."duree", f."responsable", f."dateDebut", f."dateFin", f."year", f."statut"
        FROM "YouthEnrollment" e INNER JOIN "YouthProfile" j ON j."id" = e."jeuneId" INNER JOIN "TrainingProgram" f ON f."id" = e."formationId"
        WHERE e."jeuneId" = :j AND e."formationId" = :f
        """, Db.params("j", jeuneId, "f", formationId));
    return r == null ? null : new Attestation(Db.str(r, "inscriptionId"), Db.str(r, "statutFinal"), Db.num(r, "tauxAssiduite"), Db.str(r, "nom"),
        Db.str(r, "prenom"), Db.str(r, "cni"), Db.str(r, "sexe"), Db.date(r, "dateNaiss"), Db.str(r, "formation"), Db.str(r, "domaine"),
        Db.str(r, "duree"), Db.str(r, "responsable"), Db.date(r, "dateDebut"), Db.date(r, "dateFin"), Db.entier(r, "year"));
  }
}

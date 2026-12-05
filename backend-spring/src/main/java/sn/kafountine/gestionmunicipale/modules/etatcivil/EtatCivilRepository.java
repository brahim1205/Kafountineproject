package sn.kafountine.gestionmunicipale.modules.etatcivil;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Accès SQL aux demandes d'état civil ("EtatCivilRequest"), avec le contribuable et l'agent. */
@Repository
public class EtatCivilRepository {
  private static final String SELECT_WITH_RELATIONS = """
      SELECT e.*, c."nom" AS "contribuableNom", c."prenom" AS "contribuablePrenom", c."nin" AS "contribuableNin",
             c."telephone" AS "contribuableTelephone", u."nom" AS "agentNom", u."prenom" AS "agentPrenom"
      FROM "EtatCivilRequest" e
      INNER JOIN "Contribuable" c ON c."id" = e."contribuableId"
      LEFT JOIN "User" u ON u."id" = e."agentId"
      """;

  /** Valeurs d'une demande à insérer ou à mettre à jour (encaisseLe : Timestamp ou null). */
  public record Demande(String contribuableId, String typeDocument, int exemplaires, double montant, String statut, String observations,
      String modePaiement, Instant encaisseLe, String encaissePar) {}

  /** Montant, statut et type d'une demande, pour les statistiques. */
  public record Resume(double montant, String statut, String typeDocument) {}

  private final Db db;

  public EtatCivilRepository(Db db) {
    this.db = db;
  }

  private static String where(String search, String type, String statut, MapSqlParameterSource params) {
    StringBuilder where = new StringBuilder(" WHERE e.\"year\" = :year");
    if (!search.isEmpty()) {
      where.append(" AND (e.\"numero\" ILIKE :like OR c.\"nom\" ILIKE :like OR c.\"prenom\" ILIKE :like OR c.\"nin\" ILIKE :like)");
      params.addValue("like", Sql.contient(search));
    }
    if (type != null && !type.isEmpty()) {
      where.append(" AND e.\"typeDocument\" = :type");
      params.addValue("type", type);
    }
    if (statut != null && !statut.isEmpty()) {
      where.append(" AND e.\"statut\" = :statut");
      params.addValue("statut", statut);
    }
    return where.toString();
  }

  public List<DemandeEtatCivil> page(int year, String search, String type, String statut, int limit, long offset) {
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    return db.list(SELECT_WITH_RELATIONS + where(search, type, statut, params) + " ORDER BY e.\"createdAt\" DESC, e.\"id\" DESC LIMIT :limit OFFSET :offset", params).stream()
        .map(DemandeEtatCivil::depuis).toList();
  }

  public long compter(int year, String search, String type, String statut) {
    MapSqlParameterSource params = Db.params("year", year);
    return db.count("SELECT COUNT(*) FROM \"EtatCivilRequest\" e INNER JOIN \"Contribuable\" c ON c.\"id\" = e.\"contribuableId\""
        + where(search, type, statut, params), params);
  }

  public List<DemandeEtatCivil> annee(int year) {
    return db.list(SELECT_WITH_RELATIONS + " WHERE e.\"year\" = :year ORDER BY e.\"createdAt\" DESC", Db.params("year", year)).stream()
        .map(DemandeEtatCivil::depuis).toList();
  }

  public DemandeEtatCivil parId(String id) {
    return DemandeEtatCivil.depuis(db.one(SELECT_WITH_RELATIONS + " WHERE e.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  /** Insère la demande et renvoie la ligne créée (sans les relations). */
  public DemandeEtatCivil inserer(String id, String numero, String agentId, int year, Demande d) {
    return DemandeEtatCivil.depuis(db.one("""
        INSERT INTO "EtatCivilRequest" ("id", "numero", "contribuableId", "agentId", "typeDocument", "exemplaires", "montant", "statut", "observations", "year", "modePaiement", "encaisseLe", "encaissePar", "createdAt", "updatedAt")
        VALUES (:id, :numero, :contribuableId, :agentId, :typeDocument, :exemplaires, :montant, :statut, :observations, :year, :mode, :encaisseLe, :encaissePar, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params("id", id, "numero", numero, "contribuableId", d.contribuableId(), "agentId", agentId,
        "typeDocument", d.typeDocument(), "exemplaires", d.exemplaires(), "montant", d.montant(), "statut", d.statut(),
        "observations", d.observations(), "year", year, "mode", d.modePaiement(), "encaisseLe", d.encaisseLe(), "encaissePar", d.encaissePar())));
  }

  /** Met à jour la demande (le mode de paiement est conservé s'il est absent) et renvoie la ligne. */
  public DemandeEtatCivil modifier(String id, Demande d) {
    return DemandeEtatCivil.depuis(db.one("""
        UPDATE "EtatCivilRequest" SET "contribuableId" = :contribuableId, "typeDocument" = :typeDocument, "exemplaires" = :exemplaires,
          "montant" = :montant, "statut" = :statut, "observations" = :observations, "encaisseLe" = :encaisseLe, "encaissePar" = :encaissePar,
          "modePaiement" = COALESCE(:mode, "modePaiement"), "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *
        """, Db.params("id", id, "contribuableId", d.contribuableId(), "typeDocument", d.typeDocument(), "exemplaires", d.exemplaires(),
        "montant", d.montant(), "statut", d.statut(), "observations", d.observations(), "encaisseLe", d.encaisseLe(),
        "encaissePar", d.encaissePar(), "mode", d.modePaiement())));
  }

  public void supprimer(String id) {
    db.update("DELETE FROM \"EtatCivilRequest\" WHERE \"id\" = :id", Db.params("id", id));
  }

  /** Montant, statut et type de chaque demande de l'année. */
  public List<Resume> pourStatistiques(int year) {
    return db.list("SELECT \"montant\", \"statut\", \"typeDocument\" FROM \"EtatCivilRequest\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> new Resume(Db.num(r, "montant"), Db.str(r, "statut"), Db.str(r, "typeDocument"))).toList();
  }
}

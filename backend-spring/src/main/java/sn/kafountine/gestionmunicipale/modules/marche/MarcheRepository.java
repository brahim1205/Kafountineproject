package sn.kafountine.gestionmunicipale.modules.marche;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Accès SQL aux places ("MarketPlace") et aux paiements ("MarketPayment") du marché. */
@Repository
public class MarcheRepository {
  private static final String SELECT_PLACE = """
      SELECT p.*, c."nom" AS "occupantNom", c."prenom" AS "occupantPrenom", c."nin" AS "occupantNin", c."telephone" AS "occupantTelephone"
      FROM "MarketPlace" p
      LEFT JOIN "Contribuable" c ON c."id" = p."occupantId"
      """;
  private static final String SELECT_PAYMENT = """
      SELECT mp.*, p."numeroPlace", p."type" AS "placeType", p."zone" AS "placeZone", p."occupantId", p."activite", p."tarif",
             p."periode" AS "placePeriode", p."statut" AS "placeStatut", p."telephone" AS "placeTelephone", p."dateAttribution" AS "placeDateAttribution",
             c."nom" AS "occupantNom", c."prenom" AS "occupantPrenom", c."nin" AS "occupantNin", c."telephone" AS "occupantTelephone"
      """;
  private static final String FROM_PAYMENT = """
      FROM "MarketPayment" mp
      INNER JOIN "MarketPlace" p ON p."id" = mp."placeId"
      LEFT JOIN "Contribuable" c ON c."id" = p."occupantId"
      """;
  private static final String ORDER_PAYMENT = " ORDER BY COALESCE(mp.\"datePaiement\", mp.\"createdAt\") DESC, mp.\"id\" DESC";

  /** Valeurs d'une place à insérer ou à mettre à jour. */
  public record Place(String numeroPlace, Object type, Object zone, String occupantId, Object activite, Object telephone, Object dateAttribution,
      Object tarif, Object periode, Object statut, int year) {}

  /** Encaissement d'une période : montant, référence, date, reçu, mode et agent. */
  public record Encaissement(double montant, String reference, Instant datePaiement, String numeroRecu, String modePaiement, String agentId) {}

  private final Db db;

  public MarcheRepository(Db db) {
    this.db = db;
  }

  // --- Places ------------------------------------------------------------------------------------

  public List<Map<String, Object>> places(int year) {
    return db.list(SELECT_PLACE + " WHERE p.\"year\" = :year ORDER BY p.\"numeroPlace\" ASC", Db.params("year", year));
  }

  public Map<String, Object> place(String id) {
    return db.one(SELECT_PLACE + " WHERE p.\"id\" = :id LIMIT 1", Db.params("id", id));
  }

  public String idPlaceParNumero(String numeroPlace, int year) {
    Map<String, Object> row = db.one("SELECT \"id\" FROM \"MarketPlace\" WHERE \"numeroPlace\" = :numero AND \"year\" = :year LIMIT 1",
        Db.params("numero", numeroPlace, "year", year));
    return row == null ? null : Db.str(row, "id");
  }

  public Map<String, Object> insererPlace(String id, Place p) {
    return db.one("""
        INSERT INTO "MarketPlace" ("id", "numeroPlace", "type", "zone", "occupantId", "activite", "telephone", "dateAttribution", "tarif", "periode", "statut", "year", "createdAt", "updatedAt")
        VALUES (:id, :numeroPlace, :type, :zone, :occupantId, :activite, :telephone, :dateAttribution, :tarif, :periode, :statut, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, placeParams(id, p));
  }

  public Map<String, Object> modifierPlace(String id, Place p) {
    return db.one("""
        UPDATE "MarketPlace" SET "numeroPlace" = :numeroPlace, "type" = :type, "zone" = :zone, "occupantId" = :occupantId, "activite" = :activite,
          "telephone" = :telephone, "dateAttribution" = :dateAttribution, "tarif" = :tarif, "periode" = :periode, "statut" = :statut, "year" = :year,
          "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *
        """, placeParams(id, p));
  }

  private static MapSqlParameterSource placeParams(String id, Place p) {
    return Db.params("id", id, "numeroPlace", p.numeroPlace(), "type", p.type(), "zone", p.zone(), "occupantId", p.occupantId(),
        "activite", p.activite(), "telephone", p.telephone(), "dateAttribution", p.dateAttribution(), "tarif", p.tarif(), "periode", p.periode(),
        "statut", p.statut(), "year", p.year());
  }

  /** Verrouille la place jusqu'à la fin de la transaction : deux encaissements simultanés s'attendent. */
  public void verrouillerPlace(String id) {
    db.one("SELECT \"id\" FROM \"MarketPlace\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id));
  }

  // --- Paiements ---------------------------------------------------------------------------------

  public List<Map<String, Object>> paiements(int year) {
    return db.list(SELECT_PAYMENT + FROM_PAYMENT + " WHERE mp.\"year\" = :year" + ORDER_PAYMENT, Db.params("year", year));
  }

  /** Filtre des paiements ; « RETARD » regroupe tout ce qui n'est ni payé, ni en attente, ni annulé. */
  private static String where(String search, String statut, MapSqlParameterSource params) {
    StringBuilder where = new StringBuilder(" WHERE mp.\"year\" = :year");
    if (!search.isEmpty()) {
      where.append(" AND (p.\"numeroPlace\" ILIKE :like OR c.\"nom\" ILIKE :like OR c.\"prenom\" ILIKE :like)");
      params.addValue("like", "%" + Sql.escapeLike(search) + "%");
    }
    if ("RETARD".equals(statut)) where.append(" AND mp.\"statut\" NOT IN ('PAYE', 'EN_ATTENTE', 'ANNULE')");
    else if (statut != null) {
      where.append(" AND mp.\"statut\" = :statut");
      params.addValue("statut", statut);
    }
    return where.toString();
  }

  public List<Map<String, Object>> pagePaiements(int year, String search, String statut, int limit, long offset) {
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    return db.list(SELECT_PAYMENT + FROM_PAYMENT + where(search, statut, params) + ORDER_PAYMENT + " LIMIT :limit OFFSET :offset", params);
  }

  public long compterPaiements(int year, String search, String statut) {
    MapSqlParameterSource params = Db.params("year", year);
    return db.count("SELECT COUNT(*) " + FROM_PAYMENT + where(search, statut, params), params);
  }

  /** Nombre de paiements de l'année par statut (colonnes statut, n). */
  public List<Map<String, Object>> compteParStatut(int year) {
    return db.list("SELECT \"statut\", COUNT(*)::bigint AS \"n\" FROM \"MarketPayment\" WHERE \"year\" = :year GROUP BY \"statut\"", Db.params("year", year));
  }

  /** Les cinq occupants qui ont le plus payé dans l'année. */
  public List<Map<String, Object>> meilleursCommercants(int year) {
    return db.list("""
        SELECT MAX(c."prenom") AS "prenom", MAX(c."nom") AS "nom", MIN(p."activite") AS "activite", MIN(p."numeroPlace") AS "place",
               COUNT(*)::bigint AS "paiements", SUM(mp."montant") AS "montant"
        FROM "MarketPayment" mp
        INNER JOIN "MarketPlace" p ON p."id" = mp."placeId"
        LEFT JOIN "Contribuable" c ON c."id" = p."occupantId"
        WHERE mp."year" = :year AND mp."statut" = 'PAYE' AND p."occupantId" IS NOT NULL
        GROUP BY p."occupantId" ORDER BY "montant" DESC LIMIT 5
        """, Db.params("year", year));
  }

  /** Recettes payées et places distinctes, par mois de paiement (colonnes mois, places, montant). */
  public List<Map<String, Object>> recettesParMois(int year) {
    return db.list("""
        SELECT to_char(date_trunc('month', "datePaiement"), 'YYYY-MM') AS "mois", COUNT(DISTINCT "placeId")::bigint AS "places", SUM("montant") AS "montant"
        FROM "MarketPayment"
        WHERE "year" = :year AND "statut" = 'PAYE' AND "datePaiement" IS NOT NULL
        GROUP BY 1
        """, Db.params("year", year));
  }

  /** Paiements d'une place pour une période et une année, du plus ancien au plus récent (colonnes id, statut). */
  public List<Map<String, Object>> paiementsDeLaPeriode(String placeId, String periode, int year) {
    return db.list("""
        SELECT "id", "statut" FROM "MarketPayment" WHERE "placeId" = :placeId AND "periode" = :periode AND "year" = :year ORDER BY "createdAt" ASC
        """, Db.params("placeId", placeId, "periode", periode, "year", year));
  }

  /** Passe un paiement dû en payé et renvoie la ligne. */
  public Map<String, Object> encaisserDu(Object id, Encaissement e) {
    return db.one("""
        UPDATE "MarketPayment" SET "montant" = :montant, "reference" = :reference, "statut" = 'PAYE', "datePaiement" = :datePaiement, "numeroRecu" = :numeroRecu, "modePaiement" = :modePaiement, "agentId" = :agentId, "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *
        """, Db.params("id", id, "montant", e.montant(), "reference", e.reference(), "datePaiement", e.datePaiement(), "numeroRecu", e.numeroRecu(),
        "modePaiement", e.modePaiement(), "agentId", e.agentId()));
  }

  public Map<String, Object> insererPaiement(String id, String placeId, String periode, String statut, int year, Encaissement e) {
    return db.one("""
        INSERT INTO "MarketPayment" ("id", "placeId", "montant", "reference", "periode", "statut", "datePaiement", "year", "numeroRecu", "modePaiement", "agentId", "createdAt", "updatedAt")
        VALUES (:id, :placeId, :montant, :reference, :periode, :statut, :datePaiement, :year, :numeroRecu, :modePaiement, :agentId, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params("id", id, "placeId", placeId, "montant", e.montant(), "reference", e.reference(), "periode", periode, "statut", statut,
        "datePaiement", e.datePaiement(), "year", year, "numeroRecu", e.numeroRecu(), "modePaiement", e.modePaiement(), "agentId", e.agentId()));
  }

  /** Paiement verrouillé jusqu'à la fin de la transaction (FOR UPDATE), null s'il n'existe pas. */
  public Map<String, Object> verrouillerPaiement(String id) {
    return db.one("SELECT * FROM \"MarketPayment\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id));
  }

  public void annulerPaiement(String id) {
    db.update("UPDATE \"MarketPayment\" SET \"statut\" = 'ANNULE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }

  /** Statut et occupant de chaque place de l'année. */
  public List<Map<String, Object>> placesPourStatistiques(int year) {
    return db.list("SELECT \"statut\", \"occupantId\" FROM \"MarketPlace\" WHERE \"year\" = :year", Db.params("year", year));
  }

  /** Montant, statut et date de chaque paiement de l'année. */
  public List<Map<String, Object>> paiementsPourStatistiques(int year) {
    return db.list("SELECT \"montant\", \"statut\", \"datePaiement\" FROM \"MarketPayment\" WHERE \"year\" = :year", Db.params("year", year));
  }
}

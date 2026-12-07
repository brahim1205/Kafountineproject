package sn.kafountine.gestionmunicipale.modules.marche;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/** Implémentation JDBC de {@link MarcheRepository}. */
@Repository
public class JdbcMarcheRepository implements MarcheRepository {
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

  private final Db db;

  public JdbcMarcheRepository(Db db) {
    this.db = db;
  }

  @Override
  public List<PlaceMarche> places(int year) {
    return db.list(SELECT_PLACE + " WHERE p.\"year\" = :year ORDER BY p.\"numeroPlace\" ASC", Db.params("year", year)).stream()
        .map(PlaceMarche::depuis).toList();
  }

  @Override
  public PlaceMarche place(String id) {
    return PlaceMarche.depuis(db.one(SELECT_PLACE + " WHERE p.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  @Override
  public String idPlaceParNumero(String numeroPlace, int year) {
    Map<String, Object> row = db.one("SELECT \"id\" FROM \"MarketPlace\" WHERE \"numeroPlace\" = :numero AND \"year\" = :year LIMIT 1",
        Db.params("numero", numeroPlace, "year", year));
    return row == null ? null : Db.str(row, "id");
  }

  @Override
  public PlaceMarche insererPlace(String id, Place p) {
    return PlaceMarche.depuis(db.one("""
        INSERT INTO "MarketPlace" ("id", "numeroPlace", "type", "zone", "occupantId", "activite", "telephone", "dateAttribution", "tarif", "periode", "statut", "year", "createdAt", "updatedAt")
        VALUES (:id, :numeroPlace, :type, :zone, :occupantId, :activite, :telephone, :dateAttribution, :tarif, :periode, :statut, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, placeParams(id, p)));
  }

  @Override
  public PlaceMarche modifierPlace(String id, Place p) {
    return PlaceMarche.depuis(db.one("""
        UPDATE "MarketPlace" SET "numeroPlace" = :numeroPlace, "type" = :type, "zone" = :zone, "occupantId" = :occupantId, "activite" = :activite,
          "telephone" = :telephone, "dateAttribution" = :dateAttribution, "tarif" = :tarif, "periode" = :periode, "statut" = :statut, "year" = :year,
          "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *
        """, placeParams(id, p)));
  }

  private static MapSqlParameterSource placeParams(String id, Place p) {
    return Db.params("id", id, "numeroPlace", p.numeroPlace(), "type", p.type(), "zone", p.zone(), "occupantId", p.occupantId(),
        "activite", p.activite(), "telephone", p.telephone(), "dateAttribution", p.dateAttribution(), "tarif", p.tarif(), "periode", p.periode(),
        "statut", p.statut(), "year", p.year());
  }

  @Override
  public void verrouillerPlace(String id) {
    db.one("SELECT \"id\" FROM \"MarketPlace\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id));
  }

  @Override
  public List<PaiementMarche> paiements(int year) {
    return db.list(SELECT_PAYMENT + FROM_PAYMENT + " WHERE mp.\"year\" = :year" + ORDER_PAYMENT, Db.params("year", year)).stream()
        .map(PaiementMarche::avecPlace).toList();
  }

  /** Filtre des paiements ; « RETARD » regroupe tout ce qui n'est ni payé, ni en attente, ni annulé. */
  private static String where(String search, String statut, MapSqlParameterSource params) {
    StringBuilder where = new StringBuilder(" WHERE mp.\"year\" = :year");
    if (!search.isEmpty()) {
      where.append(" AND (p.\"numeroPlace\" ILIKE :like OR c.\"nom\" ILIKE :like OR c.\"prenom\" ILIKE :like)");
      params.addValue("like", Sql.contient(search));
    }
    if ("RETARD".equals(statut)) where.append(" AND mp.\"statut\" NOT IN ('PAYE', 'EN_ATTENTE', 'ANNULE')");
    else if (statut != null) {
      where.append(" AND mp.\"statut\" = :statut");
      params.addValue("statut", statut);
    }
    return where.toString();
  }

  @Override
  public List<PaiementMarche> pagePaiements(int year, String search, String statut, int limit, long offset) {
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    return db.list(SELECT_PAYMENT + FROM_PAYMENT + where(search, statut, params) + ORDER_PAYMENT + " LIMIT :limit OFFSET :offset", params).stream()
        .map(PaiementMarche::avecPlace).toList();
  }

  @Override
  public long compterPaiements(int year, String search, String statut) {
    MapSqlParameterSource params = Db.params("year", year);
    return db.count("SELECT COUNT(*) " + FROM_PAYMENT + where(search, statut, params), params);
  }

  @Override
  public List<CompteStatut> compteParStatut(int year) {
    return db.list("SELECT \"statut\", COUNT(*)::bigint AS \"n\" FROM \"MarketPayment\" WHERE \"year\" = :year GROUP BY \"statut\"", Db.params("year", year))
        .stream().map(r -> new CompteStatut(Db.str(r, "statut"), (long) Db.num(r, "n"))).toList();
  }

  @Override
  public List<Commercant> meilleursCommercants(int year) {
    return db.list("""
        SELECT MAX(c."prenom") AS "prenom", MAX(c."nom") AS "nom", MIN(p."activite") AS "activite", MIN(p."numeroPlace") AS "place",
               COUNT(*)::bigint AS "paiements", SUM(mp."montant") AS "montant"
        FROM "MarketPayment" mp
        INNER JOIN "MarketPlace" p ON p."id" = mp."placeId"
        LEFT JOIN "Contribuable" c ON c."id" = p."occupantId"
        WHERE mp."year" = :year AND mp."statut" = 'PAYE' AND p."occupantId" IS NOT NULL
        GROUP BY p."occupantId" ORDER BY "montant" DESC LIMIT 5
        """, Db.params("year", year)).stream().map(r -> new Commercant(Db.str(r, "prenom"), Db.str(r, "nom"), Db.str(r, "activite"),
        Db.str(r, "place"), (long) Db.num(r, "paiements"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<RecetteMensuelle> recettesParMois(int year) {
    return db.list("""
        SELECT to_char(date_trunc('month', "datePaiement"), 'YYYY-MM') AS "mois", COUNT(DISTINCT "placeId")::bigint AS "places", SUM("montant") AS "montant"
        FROM "MarketPayment"
        WHERE "year" = :year AND "statut" = 'PAYE' AND "datePaiement" IS NOT NULL
        GROUP BY 1
        """, Db.params("year", year)).stream().map(r -> new RecetteMensuelle(Db.str(r, "mois"), (long) Db.num(r, "places"), Db.num(r, "montant"))).toList();
  }

  @Override
  public List<PaiementPeriode> paiementsDeLaPeriode(String placeId, String periode, int year) {
    return db.list("""
        SELECT "id", "statut" FROM "MarketPayment" WHERE "placeId" = :placeId AND "periode" = :periode AND "year" = :year ORDER BY "createdAt" ASC
        """, Db.params("placeId", placeId, "periode", periode, "year", year)).stream()
        .map(r -> new PaiementPeriode(Db.str(r, "id"), Db.str(r, "statut"))).toList();
  }

  @Override
  public PaiementMarche encaisserDu(String id, Encaissement e) {
    return PaiementMarche.depuis(db.one("""
        UPDATE "MarketPayment" SET "montant" = :montant, "reference" = :reference, "statut" = 'PAYE', "datePaiement" = :datePaiement, "numeroRecu" = :numeroRecu, "modePaiement" = :modePaiement, "agentId" = :agentId, "updatedAt" = CURRENT_TIMESTAMP
        WHERE "id" = :id RETURNING *
        """, Db.params("id", id, "montant", e.montant(), "reference", e.reference(), "datePaiement", e.datePaiement(), "numeroRecu", e.numeroRecu(),
        "modePaiement", e.modePaiement(), "agentId", e.agentId())), null);
  }

  @Override
  public PaiementMarche insererPaiement(String id, String placeId, String periode, String statut, int year, Encaissement e) {
    return PaiementMarche.depuis(db.one("""
        INSERT INTO "MarketPayment" ("id", "placeId", "montant", "reference", "periode", "statut", "datePaiement", "year", "numeroRecu", "modePaiement", "agentId", "createdAt", "updatedAt")
        VALUES (:id, :placeId, :montant, :reference, :periode, :statut, :datePaiement, :year, :numeroRecu, :modePaiement, :agentId, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params("id", id, "placeId", placeId, "montant", e.montant(), "reference", e.reference(), "periode", periode, "statut", statut,
        "datePaiement", e.datePaiement(), "year", year, "numeroRecu", e.numeroRecu(), "modePaiement", e.modePaiement(), "agentId", e.agentId())), null);
  }

  @Override
  public PaiementMarche verrouillerPaiement(String id) {
    return PaiementMarche.depuis(db.one("SELECT * FROM \"MarketPayment\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id)), null);
  }

  @Override
  public void annulerPaiement(String id) {
    db.update("UPDATE \"MarketPayment\" SET \"statut\" = 'ANNULE', \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id", Db.params("id", id));
  }

  @Override
  public List<OccupationPlace> placesPourStatistiques(int year) {
    return db.list("SELECT \"statut\", \"occupantId\" FROM \"MarketPlace\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> new OccupationPlace(Db.str(r, "statut"), Db.str(r, "occupantId"))).toList();
  }

  @Override
  public List<PaiementResume> paiementsPourStatistiques(int year) {
    return db.list("SELECT \"montant\", \"statut\", \"datePaiement\" FROM \"MarketPayment\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> new PaiementResume(Db.num(r, "montant"), Db.str(r, "statut"), Db.date(r, "datePaiement"))).toList();
  }
}

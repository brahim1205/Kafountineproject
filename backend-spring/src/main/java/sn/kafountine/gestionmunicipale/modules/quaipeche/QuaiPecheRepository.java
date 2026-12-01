package sn.kafountine.gestionmunicipale.modules.quaipeche;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import sn.kafountine.gestionmunicipale.modules.quaipeche.QuaiPecheService.Collection;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.persistence.Sql;

/**
 * Accès SQL du quai de pêche : pêcheurs ("Fisherman"), embarcations ("FishingBoat"), commissions
 * ("FishCommission"), camions frigorifiques ("RefrigeratedTruck") et expéditions ("ShippingExpedition").
 * Les écritures reçoivent des valeurs déjà validées par le service, nommées comme les colonnes.
 */
@Repository
public class QuaiPecheRepository {
  private static final Map<Collection, String> TABLE = Map.of(
      Collection.pecheurs, "Fisherman", Collection.embarcations, "FishingBoat", Collection.commissions, "FishCommission",
      Collection.camions, "RefrigeratedTruck", Collection.expeditions, "ShippingExpedition");

  private static final String SELECT_FISHERMAN = """
      SELECT f.*, COALESCE((SELECT COUNT(*) FROM "FishingBoat" b WHERE b."pecheurId" = f."id"), 0)::int AS "embarcationsCount",
             COALESCE((SELECT COUNT(*) FROM "FishCommission" c WHERE c."pecheurId" = f."id"), 0)::int AS "commissionsCount"
      FROM "Fisherman" f""";
  private static final String SELECT_BOAT = """
      SELECT b.*, f."nom" AS "pecheurNom", f."prenom" AS "pecheurPrenom", f."telephone" AS "pecheurTelephone", f."nin" AS "pecheurNin"
      FROM "FishingBoat" b LEFT JOIN "Fisherman" f ON f."id" = b."pecheurId\"""";
  private static final String SELECT_COMMISSION = """
      SELECT c.*, f."nom" AS "pecheurNom", f."prenom" AS "pecheurPrenom", f."telephone" AS "pecheurTelephone", f."nin" AS "pecheurNin"
      FROM "FishCommission" c INNER JOIN "Fisherman" f ON f."id" = c."pecheurId\"""";
  private static final String SELECT_TRUCK = """
      SELECT t.*, COALESCE((SELECT COUNT(*) FROM "ShippingExpedition" e WHERE e."camionId" = t."id"), 0)::int AS "expeditionsCount"
      FROM "RefrigeratedTruck" t""";
  private static final String SELECT_EXPEDITION = """
      SELECT e.*, t."immatriculation" AS "camionImmatriculation", t."marque" AS "camionMarque", t."modele" AS "camionModele",
             t."capacite" AS "camionCapacite", t."chauffeur" AS "camionChauffeur", t."telephone" AS "camionTelephone", t."statut" AS "camionStatut",
             x."numero" AS "ticketNumero", x."statut" AS "ticketStatut", x."montant" AS "ticketMontant", x."modePaiement" AS "ticketMode",
             x."service" AS "ticketService", x."createdAt" AS "ticketDate",
             TRIM(COALESCE(k."prenom", '') || ' ' || COALESCE(k."nom", '')) AS "ticketPayeur",
             TRIM(COALESCE(u."prenom", '') || ' ' || COALESCE(u."nom", '')) AS "ticketAgent"
      FROM "ShippingExpedition" e INNER JOIN "RefrigeratedTruck" t ON t."id" = e."camionId"
      LEFT JOIN "Transaction" x ON x."id" = e."transactionId"
      LEFT JOIN "Contribuable" k ON k."id" = x."contribuableId"
      LEFT JOIN "User" u ON u."id" = x."agentId\"""";

  private static final Map<Collection, String> SELECT = Map.of(
      Collection.pecheurs, SELECT_FISHERMAN, Collection.embarcations, SELECT_BOAT, Collection.commissions, SELECT_COMMISSION,
      Collection.camions, SELECT_TRUCK, Collection.expeditions, SELECT_EXPEDITION);
  private static final Map<Collection, String> SEARCH = Map.of(
      Collection.pecheurs, "f.\"nom\" ILIKE :like OR f.\"prenom\" ILIKE :like OR f.\"telephone\" ILIKE :like",
      Collection.embarcations, "b.\"nom\" ILIKE :like OR b.\"immatriculation\" ILIKE :like",
      Collection.commissions, "c.\"numero\" ILIKE :like OR f.\"nom\" ILIKE :like OR f.\"prenom\" ILIKE :like",
      Collection.camions, "t.\"immatriculation\" ILIKE :like OR t.\"marque\" ILIKE :like OR t.\"chauffeur\" ILIKE :like",
      Collection.expeditions, "e.\"numero\" ILIKE :like OR e.\"destination\" ILIKE :like OR t.\"immatriculation\" ILIKE :like");
  private static final Map<Collection, String> ALIAS = Map.of(Collection.pecheurs, "f", Collection.embarcations, "b",
      Collection.commissions, "c", Collection.camions, "t", Collection.expeditions, "e");
  private static final Map<Collection, String> FROM = Map.of(
      Collection.pecheurs, "\"Fisherman\" f",
      Collection.embarcations, "\"FishingBoat\" b",
      Collection.commissions, "\"FishCommission\" c INNER JOIN \"Fisherman\" f ON f.\"id\" = c.\"pecheurId\"",
      Collection.camions, "\"RefrigeratedTruck\" t",
      Collection.expeditions, "\"ShippingExpedition\" e INNER JOIN \"RefrigeratedTruck\" t ON t.\"id\" = e.\"camionId\"");

  private final Db db;

  public QuaiPecheRepository(Db db) {
    this.db = db;
  }

  // --- Lecture -----------------------------------------------------------------------------------

  /** Élément avec ses relations (pêcheur, camion, ticket de taxe), null s'il n'existe pas. */
  public Map<String, Object> parId(Collection collection, String id) {
    return db.one(SELECT.get(collection) + " WHERE " + ALIAS.get(collection) + ".\"id\" = :id LIMIT 1", Db.params("id", id));
  }

  private static String ordre(Collection collection) {
    return collection == Collection.commissions || collection == Collection.expeditions ? "date" : "createdAt";
  }

  private static String where(Collection collection, String search, String statut, MapSqlParameterSource params) {
    String alias = ALIAS.get(collection);
    StringBuilder where = new StringBuilder(" WHERE " + alias + ".\"year\" = :year");
    if (!search.isEmpty()) {
      where.append(" AND (").append(SEARCH.get(collection)).append(")");
      params.addValue("like", "%" + Sql.escapeLike(search) + "%");
    }
    if (statut != null && !statut.isEmpty()) {
      where.append(" AND ").append(alias).append(".\"statut\" = :statut");
      params.addValue("statut", statut);
    }
    return where.toString();
  }

  public List<Map<String, Object>> page(Collection collection, int year, String search, String statut, int limit, long offset) {
    String alias = ALIAS.get(collection);
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    return db.list(SELECT.get(collection) + where(collection, search, statut, params)
        + " ORDER BY " + alias + ".\"" + ordre(collection) + "\" DESC, " + alias + ".\"id\" DESC LIMIT :limit OFFSET :offset", params);
  }

  public long compter(Collection collection, int year, String search, String statut) {
    MapSqlParameterSource params = Db.params("year", year);
    return db.count("SELECT COUNT(*) FROM " + FROM.get(collection) + where(collection, search, statut, params), params);
  }

  /** Nombre d'éléments de l'année par statut (colonnes statut, n). */
  public List<Map<String, Object>> compteParStatut(Collection collection, int year) {
    return db.list("SELECT \"statut\", COUNT(*)::bigint AS \"n\" FROM \"" + TABLE.get(collection) + "\" WHERE \"year\" = :year GROUP BY \"statut\"",
        Db.params("year", year));
  }

  /** Poids total des commissions de l'année. */
  public double poidsCommissions(int year) {
    return db.sum("SELECT COALESCE(SUM(\"poids\"), 0) AS \"total\" FROM \"FishCommission\" WHERE \"year\" = :year", Db.params("year", year));
  }

  /** Taxes de passage réellement payées (tickets) sur les expéditions de l'année. */
  public double taxesDePassagePayees(int year) {
    return db.sum("""
        SELECT COALESCE(SUM(x."montant"), 0) AS "total" FROM "ShippingExpedition" e
        INNER JOIN "Transaction" x ON x."id" = e."transactionId" WHERE e."year" = :year AND x."statut" = 'PAYE'
        """, Db.params("year", year));
  }

  /** Tous les éléments de l'année, les plus récents d'abord. */
  public List<Map<String, Object>> annee(Collection collection, int year) {
    String alias = ALIAS.get(collection);
    return db.list(SELECT.get(collection) + " WHERE " + alias + ".\"year\" = :year ORDER BY " + alias + ".\"" + ordre(collection) + "\" DESC",
        Db.params("year", year));
  }

  public List<Map<String, Object>> commissionsPourStatistiques(int year) {
    return db.list("SELECT \"poids\",\"statut\" FROM \"FishCommission\" WHERE \"year\" = :year", Db.params("year", year));
  }

  public long nombrePecheursActifs(int year) {
    return db.list("SELECT \"id\" FROM \"Fisherman\" WHERE \"year\" = :year AND \"statut\" = 'ACTIF'", Db.params("year", year)).size();
  }

  public long nombreEmbarcations(int year) {
    return db.list("SELECT \"id\" FROM \"FishingBoat\" WHERE \"year\" = :year", Db.params("year", year)).size();
  }

  // --- Taxe de passage ---------------------------------------------------------------------------

  /** Verrouille l'expédition jusqu'à la fin de la transaction : la taxe n'est enregistrée qu'une fois. */
  public void verrouillerExpedition(String id) {
    db.one("SELECT \"id\" FROM \"ShippingExpedition\" WHERE \"id\" = :id FOR UPDATE", Db.params("id", id));
  }

  public boolean contribuableExiste(String id) {
    return db.one("SELECT \"id\" FROM \"Contribuable\" WHERE \"id\" = :id", Db.params("id", id)) != null;
  }

  public void lierTicket(String expeditionId, Object ticketId) {
    db.update("UPDATE \"ShippingExpedition\" SET \"transactionId\" = :ticket, \"updatedAt\" = CURRENT_TIMESTAMP WHERE \"id\" = :id",
        Db.params("ticket", ticketId, "id", expeditionId));
  }

  /** Vrai si une taxe de passage est enregistrée sur l'expédition, ou sur une expédition du camion. */
  public boolean porteUneTaxe(Collection collection, String id) {
    String sql = switch (collection) {
      case expeditions -> "SELECT COUNT(*) FROM \"ShippingExpedition\" WHERE \"id\" = :id AND \"transactionId\" IS NOT NULL";
      case camions -> "SELECT COUNT(*) FROM \"ShippingExpedition\" WHERE \"camionId\" = :id AND \"transactionId\" IS NOT NULL";
      default -> null;
    };
    return sql != null && db.count(sql, Db.params("id", id)) > 0;
  }

  // --- Écritures ---------------------------------------------------------------------------------

  public Map<String, Object> insererPecheur(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "Fisherman" ("id","nom","prenom","telephone","nin","adresse","statut","year","createdAt","updatedAt")
        VALUES (:id, :nom, :prenom, :telephone, :nin, :adresse, :statut, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *, 0::int AS "embarcationsCount", 0::int AS "commissionsCount"
        """, Db.params(v));
  }

  public Map<String, Object> insererEmbarcation(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "FishingBoat" ("id","nom","immatriculation","type","taille","moteur","statut","pecheurId","year","createdAt","updatedAt")
        VALUES (:id, :nom, :immatriculation, :type, :taille, :moteur, :statut, :pecheurId, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING *
        """, Db.params(v));
  }

  /** Nouvelle commission, enregistrée à la date du jour. */
  public Map<String, Object> insererCommission(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "FishCommission" ("id","numero","poids","typePoisson","temperatura","observations","statut","date","pecheurId","year","createdAt","updatedAt")
        VALUES (:id, :numero, :poids, :typePoisson, :temperatura, :observations, 'ENREGISTREE', CURRENT_TIMESTAMP, :pecheurId, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params(v));
  }

  public Map<String, Object> insererCamion(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "RefrigeratedTruck" ("id","immatriculation","marque","modele","capacite","chauffeur","telephone","statut","year","createdAt","updatedAt")
        VALUES (:id, :immatriculation, :marque, :modele, :capacite, :chauffeur, :telephone, :statut, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *, 0::int AS "expeditionsCount"
        """, Db.params(v));
  }

  /** Nouvelle expédition, à la date du jour. */
  public Map<String, Object> insererExpedition(Map<String, Object> v) {
    return db.one("""
        INSERT INTO "ShippingExpedition" ("id","numero","date","poids","destination","montant","statut","observations","camionId","year","createdAt","updatedAt")
        VALUES (:id, :numero, CURRENT_TIMESTAMP, :poids, :destination, :montant, :statut, :observations, :camionId, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params(v));
  }

  public Map<String, Object> modifierPecheur(Map<String, Object> v) {
    return db.one("""
        UPDATE "Fisherman" SET "nom"=:nom,"prenom"=:prenom,"telephone"=:telephone,"nin"=:nin,"adresse"=:adresse,"statut"=:statut,"updatedAt"=CURRENT_TIMESTAMP
        WHERE "id"=:id RETURNING *, 0::int AS "embarcationsCount", 0::int AS "commissionsCount"
        """, Db.params(v));
  }

  public Map<String, Object> modifierEmbarcation(Map<String, Object> v) {
    return db.one("""
        UPDATE "FishingBoat" SET "nom"=:nom,"immatriculation"=:immatriculation,"type"=:type,"taille"=:taille,"moteur"=:moteur,"statut"=:statut,
          "pecheurId"=:pecheurId,"updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *
        """, Db.params(v));
  }

  public Map<String, Object> modifierCommission(Map<String, Object> v) {
    return db.one("""
        UPDATE "FishCommission" SET "poids"=:poids,"typePoisson"=:typePoisson,"temperatura"=:temperatura,"observations"=:observations,"statut"=:statut,
          "updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *
        """, Db.params(v));
  }

  public Map<String, Object> modifierCamion(Map<String, Object> v) {
    return db.one("""
        UPDATE "RefrigeratedTruck" SET "immatriculation"=:immatriculation,"marque"=:marque,"modele"=:modele,"capacite"=:capacite,"chauffeur"=:chauffeur,
          "telephone"=:telephone,"statut"=:statut,"updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *, 0::int AS "expeditionsCount"
        """, Db.params(v));
  }

  public Map<String, Object> modifierExpedition(Map<String, Object> v) {
    return db.one("""
        UPDATE "ShippingExpedition" SET "poids"=:poids,"destination"=:destination,"montant"=:montant,"statut"=:statut,"observations"=:observations,
          "updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *
        """, Db.params(v));
  }

  /** Supprime l'élément ; renvoie 0 s'il n'existait pas. */
  public int supprimer(Collection collection, String id) {
    return db.update("DELETE FROM \"" + TABLE.get(collection) + "\" WHERE \"id\" = :id", Db.params("id", id));
  }
}

package sn.kafountine.gestionmunicipale.modules.quaipeche;

import java.time.Instant;
import java.util.LinkedHashMap;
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
 * Les écritures reçoivent des valeurs déjà validées par le service, nommées comme les colonnes ; les lectures
 * renvoient des éléments typés ({@link Element}).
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

  /** Élément d'une collection du quai, tel qu'il est lu en base avec ses relations. */
  public sealed interface Element permits Pecheur, Embarcation, Commission, Camion, Expedition {}

  /** Pêcheur rappelé dans une embarcation ou une commission. */
  public record Proprietaire(String nom, String prenom, String telephone, String nin) {
    static final Proprietaire AUCUN = new Proprietaire(null, null, null, null);

    static Proprietaire depuis(Map<String, Object> r) {
      return new Proprietaire(Db.str(r, "pecheurNom"), Db.str(r, "pecheurPrenom"), Db.str(r, "pecheurTelephone"), Db.str(r, "pecheurNin"));
    }
  }

  public record Pecheur(String id, String nom, String prenom, String telephone, String nin, String adresse, String statut, Instant createdAt,
      Instant updatedAt, long embarcationsCount, long commissionsCount) implements Element {
    static Pecheur depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Pecheur(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "prenom"), Db.str(r, "telephone"), Db.str(r, "nin"), Db.str(r, "adresse"),
          Db.str(r, "statut"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"), (long) Db.num(r, "embarcationsCount"),
          (long) Db.num(r, "commissionsCount"));
    }

    public Proprietaire commeProprietaire() {
      return new Proprietaire(nom, prenom, telephone, nin);
    }
  }

  public record Embarcation(String id, String nom, String immatriculation, String type, Double taille, String moteur, String statut,
      String pecheurId, Proprietaire pecheur, Instant createdAt, Instant updatedAt) implements Element {
    static Embarcation depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Embarcation(Db.str(r, "id"), Db.str(r, "nom"), Db.str(r, "immatriculation"), Db.str(r, "type"), nombre(r, "taille"),
          Db.str(r, "moteur"), Db.str(r, "statut"), Db.str(r, "pecheurId"), Proprietaire.depuis(r), Db.date(r, "createdAt"),
          Db.date(r, "updatedAt"));
    }

    public Embarcation avecPecheur(Proprietaire p) {
      return new Embarcation(id, nom, immatriculation, type, taille, moteur, statut, pecheurId, p, createdAt, updatedAt);
    }
  }

  public record Commission(String id, String numero, double poids, String typePoisson, Double temperatura, String observations, String statut,
      Instant date, Instant createdAt, Instant updatedAt, String pecheurId, Proprietaire pecheur) implements Element {
    static Commission depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Commission(Db.str(r, "id"), Db.str(r, "numero"), Db.num(r, "poids"), Db.str(r, "typePoisson"), nombre(r, "temperatura"),
          Db.str(r, "observations"), Db.str(r, "statut"), Db.date(r, "date"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"),
          Db.str(r, "pecheurId"), Proprietaire.depuis(r));
    }

    public Commission avecPecheur(Proprietaire p) {
      return new Commission(id, numero, poids, typePoisson, temperatura, observations, statut, date, createdAt, updatedAt, pecheurId, p);
    }
  }

  public record Camion(String id, String immatriculation, String marque, String modele, Double capacite, String chauffeur, String telephone,
      String statut, Instant createdAt, Instant updatedAt, long expeditionsCount) implements Element {
    static Camion depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Camion(Db.str(r, "id"), Db.str(r, "immatriculation"), Db.str(r, "marque"), Db.str(r, "modele"), nombre(r, "capacite"),
          Db.str(r, "chauffeur"), Db.str(r, "telephone"), Db.str(r, "statut"), Db.date(r, "createdAt"), Db.date(r, "updatedAt"),
          (long) Db.num(r, "expeditionsCount"));
    }

    public CamionInfo info() {
      return new CamionInfo(immatriculation, marque, modele, capacite, chauffeur, telephone, statut);
    }
  }

  /** Camion rappelé dans une expédition. */
  public record CamionInfo(String immatriculation, String marque, String modele, Double capacite, String chauffeur, String telephone,
      String statut) {
    static CamionInfo depuis(Map<String, Object> r) {
      return new CamionInfo(Db.str(r, "camionImmatriculation"), Db.str(r, "camionMarque"), Db.str(r, "camionModele"), nombre(r, "camionCapacite"),
          Db.str(r, "camionChauffeur"), Db.str(r, "camionTelephone"), Db.str(r, "camionStatut"));
    }
  }

  /** Ticket de la taxe de passage relié à une expédition. */
  public record TicketTaxe(String transactionId, String numero, String statut, double montant, String modePaiement, String service, Instant date,
      String payeur, String agent) {
    /** Null quand l'expédition n'a pas de ticket. */
    static TicketTaxe depuis(Map<String, Object> r) {
      if (r.get("ticketNumero") == null) return null;
      return new TicketTaxe(Db.str(r, "transactionId"), Db.str(r, "ticketNumero"), Db.str(r, "ticketStatut"), Db.num(r, "ticketMontant"),
          Db.str(r, "ticketMode"), Db.str(r, "ticketService"), Db.date(r, "ticketDate"), Db.str(r, "ticketPayeur"), Db.str(r, "ticketAgent"));
    }
  }

  public record Expedition(String id, String numero, Instant date, double poids, String destination, Double montant, String statut,
      String observations, String camionId, CamionInfo camion, TicketTaxe ticket, Instant createdAt, Instant updatedAt) implements Element {
    static Expedition depuis(Map<String, Object> r) {
      if (r == null) return null;
      return new Expedition(Db.str(r, "id"), Db.str(r, "numero"), Db.date(r, "date"), Db.num(r, "poids"), Db.str(r, "destination"),
          nombre(r, "montant"), Db.str(r, "statut"), Db.str(r, "observations"), Db.str(r, "camionId"), CamionInfo.depuis(r), TicketTaxe.depuis(r),
          Db.date(r, "createdAt"), Db.date(r, "updatedAt"));
    }

    public Expedition avecCamion(CamionInfo c) {
      return new Expedition(id, numero, date, poids, destination, montant, statut, observations, camionId, c, ticket, createdAt, updatedAt);
    }
  }

  public record CommissionResume(double poids, String statut) {}

  private static Double nombre(Map<String, Object> r, String key) {
    return r.get(key) == null ? null : Db.num(r, key);
  }

  private static Element element(Collection collection, Map<String, Object> r) {
    return switch (collection) {
      case pecheurs -> Pecheur.depuis(r);
      case embarcations -> Embarcation.depuis(r);
      case commissions -> Commission.depuis(r);
      case camions -> Camion.depuis(r);
      case expeditions -> Expedition.depuis(r);
    };
  }

  private final Db db;

  public QuaiPecheRepository(Db db) {
    this.db = db;
  }

  // --- Lecture -----------------------------------------------------------------------------------

  /** Élément avec ses relations (pêcheur, camion, ticket de taxe), null s'il n'existe pas. */
  public Element parId(Collection collection, String id) {
    return element(collection, db.one(SELECT.get(collection) + " WHERE " + ALIAS.get(collection) + ".\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public Pecheur pecheur(String id) {
    return Pecheur.depuis(db.one(SELECT_FISHERMAN + " WHERE f.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public Embarcation embarcation(String id) {
    return Embarcation.depuis(db.one(SELECT_BOAT + " WHERE b.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public Commission commission(String id) {
    return Commission.depuis(db.one(SELECT_COMMISSION + " WHERE c.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public Camion camion(String id) {
    return Camion.depuis(db.one(SELECT_TRUCK + " WHERE t.\"id\" = :id LIMIT 1", Db.params("id", id)));
  }

  public Expedition expedition(String id) {
    return Expedition.depuis(db.one(SELECT_EXPEDITION + " WHERE e.\"id\" = :id LIMIT 1", Db.params("id", id)));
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

  public List<Element> page(Collection collection, int year, String search, String statut, int limit, long offset) {
    String alias = ALIAS.get(collection);
    MapSqlParameterSource params = Db.params("year", year, "limit", limit, "offset", offset);
    return db.list(SELECT.get(collection) + where(collection, search, statut, params)
        + " ORDER BY " + alias + ".\"" + ordre(collection) + "\" DESC, " + alias + ".\"id\" DESC LIMIT :limit OFFSET :offset", params)
        .stream().map(r -> element(collection, r)).toList();
  }

  public long compter(Collection collection, int year, String search, String statut) {
    MapSqlParameterSource params = Db.params("year", year);
    return db.count("SELECT COUNT(*) FROM " + FROM.get(collection) + where(collection, search, statut, params), params);
  }

  /** Nombre d'éléments de l'année par statut. */
  public Map<String, Long> compteParStatut(Collection collection, int year) {
    Map<String, Long> counts = new LinkedHashMap<>();
    db.list("SELECT \"statut\", COUNT(*)::bigint AS \"n\" FROM \"" + TABLE.get(collection) + "\" WHERE \"year\" = :year GROUP BY \"statut\"",
        Db.params("year", year)).forEach(r -> counts.put(String.valueOf(r.get("statut")), (long) Db.num(r, "n")));
    return counts;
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
  public List<Element> annee(Collection collection, int year) {
    String alias = ALIAS.get(collection);
    return db.list(SELECT.get(collection) + " WHERE " + alias + ".\"year\" = :year ORDER BY " + alias + ".\"" + ordre(collection) + "\" DESC",
        Db.params("year", year)).stream().map(r -> element(collection, r)).toList();
  }

  public List<CommissionResume> commissionsPourStatistiques(int year) {
    return db.list("SELECT \"poids\",\"statut\" FROM \"FishCommission\" WHERE \"year\" = :year", Db.params("year", year)).stream()
        .map(r -> new CommissionResume(Db.num(r, "poids"), Db.str(r, "statut"))).toList();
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

  public Pecheur insererPecheur(Map<String, Object> v) {
    return Pecheur.depuis(db.one("""
        INSERT INTO "Fisherman" ("id","nom","prenom","telephone","nin","adresse","statut","year","createdAt","updatedAt")
        VALUES (:id, :nom, :prenom, :telephone, :nin, :adresse, :statut, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *, 0::int AS "embarcationsCount", 0::int AS "commissionsCount"
        """, Db.params(v)));
  }

  public Embarcation insererEmbarcation(Map<String, Object> v) {
    return Embarcation.depuis(db.one("""
        INSERT INTO "FishingBoat" ("id","nom","immatriculation","type","taille","moteur","statut","pecheurId","year","createdAt","updatedAt")
        VALUES (:id, :nom, :immatriculation, :type, :taille, :moteur, :statut, :pecheurId, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING *
        """, Db.params(v)));
  }

  /** Nouvelle commission, enregistrée à la date du jour. */
  public Commission insererCommission(Map<String, Object> v) {
    return Commission.depuis(db.one("""
        INSERT INTO "FishCommission" ("id","numero","poids","typePoisson","temperatura","observations","statut","date","pecheurId","year","createdAt","updatedAt")
        VALUES (:id, :numero, :poids, :typePoisson, :temperatura, :observations, 'ENREGISTREE', CURRENT_TIMESTAMP, :pecheurId, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params(v)));
  }

  public Camion insererCamion(Map<String, Object> v) {
    return Camion.depuis(db.one("""
        INSERT INTO "RefrigeratedTruck" ("id","immatriculation","marque","modele","capacite","chauffeur","telephone","statut","year","createdAt","updatedAt")
        VALUES (:id, :immatriculation, :marque, :modele, :capacite, :chauffeur, :telephone, :statut, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *, 0::int AS "expeditionsCount"
        """, Db.params(v)));
  }

  /** Nouvelle expédition, à la date du jour. */
  public Expedition insererExpedition(Map<String, Object> v) {
    return Expedition.depuis(db.one("""
        INSERT INTO "ShippingExpedition" ("id","numero","date","poids","destination","montant","statut","observations","camionId","year","createdAt","updatedAt")
        VALUES (:id, :numero, CURRENT_TIMESTAMP, :poids, :destination, :montant, :statut, :observations, :camionId, :year, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        RETURNING *
        """, Db.params(v)));
  }

  public Pecheur modifierPecheur(Map<String, Object> v) {
    return Pecheur.depuis(db.one("""
        UPDATE "Fisherman" SET "nom"=:nom,"prenom"=:prenom,"telephone"=:telephone,"nin"=:nin,"adresse"=:adresse,"statut"=:statut,"updatedAt"=CURRENT_TIMESTAMP
        WHERE "id"=:id RETURNING *, 0::int AS "embarcationsCount", 0::int AS "commissionsCount"
        """, Db.params(v)));
  }

  public Embarcation modifierEmbarcation(Map<String, Object> v) {
    return Embarcation.depuis(db.one("""
        UPDATE "FishingBoat" SET "nom"=:nom,"immatriculation"=:immatriculation,"type"=:type,"taille"=:taille,"moteur"=:moteur,"statut"=:statut,
          "pecheurId"=:pecheurId,"updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *
        """, Db.params(v)));
  }

  public Commission modifierCommission(Map<String, Object> v) {
    return Commission.depuis(db.one("""
        UPDATE "FishCommission" SET "poids"=:poids,"typePoisson"=:typePoisson,"temperatura"=:temperatura,"observations"=:observations,"statut"=:statut,
          "updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *
        """, Db.params(v)));
  }

  public Camion modifierCamion(Map<String, Object> v) {
    return Camion.depuis(db.one("""
        UPDATE "RefrigeratedTruck" SET "immatriculation"=:immatriculation,"marque"=:marque,"modele"=:modele,"capacite"=:capacite,"chauffeur"=:chauffeur,
          "telephone"=:telephone,"statut"=:statut,"updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *, 0::int AS "expeditionsCount"
        """, Db.params(v)));
  }

  public Expedition modifierExpedition(Map<String, Object> v) {
    return Expedition.depuis(db.one("""
        UPDATE "ShippingExpedition" SET "poids"=:poids,"destination"=:destination,"montant"=:montant,"statut"=:statut,"observations"=:observations,
          "updatedAt"=CURRENT_TIMESTAMP WHERE "id"=:id RETURNING *
        """, Db.params(v)));
  }

  /** Supprime l'élément ; renvoie 0 s'il n'existait pas. */
  public int supprimer(Collection collection, String id) {
    return db.update("DELETE FROM \"" + TABLE.get(collection) + "\" WHERE \"id\" = :id", Db.params("id", id));
  }
}

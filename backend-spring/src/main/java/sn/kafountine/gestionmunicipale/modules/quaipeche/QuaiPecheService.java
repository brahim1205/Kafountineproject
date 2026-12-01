package sn.kafountine.gestionmunicipale.modules.quaipeche;

import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.modules.transactions.TaxCatalog;
import sn.kafountine.gestionmunicipale.modules.transactions.TransactionService;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;
import sn.kafountine.gestionmunicipale.shared.validation.Common;

/** Règles métier du quai de pêche (pêcheurs, embarcations, commissions, camions, expéditions) ; SQL dans {@link QuaiPecheRepository}. */
@Service
public class QuaiPecheService {
  public enum Collection { pecheurs, embarcations, commissions, camions, expeditions }

  private static final Map<Collection, String> NOT_FOUND = Map.of(
      Collection.pecheurs, "Pêcheur introuvable.", Collection.embarcations, "Embarcation introuvable.",
      Collection.commissions, "Commission introuvable.", Collection.camions, "Camion introuvable.", Collection.expeditions, "Expédition introuvable.");
  /** Catégorie du catalogue qui porte la taxe des camions frigorifiques (arrêté du 8 mai 2024, section VI). */
  static final String CATEGORIE_CAMIONS = "stationnement-transport";

  private final QuaiPecheRepository quai;
  private final AuditTrail auditTrail;
  private final NumeroSequence numeros;
  private final TaxCatalog catalog;
  private final TransactionService transactions;

  public QuaiPecheService(QuaiPecheRepository quai, AuditTrail auditTrail, NumeroSequence numeros, TaxCatalog catalog, TransactionService transactions) {
    this.quai = quai;
    this.auditTrail = auditTrail;
    this.numeros = numeros;
    this.catalog = catalog;
    this.transactions = transactions;
  }

  // --- Conversions de QuaiPecheService.ts ---------------------------------------------------------

  private static boolean truthy(Object value) {
    if (value == null) return false;
    if (value instanceof String s) return !s.isEmpty();
    if (value instanceof Number n) return n.doubleValue() != 0 && !Double.isNaN(n.doubleValue());
    if (value instanceof Boolean b) return b;
    return true;
  }

  private static String text(Object value) {
    return truthy(value) ? value.toString().strip() : "";
  }

  private static String optionalText(Object value) {
    return truthy(value) ? value.toString().strip() : null;
  }

  private static Object optionalNumber(Object value) {
    return value == null ? null : value;
  }

  private static String status(Object value, Object fallback) {
    return (truthy(value) ? value.toString() : String.valueOf(fallback)).strip().toUpperCase(Locale.ROOT);
  }

  /** Mise à jour partielle : un champ absent garde sa valeur. */
  private static Object pick(Map<String, Object> input, String key, Object current, Function<Object, Object> parse) {
    return input.containsKey(key) ? parse.apply(input.get(key)) : current;
  }

  private static Map<String, Object> required(Collection collection, Map<String, Object> row) {
    if (row == null) throw AppException.notFound(NOT_FOUND.get(collection));
    return row;
  }

  private void audit(Actor actor, String action, String details) {
    auditTrail.record(actor, action, "Quai de pêche", details, "success");
  }

  // --- Lecture -----------------------------------------------------------------------------------

  private Map<String, Object> findFisherman(String id) {
    return quai.parId(Collection.pecheurs, id);
  }

  private Map<String, Object> findTruck(String id) {
    return quai.parId(Collection.camions, id);
  }

  private Map<String, Object> find(Collection collection, String id) {
    return quai.parId(collection, id);
  }

  private Map<String, Object> view(Collection collection, Map<String, Object> row) {
    return switch (collection) {
      case pecheurs -> fishermanView(row);
      case embarcations -> boatView(row);
      case commissions -> commissionView(row);
      case camions -> truckView(row);
      case expeditions -> expeditionView(row);
    };
  }

  /** Liste paginée avec recherche, compteurs par statut et totaux de toute l'année. */
  public Map<String, Object> page(Collection collection, int year, String search, String statut, Common.Paging paging) {
    List<Map<String, Object>> data = new ArrayList<>();
    for (Map<String, Object> row : quai.page(collection, year, search, statut, paging.limit(), paging.offset())) data.add(view(collection, row));
    long total = quai.compter(collection, year, search, statut);
    Map<String, Object> counts = new LinkedHashMap<>();
    for (Map<String, Object> row : quai.compteParStatut(collection, year)) {
      counts.put(String.valueOf(row.get("statut")), ((Number) row.get("n")).longValue());
    }
    Map<String, Object> meta = paging.meta(total);
    meta.put("counts", counts);
    if (collection == Collection.commissions) {
      meta.put("somme", quai.poidsCommissions(year));
    } else if (collection == Collection.expeditions) {
      // Recettes réelles : les taxes de passage payées (tickets), pas les anciens montants saisis à la main.
      meta.put("somme", quai.taxesDePassagePayees(year));
    }
    return Api.map("data", data, "meta", meta);
  }

  public List<Map<String, Object>> list(Collection collection, int year) {
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : quai.annee(collection, year)) result.add(view(collection, row));
    return result;
  }

  public Map<String, Object> get(Collection collection, String id) {
    return view(collection, required(collection, find(collection, id)));
  }

  public Map<String, Object> stats(int year) {
    List<Map<String, Object>> commissions = quai.commissionsPourStatistiques(year);
    long pecheurs = quai.nombrePecheursActifs(year);
    long embarcations = quai.nombreEmbarcations(year);
    double poids = 0;
    for (Map<String, Object> c : commissions) poids += Db.num(c, "poids");
    return Api.map("totalCommissions", commissions.size(), "totalPoids", poids,
        "commissionsEnAttente", commissions.stream().filter(c -> "ENREGISTREE".equals(c.get("statut"))).count(),
        "totalPecheurs", pecheurs, "totalEmbarcations", embarcations);
  }

  // --- Taxe de passage des camions frigorifiques -----------------------------------------------

  /**
   * Libellé du catalogue pour un passage de camion (arrêté du 8 mai 2024, section VI) : vide ou chargé,
   * puis la tranche de tonnage de la capacité du camion (0 à 1 t, 1 à 10 t, 10 à 20 t, plus de 20 t).
   * Sans capacité connue, le poids chargé sert de référence.
   */
  static String tarifPassage(Double capaciteKg, double poidsKg) {
    boolean charge = poidsKg > 0;
    double reference = capaciteKg != null && capaciteKg > 0 ? capaciteKg : poidsKg;
    if (reference <= 0) {
      throw AppException.validation("Indiquez la capacité du camion (ou le poids chargé) pour calculer la taxe de passage.");
    }
    double tonnes = reference / 1000;
    String tranche = tonnes <= 1 ? "0-1 tonne" : tonnes <= 10 ? "1-10 tonnes" : tonnes <= 20 ? "10-20 tonnes" : "+20 tonnes";
    return "Camions frigorifiques " + (charge ? "charge" : "vide") + " - " + tranche;
  }

  /**
   * Enregistre la taxe de passage d'un camion : un ticket numéroté (reçu, mode de paiement, agent) au tarif
   * officiel, relié à l'expédition. Il compte ensuite dans les recettes, la caisse et les rapports comme
   * tout autre ticket, et ne s'annule qu'avec un motif. Une expédition ne paie qu'une fois.
   */
  @Transactional
  public Map<String, Object> enregistrerPaiement(Actor actor, String expeditionId, String contribuableId, String modePaiement) {
    quai.verrouillerExpedition(expeditionId);
    Map<String, Object> expedition = required(Collection.expeditions, find(Collection.expeditions, expeditionId));
    if ("PAYE".equals(expedition.get("ticketStatut"))) {
      throw AppException.conflict("La taxe de passage de cette expédition est déjà enregistrée (ticket " + expedition.get("ticketNumero") + ").");
    }
    if ("ANNULEE".equals(expedition.get("statut"))) {
      throw AppException.validation("Une expédition annulée ne donne pas lieu à une taxe de passage.");
    }
    if (!quai.contribuableExiste(contribuableId)) {
      throw AppException.notFound("Contribuable introuvable.");
    }
    Object capacite = expedition.get("camionCapacite");
    String service = tarifPassage(capacite == null ? null : Db.num(expedition, "camionCapacite"), Db.num(expedition, "poids"));
    double tarif = catalog.listServices(CATEGORIE_CAMIONS).stream()
        .filter(item -> service.equals(item.get("nom")))
        .mapToDouble(item -> ((Number) item.get("tarif")).doubleValue())
        .findFirst()
        .orElseThrow(() -> AppException.validation("Tarif introuvable dans le catalogue : « " + service + " ». Vérifiez les tarifs dans les paramètres."));
    Map<String, Object> ticket = transactions.create(actor, new TransactionService.CreateInput(contribuableId, actor.userId(), CATEGORIE_CAMIONS,
        CATEGORIE_CAMIONS, service, 1, tarif, modePaiement, "PAYE", null));
    quai.lierTicket(expeditionId, ticket.get("id"));
    audit(actor, "Taxe de passage camion", "Expédition " + expedition.get("numero") + " : ticket " + ticket.get("numero")
        + " (" + service + ", " + Js.num(tarif) + " FCFA)");
    return expeditionView(required(Collection.expeditions, find(Collection.expeditions, expeditionId)));
  }

  // --- Écritures ---------------------------------------------------------------------------------

  private static void putOwner(Map<String, Object> row, Map<String, Object> owner) {
    row.put("pecheurNom", owner == null ? null : optionalText(owner.get("nom")));
    row.put("pecheurPrenom", owner == null ? null : optionalText(owner.get("prenom")));
    row.put("pecheurTelephone", owner == null ? null : optionalText(owner.get("telephone")));
    row.put("pecheurNin", owner == null ? null : optionalText(owner.get("nin")));
  }

  private static void putTruck(Map<String, Object> row, Map<String, Object> truck, boolean fromCurrentExpedition) {
    String p = fromCurrentExpedition ? "camion" : "";
    row.put("camionImmatriculation", truck.get(fromCurrentExpedition ? "camionImmatriculation" : "immatriculation"));
    row.put("camionMarque", truck.get(fromCurrentExpedition ? "camionMarque" : "marque"));
    row.put("camionModele", truck.get(fromCurrentExpedition ? "camionModele" : "modele"));
    row.put("camionCapacite", truck.get(fromCurrentExpedition ? "camionCapacite" : "capacite"));
    row.put("camionChauffeur", truck.get(fromCurrentExpedition ? "camionChauffeur" : "chauffeur"));
    row.put("camionTelephone", truck.get(fromCurrentExpedition ? "camionTelephone" : "telephone"));
    row.put("camionStatut", truck.get(fromCurrentExpedition ? "camionStatut" : "statut"));
    if (p.isEmpty()) return;
  }

  @Transactional
  public Map<String, Object> create(Actor actor, Collection collection, Map<String, Object> input) {
    int year = truthy(input.get("year")) ? ((Number) input.get("year")).intValue() : Year.now().getValue();
    switch (collection) {
      case pecheurs -> {
        Map<String, Object> row = quai.insererPecheur(Api.map("id", Db.uuid(), "nom", text(input.get("nom")), "prenom", text(input.get("prenom")), "telephone", optionalText(input.get("telephone")),
            "nin", optionalText(input.get("nin")), "adresse", optionalText(input.get("adresse")), "statut", status(input.get("statut"), "ACTIF"), "year", year));
        audit(actor, "Création pêcheur", "Pêcheur " + row.get("prenom") + " " + row.get("nom") + " créé");
        return fishermanView(row);
      }
      case embarcations -> {
        Object pecheurId = truthy(input.get("pecheurId")) ? input.get("pecheurId").toString() : null;
        Map<String, Object> owner = pecheurId != null ? findFisherman(pecheurId.toString()) : null;
        Map<String, Object> row = quai.insererEmbarcation(Api.map("id", Db.uuid(), "nom", text(input.get("nom")), "immatriculation", text(input.get("immatriculation")).toUpperCase(Locale.ROOT),
            "type", text(input.get("type")), "taille", optionalNumber(input.get("taille")), "moteur", optionalText(input.get("moteur")),
            "statut", status(input.get("statut"), "ACTIF"), "pecheurId", pecheurId, "year", year));
        putOwner(row, owner);
        audit(actor, "Création embarcation", "Embarcation " + row.get("immatriculation") + " créée");
        return boatView(row);
      }
      case commissions -> {
        Map<String, Object> fisherman = required(Collection.pecheurs, findFisherman(text(input.get("pecheurId"))));
        String numero = numeros.next(NumeroSequence.Series.COMMISSION, year);
        Map<String, Object> row = quai.insererCommission(Api.map("id", Db.uuid(), "numero", numero, "poids", input.get("poids") == null ? 0.0 : input.get("poids"),
            "typePoisson", text(input.get("typePoisson")), "temperatura", optionalNumber(input.get("temperatura")),
            "observations", optionalText(input.get("observations")), "pecheurId", fisherman.get("id"), "year", year));
        row.put("pecheurNom", fisherman.get("nom"));
        row.put("pecheurPrenom", fisherman.get("prenom"));
        row.put("pecheurTelephone", fisherman.get("telephone"));
        row.put("pecheurNin", fisherman.get("nin"));
        audit(actor, "Création commission", "Commission " + row.get("numero") + " créée");
        return commissionView(row);
      }
      case camions -> {
        Map<String, Object> row = quai.insererCamion(Api.map("id", Db.uuid(), "immatriculation", text(input.get("immatriculation")).toUpperCase(Locale.ROOT), "marque", text(input.get("marque")),
            "modele", optionalText(input.get("modele")), "capacite", optionalNumber(input.get("capacite")), "chauffeur", optionalText(input.get("chauffeur")),
            "telephone", optionalText(input.get("telephone")), "statut", status(input.get("statut"), "ACTIF"), "year", year));
        audit(actor, "Création camion frigorifique", "Camion " + row.get("immatriculation") + " créé");
        return truckView(row);
      }
      default -> {
        Map<String, Object> truck = required(Collection.camions, findTruck(text(input.get("camionId"))));
        String numero = numeros.next(NumeroSequence.Series.EXPEDITION, year);
        Map<String, Object> row = quai.insererExpedition(Api.map("id", Db.uuid(), "numero", numero, "poids", input.get("poids") == null ? 0.0 : input.get("poids"),
            // Plus de montant saisi à la main : la taxe passe par un ticket (enregistrerPaiement).
            "destination", optionalText(input.get("destination")), "montant", null,
            "statut", status(input.get("statut"), "PLANIFIEE"), "observations", optionalText(input.get("observations")), "camionId", truck.get("id"), "year", year));
        putTruck(row, truck, false);
        audit(actor, "Création expédition", "Expédition " + row.get("numero") + " créée");
        return expeditionView(row);
      }
    }
  }

  @Transactional
  public Map<String, Object> update(Actor actor, Collection collection, String id, Map<String, Object> input) {
    Map<String, Object> current = required(collection, find(collection, id));
    switch (collection) {
      case pecheurs -> {
        Map<String, Object> row = quai.modifierPecheur(Api.map("id", id, "nom", pick(input, "nom", current.get("nom"), QuaiPecheService::text),
            "prenom", pick(input, "prenom", current.get("prenom"), QuaiPecheService::text),
            "telephone", pick(input, "telephone", current.get("telephone"), QuaiPecheService::optionalText),
            "nin", pick(input, "nin", current.get("nin"), QuaiPecheService::optionalText),
            "adresse", pick(input, "adresse", current.get("adresse"), QuaiPecheService::optionalText),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, "ACTIF"))));
        audit(actor, "Mise à jour pêcheur", "Pêcheur " + row.get("prenom") + " " + row.get("nom") + " mis à jour");
        return fishermanView(row);
      }
      case embarcations -> {
        Object pecheurId = pick(input, "pecheurId", current.get("pecheurId"), v -> truthy(v) ? v.toString() : null);
        Map<String, Object> owner = truthy(pecheurId) ? required(Collection.pecheurs, findFisherman(pecheurId.toString())) : null;
        Map<String, Object> row = quai.modifierEmbarcation(Api.map("id", id, "nom", pick(input, "nom", current.get("nom"), QuaiPecheService::text),
            "immatriculation", pick(input, "immatriculation", current.get("immatriculation"), v -> text(v).toUpperCase(Locale.ROOT)),
            "type", pick(input, "type", current.get("type"), QuaiPecheService::text),
            "taille", pick(input, "taille", current.get("taille"), QuaiPecheService::optionalNumber),
            "moteur", pick(input, "moteur", current.get("moteur"), QuaiPecheService::optionalText),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, "ACTIF")), "pecheurId", pecheurId));
        putOwner(row, owner);
        audit(actor, "Mise à jour embarcation", "Embarcation " + row.get("immatriculation") + " mise à jour");
        return boatView(row);
      }
      case commissions -> {
        Map<String, Object> row = quai.modifierCommission(Api.map("id", id, "poids", pick(input, "poids", current.get("poids"), v -> v),
            "typePoisson", pick(input, "typePoisson", current.get("typePoisson"), QuaiPecheService::text),
            "temperatura", pick(input, "temperatura", current.get("temperatura"), v -> v),
            "observations", pick(input, "observations", current.get("observations"), v -> text(v).isEmpty() ? null : text(v)),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, current.get("statut")))));
        for (String key : List.of("pecheurNom", "pecheurPrenom", "pecheurTelephone", "pecheurNin")) row.put(key, current.get(key));
        audit(actor, "Mise à jour commission", "Commission " + row.get("numero") + " mise à jour");
        return commissionView(row);
      }
      case camions -> {
        Map<String, Object> row = quai.modifierCamion(Api.map("id", id, "immatriculation", pick(input, "immatriculation", current.get("immatriculation"), v -> text(v).toUpperCase(Locale.ROOT)),
            "marque", pick(input, "marque", current.get("marque"), QuaiPecheService::text),
            "modele", pick(input, "modele", current.get("modele"), QuaiPecheService::optionalText),
            "capacite", pick(input, "capacite", current.get("capacite"), QuaiPecheService::optionalNumber),
            "chauffeur", pick(input, "chauffeur", current.get("chauffeur"), QuaiPecheService::optionalText),
            "telephone", pick(input, "telephone", current.get("telephone"), QuaiPecheService::optionalText),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, "ACTIF"))));
        audit(actor, "Mise à jour camion", "Camion " + row.get("immatriculation") + " mis à jour");
        return truckView(row);
      }
      default -> {
        Map<String, Object> row = quai.modifierExpedition(Api.map("id", id, "poids", pick(input, "poids", current.get("poids"), v -> v),
            "destination", pick(input, "destination", current.get("destination"), v -> text(v).isEmpty() ? null : text(v)),
            // L'ancien montant saisi reste en historique ; il n'est plus modifiable.
            "montant", current.get("montant"),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, current.get("statut"))),
            "observations", pick(input, "observations", current.get("observations"), v -> text(v).isEmpty() ? null : text(v))));
        audit(actor, "Mise à jour expédition", "Expédition " + row.get("numero") + " mise à jour");
        return expeditionView(required(Collection.expeditions, find(Collection.expeditions, id)));
      }
    }
  }

  @Transactional
  public void delete(Actor actor, Collection collection, String id) {
    // Une taxe de passage enregistrée est une recette : l'expédition (ou le camion) qui la porte reste.
    if (quai.porteUneTaxe(collection, id)) {
      throw AppException.conflict("Impossible de supprimer : une taxe de passage est enregistrée. Annulez le ticket si nécessaire ; la trace reste.");
    }
    if (quai.supprimer(collection, id) == 0) {
      throw AppException.notFound(NOT_FOUND.get(collection));
    }
    auditTrail.record(actor, "Suppression ressource quai", "Quai de pêche", collection.name() + " " + id + " supprimé", "warning");
  }

  // --- Vues --------------------------------------------------------------------------------------

  private static void putIfTruthy(Map<String, Object> view, String key, Object value) {
    if (truthy(value)) view.put(key, value);
  }

  private static String iso(Map<String, Object> row, String key) {
    return JacksonConfig.iso(Db.date(row, key));
  }

  private static Map<String, Object> fishermanView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("nom", row.get("nom"));
    view.put("prenom", row.get("prenom"));
    putIfTruthy(view, "telephone", row.get("telephone"));
    putIfTruthy(view, "nin", row.get("nin"));
    putIfTruthy(view, "adresse", row.get("adresse"));
    view.put("statut", row.get("statut"));
    view.put("createdAt", iso(row, "createdAt"));
    view.put("updatedAt", iso(row, "updatedAt"));
    List<Map<String, Object>> boats = new ArrayList<>();
    for (int i = 0; i < (int) Db.num(row, "embarcationsCount"); i++) boats.add(Api.map("id", row.get("id") + "-boat-" + i));
    view.put("embarcations", boats);
    view.put("_count", Api.map("commissions", (long) Db.num(row, "commissionsCount")));
    return view;
  }

  private static Map<String, Object> person(Map<String, Object> row, boolean defaultEmpty) {
    Map<String, Object> pecheur = new LinkedHashMap<>();
    pecheur.put("id", row.get("pecheurId"));
    pecheur.put("nom", defaultEmpty && !truthy(row.get("pecheurNom")) ? "" : row.get("pecheurNom"));
    pecheur.put("prenom", defaultEmpty && !truthy(row.get("pecheurPrenom")) ? "" : row.get("pecheurPrenom"));
    putIfTruthy(pecheur, "telephone", row.get("pecheurTelephone"));
    putIfTruthy(pecheur, "nin", row.get("pecheurNin"));
    pecheur.put("statut", "ACTIF");
    pecheur.put("createdAt", iso(row, "createdAt"));
    pecheur.put("updatedAt", iso(row, "updatedAt"));
    return pecheur;
  }

  private static Map<String, Object> boatView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("nom", row.get("nom"));
    view.put("immatriculation", row.get("immatriculation"));
    view.put("type", row.get("type"));
    if (row.get("taille") != null) view.put("taille", Db.num(row, "taille"));
    putIfTruthy(view, "moteur", row.get("moteur"));
    view.put("statut", row.get("statut"));
    putIfTruthy(view, "pecheurId", row.get("pecheurId"));
    if (truthy(row.get("pecheurId"))) view.put("pecheur", person(row, true));
    view.put("createdAt", iso(row, "createdAt"));
    view.put("updatedAt", iso(row, "updatedAt"));
    return view;
  }

  private static Map<String, Object> commissionView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("numero", row.get("numero"));
    view.put("poids", Db.num(row, "poids"));
    view.put("typePoisson", row.get("typePoisson"));
    if (row.get("temperatura") != null) view.put("temperatura", Db.num(row, "temperatura"));
    putIfTruthy(view, "observations", row.get("observations"));
    view.put("statut", row.get("statut"));
    view.put("date", iso(row, "date"));
    view.put("createdAt", iso(row, "createdAt"));
    view.put("updatedAt", iso(row, "updatedAt"));
    view.put("pecheurId", row.get("pecheurId"));
    view.put("pecheur", person(row, false));
    return view;
  }

  private static Map<String, Object> truckView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("immatriculation", row.get("immatriculation"));
    view.put("marque", row.get("marque"));
    putIfTruthy(view, "modele", row.get("modele"));
    if (row.get("capacite") != null) view.put("capacite", Db.num(row, "capacite"));
    putIfTruthy(view, "chauffeur", row.get("chauffeur"));
    putIfTruthy(view, "telephone", row.get("telephone"));
    view.put("statut", row.get("statut"));
    view.put("createdAt", iso(row, "createdAt"));
    view.put("updatedAt", iso(row, "updatedAt"));
    view.put("_count", Api.map("expeditions", (long) Db.num(row, "expeditionsCount")));
    return view;
  }

  private static Map<String, Object> expeditionView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("numero", row.get("numero"));
    view.put("date", iso(row, "date"));
    view.put("poids", Db.num(row, "poids"));
    putIfTruthy(view, "destination", row.get("destination"));
    // Montant saisi avant le paiement par ticket : conservé, mais sans valeur de recette.
    if (row.get("montant") != null) view.put("montantSaisi", Db.num(row, "montant"));
    if (row.get("ticketNumero") != null) {
      view.put("paiement", Api.map("transactionId", row.get("transactionId"), "numero", row.get("ticketNumero"), "statut", row.get("ticketStatut"),
          "montant", Db.num(row, "ticketMontant"), "modePaiement", row.get("ticketMode"), "service", row.get("ticketService"),
          "date", iso(row, "ticketDate"), "payeur", row.get("ticketPayeur"), "agent", row.get("ticketAgent")));
    }
    view.put("statut", row.get("statut"));
    putIfTruthy(view, "observations", row.get("observations"));
    view.put("camionId", row.get("camionId"));
    Map<String, Object> camion = new LinkedHashMap<>();
    camion.put("id", row.get("camionId"));
    camion.put("immatriculation", row.get("camionImmatriculation"));
    camion.put("marque", row.get("camionMarque"));
    putIfTruthy(camion, "modele", row.get("camionModele"));
    if (row.get("camionCapacite") != null) camion.put("capacite", Db.num(row, "camionCapacite"));
    putIfTruthy(camion, "chauffeur", row.get("camionChauffeur"));
    putIfTruthy(camion, "telephone", row.get("camionTelephone"));
    camion.put("statut", row.get("camionStatut"));
    camion.put("createdAt", iso(row, "createdAt"));
    camion.put("updatedAt", iso(row, "updatedAt"));
    view.put("camion", camion);
    view.put("createdAt", iso(row, "createdAt"));
    view.put("updatedAt", iso(row, "updatedAt"));
    return view;
  }
}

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
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.validation.Common;

/** Règles métier du quai de pêche (pêcheurs, embarcations, commissions, camions, expéditions) ; SQL dans {@link QuaiPecheRepository}. */
@Service
public class QuaiPecheService {
  public enum Collection { pecheurs, embarcations, commissions, camions, expeditions }

  private static final Map<Collection, String> NOT_FOUND = Map.of(
      Collection.pecheurs, "Pêcheur introuvable.", Collection.embarcations, "Embarcation introuvable.",
      Collection.commissions, "Commission introuvable.", Collection.camions, "Camion introuvable.", Collection.expeditions, "Expédition introuvable.");

  private final QuaiPecheRepository quai;
  private final AuditTrail auditTrail;
  private final NumeroSequence numeros;

  public QuaiPecheService(QuaiPecheRepository quai, AuditTrail auditTrail, NumeroSequence numeros) {
    this.quai = quai;
    this.auditTrail = auditTrail;
    this.numeros = numeros;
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

  /** Liste paginée avec recherche, compteurs par statut et totaux de toute l'année. */
  public record Page(List<QuaiPecheVues.Vue> data, Map<String, Object> meta) {}

  public record Statistiques(int totalCommissions, double totalPoids, long commissionsEnAttente, long totalPecheurs, long totalEmbarcations) {}

  public Page page(Collection collection, int year, String search, String statut, Common.Paging paging) {
    List<QuaiPecheVues.Vue> data = new ArrayList<>();
    for (Map<String, Object> row : quai.page(collection, year, search, statut, paging.limit(), paging.offset())) data.add(QuaiPecheVues.vue(collection, row));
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
    return new Page(data, meta);
  }

  public List<QuaiPecheVues.Vue> list(Collection collection, int year) {
    List<QuaiPecheVues.Vue> result = new ArrayList<>();
    for (Map<String, Object> row : quai.annee(collection, year)) result.add(QuaiPecheVues.vue(collection, row));
    return result;
  }

  public QuaiPecheVues.Vue get(Collection collection, String id) {
    return QuaiPecheVues.vue(collection, required(collection, find(collection, id)));
  }

  public Statistiques stats(int year) {
    List<Map<String, Object>> commissions = quai.commissionsPourStatistiques(year);
    long pecheurs = quai.nombrePecheursActifs(year);
    long embarcations = quai.nombreEmbarcations(year);
    double poids = 0;
    for (Map<String, Object> c : commissions) poids += Db.num(c, "poids");
    return new Statistiques(commissions.size(), poids, commissions.stream().filter(c -> "ENREGISTREE".equals(c.get("statut"))).count(),
        pecheurs, embarcations);
  }

  // --- Écritures ---------------------------------------------------------------------------------

  private static void putOwner(Map<String, Object> row, Map<String, Object> owner) {
    row.put("pecheurNom", owner == null ? null : optionalText(owner.get("nom")));
    row.put("pecheurPrenom", owner == null ? null : optionalText(owner.get("prenom")));
    row.put("pecheurTelephone", owner == null ? null : optionalText(owner.get("telephone")));
    row.put("pecheurNin", owner == null ? null : optionalText(owner.get("nin")));
  }

  /** Champs du camion recopiés dans la ligne d'une expédition qui vient d'être créée. */
  private static void putTruck(Map<String, Object> row, Map<String, Object> truck) {
    row.put("camionImmatriculation", truck.get("immatriculation"));
    row.put("camionMarque", truck.get("marque"));
    row.put("camionModele", truck.get("modele"));
    row.put("camionCapacite", truck.get("capacite"));
    row.put("camionChauffeur", truck.get("chauffeur"));
    row.put("camionTelephone", truck.get("telephone"));
    row.put("camionStatut", truck.get("statut"));
  }

  @Transactional
  public QuaiPecheVues.Vue create(Actor actor, Collection collection, Map<String, Object> input) {
    int year = truthy(input.get("year")) ? ((Number) input.get("year")).intValue() : Year.now().getValue();
    switch (collection) {
      case pecheurs -> {
        Map<String, Object> row = quai.insererPecheur(Api.map("id", Db.uuid(), "nom", text(input.get("nom")), "prenom", text(input.get("prenom")), "telephone", optionalText(input.get("telephone")),
            "nin", optionalText(input.get("nin")), "adresse", optionalText(input.get("adresse")), "statut", status(input.get("statut"), "ACTIF"), "year", year));
        audit(actor, "Création pêcheur", "Pêcheur " + row.get("prenom") + " " + row.get("nom") + " créé");
        return QuaiPecheVues.pecheur(row);
      }
      case embarcations -> {
        Object pecheurId = truthy(input.get("pecheurId")) ? input.get("pecheurId").toString() : null;
        Map<String, Object> owner = pecheurId != null ? findFisherman(pecheurId.toString()) : null;
        Map<String, Object> row = quai.insererEmbarcation(Api.map("id", Db.uuid(), "nom", text(input.get("nom")), "immatriculation", text(input.get("immatriculation")).toUpperCase(Locale.ROOT),
            "type", text(input.get("type")), "taille", optionalNumber(input.get("taille")), "moteur", optionalText(input.get("moteur")),
            "statut", status(input.get("statut"), "ACTIF"), "pecheurId", pecheurId, "year", year));
        putOwner(row, owner);
        audit(actor, "Création embarcation", "Embarcation " + row.get("immatriculation") + " créée");
        return QuaiPecheVues.embarcation(row);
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
        return QuaiPecheVues.commission(row);
      }
      case camions -> {
        Map<String, Object> row = quai.insererCamion(Api.map("id", Db.uuid(), "immatriculation", text(input.get("immatriculation")).toUpperCase(Locale.ROOT), "marque", text(input.get("marque")),
            "modele", optionalText(input.get("modele")), "capacite", optionalNumber(input.get("capacite")), "chauffeur", optionalText(input.get("chauffeur")),
            "telephone", optionalText(input.get("telephone")), "statut", status(input.get("statut"), "ACTIF"), "year", year));
        audit(actor, "Création camion frigorifique", "Camion " + row.get("immatriculation") + " créé");
        return QuaiPecheVues.camion(row);
      }
      default -> {
        Map<String, Object> truck = required(Collection.camions, findTruck(text(input.get("camionId"))));
        String numero = numeros.next(NumeroSequence.Series.EXPEDITION, year);
        Map<String, Object> row = quai.insererExpedition(Api.map("id", Db.uuid(), "numero", numero, "poids", input.get("poids") == null ? 0.0 : input.get("poids"),
            // Plus de montant saisi à la main : la taxe passe par un ticket (enregistrerPaiement).
            "destination", optionalText(input.get("destination")), "montant", null,
            "statut", status(input.get("statut"), "PLANIFIEE"), "observations", optionalText(input.get("observations")), "camionId", truck.get("id"), "year", year));
        putTruck(row, truck);
        audit(actor, "Création expédition", "Expédition " + row.get("numero") + " créée");
        return QuaiPecheVues.expedition(row);
      }
    }
  }

  @Transactional
  public QuaiPecheVues.Vue update(Actor actor, Collection collection, String id, Map<String, Object> input) {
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
        return QuaiPecheVues.pecheur(row);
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
        return QuaiPecheVues.embarcation(row);
      }
      case commissions -> {
        Map<String, Object> row = quai.modifierCommission(Api.map("id", id, "poids", pick(input, "poids", current.get("poids"), v -> v),
            "typePoisson", pick(input, "typePoisson", current.get("typePoisson"), QuaiPecheService::text),
            "temperatura", pick(input, "temperatura", current.get("temperatura"), v -> v),
            "observations", pick(input, "observations", current.get("observations"), v -> text(v).isEmpty() ? null : text(v)),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, current.get("statut")))));
        for (String key : List.of("pecheurNom", "pecheurPrenom", "pecheurTelephone", "pecheurNin")) row.put(key, current.get(key));
        audit(actor, "Mise à jour commission", "Commission " + row.get("numero") + " mise à jour");
        return QuaiPecheVues.commission(row);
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
        return QuaiPecheVues.camion(row);
      }
      default -> {
        Map<String, Object> row = quai.modifierExpedition(Api.map("id", id, "poids", pick(input, "poids", current.get("poids"), v -> v),
            "destination", pick(input, "destination", current.get("destination"), v -> text(v).isEmpty() ? null : text(v)),
            // L'ancien montant saisi reste en historique ; il n'est plus modifiable.
            "montant", current.get("montant"),
            "statut", pick(input, "statut", current.get("statut"), v -> status(v, current.get("statut"))),
            "observations", pick(input, "observations", current.get("observations"), v -> text(v).isEmpty() ? null : text(v))));
        audit(actor, "Mise à jour expédition", "Expédition " + row.get("numero") + " mise à jour");
        return QuaiPecheVues.expedition(required(Collection.expeditions, find(Collection.expeditions, id)));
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
}

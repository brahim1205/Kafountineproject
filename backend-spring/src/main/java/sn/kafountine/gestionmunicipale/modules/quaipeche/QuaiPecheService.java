package sn.kafountine.gestionmunicipale.modules.quaipeche;

import java.time.Year;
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

  // --- Conversions des champs reçus -----------------------------------------------------------------

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  private static String text(String value) {
    return truthy(value) ? value.strip() : "";
  }

  private static String optionalText(String value) {
    return truthy(value) ? value.strip() : null;
  }

  private static String status(String value, String fallback) {
    return (truthy(value) ? value : String.valueOf(fallback)).strip().toUpperCase(Locale.ROOT);
  }

  private static int year(Integer year) {
    return year != null && year != 0 ? year : Year.now().getValue();
  }

  /** Mise à jour partielle : un champ absent (null) garde sa valeur actuelle. */
  private static <T, R> R pick(T value, R current, Function<T, R> parse) {
    return value != null ? parse.apply(value) : current;
  }

  private static <T> T required(Collection collection, T element) {
    if (element == null) throw AppException.notFound(NOT_FOUND.get(collection));
    return element;
  }

  private void audit(Actor actor, String action, String details) {
    auditTrail.record(actor, action, "Quai de pêche", details, "success");
  }

  // --- Lecture -----------------------------------------------------------------------------------

  /** Liste paginée avec recherche, compteurs par statut et totaux de toute l'année. */
  public record Page(List<QuaiPecheVues.Vue> data, Map<String, Object> meta) {}

  public record Statistiques(int totalCommissions, double totalPoids, long commissionsEnAttente, long totalPecheurs, long totalEmbarcations) {}

  public Page page(Collection collection, int year, String search, String statut, Common.Paging paging) {
    List<QuaiPecheVues.Vue> data = quai.page(collection, year, search, statut, paging.limit(), paging.offset()).stream().map(QuaiPecheVues::vue).toList();
    long total = quai.compter(collection, year, search, statut);
    Map<String, Object> meta = paging.meta(total);
    meta.put("counts", quai.compteParStatut(collection, year));
    if (collection == Collection.commissions) {
      meta.put("somme", quai.poidsCommissions(year));
    } else if (collection == Collection.expeditions) {
      // Recettes réelles : les taxes de passage payées (tickets), pas les anciens montants saisis à la main.
      meta.put("somme", quai.taxesDePassagePayees(year));
    }
    return new Page(data, meta);
  }

  public List<QuaiPecheVues.Vue> list(Collection collection, int year) {
    return quai.annee(collection, year).stream().map(QuaiPecheVues::vue).toList();
  }

  public QuaiPecheVues.Vue get(Collection collection, String id) {
    return QuaiPecheVues.vue(required(collection, quai.parId(collection, id)));
  }

  public Statistiques stats(int year) {
    List<QuaiPecheRepository.CommissionResume> commissions = quai.commissionsPourStatistiques(year);
    long pecheurs = quai.nombrePecheursActifs(year);
    long embarcations = quai.nombreEmbarcations(year);
    double poids = 0;
    for (QuaiPecheRepository.CommissionResume c : commissions) poids += c.poids();
    return new Statistiques(commissions.size(), poids, commissions.stream().filter(c -> "ENREGISTREE".equals(c.statut())).count(),
        pecheurs, embarcations);
  }

  // --- Création ----------------------------------------------------------------------------------

  @Transactional
  public QuaiPecheVues.Pecheur creerPecheur(Actor actor, QuaiPecheEntrees.Pecheur in) {
    QuaiPecheRepository.Pecheur row = quai.insererPecheur(Api.map("id", Db.uuid(), "nom", text(in.nom()), "prenom", text(in.prenom()),
        "telephone", optionalText(in.telephone()), "nin", optionalText(in.nin()), "adresse", optionalText(in.adresse()),
        "statut", status(in.statut(), "ACTIF"), "year", year(in.year())));
    audit(actor, "Création pêcheur", "Pêcheur " + row.prenom() + " " + row.nom() + " créé");
    return QuaiPecheVues.pecheur(row);
  }

  /** Pêcheur rappelé dans l'embarcation, ses champs vides ramenés à null. */
  private static QuaiPecheRepository.Proprietaire proprietaire(QuaiPecheRepository.Pecheur owner) {
    return owner == null ? QuaiPecheRepository.Proprietaire.AUCUN
        : new QuaiPecheRepository.Proprietaire(optionalText(owner.nom()), optionalText(owner.prenom()), optionalText(owner.telephone()),
            optionalText(owner.nin()));
  }

  @Transactional
  public QuaiPecheVues.Embarcation creerEmbarcation(Actor actor, QuaiPecheEntrees.Embarcation in) {
    String pecheurId = truthy(in.pecheurId()) ? in.pecheurId() : null;
    QuaiPecheRepository.Pecheur owner = pecheurId != null ? quai.pecheur(pecheurId) : null;
    QuaiPecheRepository.Embarcation row = quai.insererEmbarcation(Api.map("id", Db.uuid(), "nom", text(in.nom()),
        "immatriculation", text(in.immatriculation()).toUpperCase(Locale.ROOT), "type", text(in.type()), "taille", in.taille(),
        "moteur", optionalText(in.moteur()), "statut", status(in.statut(), "ACTIF"), "pecheurId", pecheurId, "year", year(in.year())));
    audit(actor, "Création embarcation", "Embarcation " + row.immatriculation() + " créée");
    return QuaiPecheVues.embarcation(row.avecPecheur(proprietaire(owner)));
  }

  @Transactional
  public QuaiPecheVues.Commission creerCommission(Actor actor, QuaiPecheEntrees.Commission in) {
    QuaiPecheRepository.Pecheur fisherman = required(Collection.pecheurs, quai.pecheur(text(in.pecheurId())));
    int year = year(in.year());
    String numero = numeros.next(NumeroSequence.Series.COMMISSION, year);
    QuaiPecheRepository.Commission row = quai.insererCommission(Api.map("id", Db.uuid(), "numero", numero,
        "poids", in.poids() == null ? 0.0 : in.poids(), "typePoisson", text(in.typePoisson()), "temperatura", in.temperatura(),
        "observations", optionalText(in.observations()), "pecheurId", fisherman.id(), "year", year));
    audit(actor, "Création commission", "Commission " + row.numero() + " créée");
    return QuaiPecheVues.commission(row.avecPecheur(fisherman.commeProprietaire()));
  }

  @Transactional
  public QuaiPecheVues.Camion creerCamion(Actor actor, QuaiPecheEntrees.Camion in) {
    QuaiPecheRepository.Camion row = quai.insererCamion(Api.map("id", Db.uuid(), "immatriculation", text(in.immatriculation()).toUpperCase(Locale.ROOT),
        "marque", text(in.marque()), "modele", optionalText(in.modele()), "capacite", in.capacite(), "chauffeur", optionalText(in.chauffeur()),
        "telephone", optionalText(in.telephone()), "statut", status(in.statut(), "ACTIF"), "year", year(in.year())));
    audit(actor, "Création camion frigorifique", "Camion " + row.immatriculation() + " créé");
    return QuaiPecheVues.camion(row);
  }

  @Transactional
  public QuaiPecheVues.Expedition creerExpedition(Actor actor, QuaiPecheEntrees.Expedition in) {
    QuaiPecheRepository.Camion truck = required(Collection.camions, quai.camion(text(in.camionId())));
    int year = year(in.year());
    String numero = numeros.next(NumeroSequence.Series.EXPEDITION, year);
    QuaiPecheRepository.Expedition row = quai.insererExpedition(Api.map("id", Db.uuid(), "numero", numero, "poids", in.poids() == null ? 0.0 : in.poids(),
        // Plus de montant saisi à la main : la taxe passe par un ticket (TaxePassageService).
        "destination", optionalText(in.destination()), "montant", null,
        "statut", status(in.statut(), "PLANIFIEE"), "observations", optionalText(in.observations()), "camionId", truck.id(), "year", year));
    audit(actor, "Création expédition", "Expédition " + row.numero() + " créée");
    return QuaiPecheVues.expedition(row.avecCamion(truck.info()));
  }

  // --- Mise à jour -------------------------------------------------------------------------------

  @Transactional
  public QuaiPecheVues.Pecheur modifierPecheur(Actor actor, String id, QuaiPecheEntrees.Pecheur in) {
    QuaiPecheRepository.Pecheur current = required(Collection.pecheurs, quai.pecheur(id));
    QuaiPecheRepository.Pecheur row = quai.modifierPecheur(Api.map("id", id, "nom", pick(in.nom(), current.nom(), QuaiPecheService::text),
        "prenom", pick(in.prenom(), current.prenom(), QuaiPecheService::text),
        "telephone", pick(in.telephone(), current.telephone(), QuaiPecheService::optionalText),
        "nin", pick(in.nin(), current.nin(), QuaiPecheService::optionalText),
        "adresse", pick(in.adresse(), current.adresse(), QuaiPecheService::optionalText),
        "statut", pick(in.statut(), current.statut(), v -> status(v, "ACTIF"))));
    audit(actor, "Mise à jour pêcheur", "Pêcheur " + row.prenom() + " " + row.nom() + " mis à jour");
    return QuaiPecheVues.pecheur(row);
  }

  @Transactional
  public QuaiPecheVues.Embarcation modifierEmbarcation(Actor actor, String id, QuaiPecheEntrees.Embarcation in) {
    QuaiPecheRepository.Embarcation current = required(Collection.embarcations, quai.embarcation(id));
    String pecheurId = pick(in.pecheurId(), current.pecheurId(), v -> truthy(v) ? v : null);
    QuaiPecheRepository.Pecheur owner = truthy(pecheurId) ? required(Collection.pecheurs, quai.pecheur(pecheurId)) : null;
    QuaiPecheRepository.Embarcation row = quai.modifierEmbarcation(Api.map("id", id, "nom", pick(in.nom(), current.nom(), QuaiPecheService::text),
        "immatriculation", pick(in.immatriculation(), current.immatriculation(), v -> text(v).toUpperCase(Locale.ROOT)),
        "type", pick(in.type(), current.type(), QuaiPecheService::text),
        "taille", pick(in.taille(), current.taille(), v -> v),
        "moteur", pick(in.moteur(), current.moteur(), QuaiPecheService::optionalText),
        "statut", pick(in.statut(), current.statut(), v -> status(v, "ACTIF")), "pecheurId", pecheurId));
    audit(actor, "Mise à jour embarcation", "Embarcation " + row.immatriculation() + " mise à jour");
    return QuaiPecheVues.embarcation(row.avecPecheur(proprietaire(owner)));
  }

  @Transactional
  public QuaiPecheVues.Commission modifierCommission(Actor actor, String id, QuaiPecheEntrees.Commission in) {
    QuaiPecheRepository.Commission current = required(Collection.commissions, quai.commission(id));
    QuaiPecheRepository.Commission row = quai.modifierCommission(Api.map("id", id, "poids", pick(in.poids(), current.poids(), v -> v),
        "typePoisson", pick(in.typePoisson(), current.typePoisson(), QuaiPecheService::text),
        "temperatura", pick(in.temperatura(), current.temperatura(), v -> v),
        "observations", pick(in.observations(), current.observations(), QuaiPecheService::optionalText),
        "statut", pick(in.statut(), current.statut(), v -> status(v, current.statut()))));
    audit(actor, "Mise à jour commission", "Commission " + row.numero() + " mise à jour");
    return QuaiPecheVues.commission(row.avecPecheur(current.pecheur()));
  }

  @Transactional
  public QuaiPecheVues.Camion modifierCamion(Actor actor, String id, QuaiPecheEntrees.Camion in) {
    QuaiPecheRepository.Camion current = required(Collection.camions, quai.camion(id));
    QuaiPecheRepository.Camion row = quai.modifierCamion(Api.map("id", id,
        "immatriculation", pick(in.immatriculation(), current.immatriculation(), v -> text(v).toUpperCase(Locale.ROOT)),
        "marque", pick(in.marque(), current.marque(), QuaiPecheService::text),
        "modele", pick(in.modele(), current.modele(), QuaiPecheService::optionalText),
        "capacite", pick(in.capacite(), current.capacite(), v -> v),
        "chauffeur", pick(in.chauffeur(), current.chauffeur(), QuaiPecheService::optionalText),
        "telephone", pick(in.telephone(), current.telephone(), QuaiPecheService::optionalText),
        "statut", pick(in.statut(), current.statut(), v -> status(v, "ACTIF"))));
    audit(actor, "Mise à jour camion", "Camion " + row.immatriculation() + " mis à jour");
    return QuaiPecheVues.camion(row);
  }

  @Transactional
  public QuaiPecheVues.Expedition modifierExpedition(Actor actor, String id, QuaiPecheEntrees.Expedition in) {
    QuaiPecheRepository.Expedition current = required(Collection.expeditions, quai.expedition(id));
    QuaiPecheRepository.Expedition row = quai.modifierExpedition(Api.map("id", id, "poids", pick(in.poids(), current.poids(), v -> v),
        "destination", pick(in.destination(), current.destination(), QuaiPecheService::optionalText),
        // L'ancien montant saisi reste en historique ; il n'est plus modifiable.
        "montant", current.montant(),
        "statut", pick(in.statut(), current.statut(), v -> status(v, current.statut())),
        "observations", pick(in.observations(), current.observations(), QuaiPecheService::optionalText)));
    audit(actor, "Mise à jour expédition", "Expédition " + row.numero() + " mise à jour");
    return QuaiPecheVues.expedition(required(Collection.expeditions, quai.expedition(id)));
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

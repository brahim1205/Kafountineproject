package sn.kafountine.gestionmunicipale.modules.marche;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseService;
import org.springframework.stereotype.Service;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/** Règles métier des places et paiements du marché ; SQL dans {@link MarcheRepository}. */
@Service
public class MarcheService {
  private final MarcheRepository marche;
  private final ContribuableLookup contribuables;
  private final AuditTrail auditTrail;

  private final CaisseService caisse;
  private final LoyerService loyers;
  private final NumeroSequence numeros;

  public MarcheService(MarcheRepository marche, ContribuableLookup contribuables, AuditTrail auditTrail, CaisseService caisse, NumeroSequence numeros,
      LoyerService loyers) {
    this.loyers = loyers;
    this.numeros = numeros;
    this.caisse = caisse;
    this.marche = marche;
    this.contribuables = contribuables;
    this.auditTrail = auditTrail;
  }

  static String normalizePlaceStatus(String status) {
    String normalized = status.strip().toUpperCase(Locale.ROOT);
    if (normalized.equals("OCCUPEE") || normalized.equals("LIBRE") || normalized.equals("DISPONIBLE")) {
      return normalized.equals("DISPONIBLE") ? "LIBRE" : normalized;
    }
    return "LIBRE";
  }

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  private static String emptyToNull(Object value) {
    return value == null || value.toString().isEmpty() ? null : value.toString();
  }

  public record PagePaiements(List<MarcheVues.Paiement> data, Map<String, Object> meta) {}

  public List<MarcheVues.Place> listPlaces(int year) {
    List<MarcheVues.Place> result = new ArrayList<>();
    for (PlaceMarche place : marche.places(year)) result.add(MarcheVues.place(place));
    return result;
  }

  private PlaceMarche findPlace(String id) {
    return marche.place(id);
  }

  private String findPlaceIdByNumero(String numeroPlace, int year) {
    return marche.idPlaceParNumero(numeroPlace, year);
  }

  private ContribuableLookup.Resume findOccupant(String occupantId) {
    if (occupantId == null || occupantId.isEmpty()) return null;
    ContribuableLookup.Resume occupant = contribuables.findById(occupantId);
    if (occupant == null) throw AppException.notFound("Occupant introuvable.");
    return occupant;
  }

  public record PlaceInput(String numeroPlace, String numero, String type, String zone, String occupantId, boolean occupantProvided, String activite,
      boolean activiteProvided, Double tarif, String periode, String statut, Integer year) {}

  @Transactional
  public MarcheVues.Place createPlace(Actor actor, PlaceInput input) {
    String numeroPlace = (truthy(input.numeroPlace()) ? input.numeroPlace() : truthy(input.numero()) ? input.numero() : "").strip();
    String type = input.type() == null ? "" : input.type().strip();
    String zone = input.zone() == null ? "" : input.zone().strip();
    double tarif = input.tarif() == null ? 0 : input.tarif();
    String periode = (truthy(input.periode()) ? input.periode() : "mensuel").strip();
    String statut = normalizePlaceStatus(truthy(input.statut()) ? input.statut() : "LIBRE");
    String occupantId = truthy(input.occupantId()) ? input.occupantId().strip() : null;
    if (numeroPlace.isEmpty() || type.isEmpty() || zone.isEmpty()) throw AppException.validation("Le numéro, le type et la zone de la place sont requis.");
    if (tarif < 0) throw AppException.validation("Le tarif de la place est invalide.");
    int year = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    if (findPlaceIdByNumero(numeroPlace, year) != null) throw AppException.conflict("Une place avec ce numéro existe déjà pour cette année.");
    ContribuableLookup.Resume occupant = findOccupant(occupantId);
    PlaceMarche place = marche.insererPlace(Db.uuid(), new MarcheRepository.Place(numeroPlace, type, zone, occupantId,
        truthy(input.activite()) ? input.activite().strip() : null, occupant == null ? null : emptyToNull(occupant.telephone()),
        occupantId != null ? Timestamp.from(Instant.now()) : null, tarif, periode, statut, year)).avecOccupant(PlaceMarche.Occupant.de(occupant));
    auditTrail.record(actor, "Création place marché", "Marché", "Place " + place.numeroPlace() + " créée (" + place.type() + ")");
    loyers.genererInterne(place.id());
    return MarcheVues.place(place);
  }

  @Transactional
  public MarcheVues.Place updatePlace(Actor actor, String placeId, PlaceInput input) {
    PlaceMarche existing = findPlace(placeId);
    if (existing == null) throw AppException.notFound("Place de marché introuvable.");
    // Le tarif d'une place fixe ce que l'agent doit encaisser : il ne peut pas le baisser lui-même.
    if ("AGENT".equalsIgnoreCase(actor.role()) && input.tarif() != null && input.tarif().doubleValue() != existing.tarif()) {
      throw AppException.forbidden("Le tarif d'une place existante se modifie par le régisseur.");
    }
    String nextNumero = truthy(input.numeroPlace()) ? input.numeroPlace().strip() : existing.numeroPlace();
    int existingYear = existing.year() == null ? 0 : existing.year();
    int nextYear = input.year() != null && input.year() != 0 ? input.year() : existingYear;
    if (!nextNumero.equals(existing.numeroPlace()) || nextYear != existingYear) {
      String duplicateId = findPlaceIdByNumero(nextNumero, nextYear);
      if (duplicateId != null && !duplicateId.equals(existing.id())) throw AppException.conflict("Une place avec ce numéro existe déjà pour cette année.");
    }
    String occupantId = !input.occupantProvided() ? existing.occupantId()
        : (input.occupantId() == null || input.occupantId().strip().isEmpty() ? null : input.occupantId().strip());
    ContribuableLookup.Resume occupant = findOccupant(occupantId);
    boolean liberee = existing.occupantId() != null && occupantId == null;
    String activite = liberee ? null : !input.activiteProvided() ? existing.activite()
        : (input.activite() == null || input.activite().strip().isEmpty() ? null : input.activite().strip());
    String telephone = liberee ? null : occupant != null && emptyToNull(occupant.telephone()) != null ? occupant.telephone() : existing.telephone();
    Instant dateAttribution = occupantId != null ? (existing.dateAttribution() != null ? existing.dateAttribution() : Instant.now()) : null;
    PlaceMarche place = marche.modifierPlace(placeId, new MarcheRepository.Place(nextNumero,
        truthy(input.type()) ? input.type().strip() : existing.type(), truthy(input.zone()) ? input.zone().strip() : existing.zone(),
        occupantId, activite, telephone, dateAttribution, input.tarif() == null ? existing.tarif() : input.tarif(),
        truthy(input.periode()) ? input.periode().strip() : existing.periode(),
        truthy(input.statut()) ? normalizePlaceStatus(input.statut()) : existing.statut(), nextYear)).avecOccupant(PlaceMarche.Occupant.de(occupant));
    auditTrail.record(actor, "Mise à jour place marché", "Marché", "Place " + place.numeroPlace() + " mise à jour");
    loyers.genererInterne(place.id());
    return MarcheVues.place(place);
  }

  public List<MarcheVues.Paiement> listPayments(int year) {
    List<MarcheVues.Paiement> result = new ArrayList<>();
    for (PaiementMarche p : marche.paiements(year)) result.add(MarcheVues.paiement(p));
    return result;
  }

  /** Paiements paginés, avec les compteurs par statut de toute l'année. */
  public PagePaiements pagePayments(int year, String search, String statut, Common.Paging paging) {
    List<MarcheVues.Paiement> data = new ArrayList<>();
    for (PaiementMarche p : marche.pagePaiements(year, search, statut, paging.limit(), paging.offset())) data.add(MarcheVues.paiement(p));
    long total = marche.compterPaiements(year, search, statut);
    Map<String, Object> counts = new LinkedHashMap<>();
    long paye = 0;
    long attente = 0;
    long retard = 0;
    for (MarcheRepository.CompteStatut row : marche.compteParStatut(year)) {
      long n = row.nombre();
      if ("PAYE".equals(row.statut())) paye += n;
      else if ("EN_ATTENTE".equals(row.statut())) attente += n;
      else if (!"ANNULE".equals(row.statut())) retard += n;
    }
    counts.put("PAYE", paye);
    counts.put("EN_ATTENTE", attente);
    counts.put("RETARD", retard);
    Map<String, Object> meta = paging.meta(total);
    meta.put("counts", counts);
    return new PagePaiements(data, meta);
  }

  /** Agrégats de la page Statistiques, calculés en base. */
  public MarcheVues.Details statsDetails(int year) {
    List<MarcheVues.Commercant> top = new ArrayList<>();
    for (MarcheRepository.Commercant row : marche.meilleursCommercants(year)) {
      String nom = (nz(row.prenom()) + " " + nz(row.nom())).strip();
      top.add(new MarcheVues.Commercant(nom.isEmpty() ? "Inconnu" : nom, row.activite() == null ? "-" : row.activite(), row.place(), row.paiements(),
          row.montant()));
    }
    List<MarcheVues.Mois> mois = new ArrayList<>();
    for (MarcheRepository.RecetteMensuelle row : marche.recettesParMois(year)) mois.add(new MarcheVues.Mois(row.mois(), row.places(), row.montant()));
    return new MarcheVues.Details(top, mois);
  }

  private static String nz(Object value) {
    return value == null ? "" : value.toString();
  }

  public record PaymentInput(String placeId, Double montant, String reference, String periode, String statut, String datePaiement, Integer year, String modePaiement) {}

  @Transactional
  public MarcheVues.Paiement createPayment(Actor actor, PaymentInput input) {
    String placeId = input.placeId() == null ? "" : input.placeId().strip();
    String periode = input.periode() == null ? "" : input.periode().strip();
    double montant = input.montant() == null ? 0 : input.montant();
    String reference = truthy(input.reference()) ? input.reference().strip() : null;
    if (placeId.isEmpty() || periode.isEmpty()) throw AppException.validation("La place et la période de paiement sont requises.");
    if (montant <= 0) throw AppException.validation("Le montant du paiement marché est invalide.");
    // Une même période ne peut pas être encaissée deux fois, même à la même seconde.
    marche.verrouillerPlace(placeId);
    PlaceMarche place = findPlace(placeId);
    if (place == null) throw AppException.notFound("Place de marché introuvable.");
    // Seul un responsable peut encaisser un montant différent du tarif de la place.
    if ("AGENT".equalsIgnoreCase(actor.role()) && place.tarif() > 0 && montant != place.tarif()) {
      throw AppException.validation("Le montant doit correspondre au tarif de la place.");
    }
    int year = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    String statut = truthy(input.statut()) ? input.statut() : "PAYE";
    boolean encaisse = statut.equals("PAYE");
    // La date d'un encaissement est celle du serveur : elle ne se choisit pas.
    Instant datePaiement = encaisse || !truthy(input.datePaiement()) ? Instant.now() : Js.parseDate(input.datePaiement());
    if (datePaiement == null) throw new IllegalArgumentException("Invalid Date");
    if (encaisse) caisse.assertOuverte(actor.userId(), datePaiement);
    String numeroRecu = encaisse ? numeros.next(NumeroSequence.Series.RECU_MARCHE, year) : null;
    String modePaiement = input.modePaiement() == null ? "ESPECE" : input.modePaiement();
    String agentId = encaisse ? actor.userId() : null;
    List<MarcheRepository.PaiementPeriode> existing = marche.paiementsDeLaPeriode(placeId, periode, year).stream()
        .filter(item -> !"ANNULE".equals(item.statut())).toList();
    if (statut.equals("PAYE") && existing.stream().anyMatch(item -> "PAYE".equals(item.statut()))) {
      throw AppException.conflict("La période " + periode + " de la place " + place.numeroPlace() + " est déjà payée.");
    }
    // Un paiement en attente ou en retard pour la même période est encaissé, pas dupliqué.
    MarcheRepository.PaiementPeriode due = statut.equals("PAYE") ? existing.stream().filter(item -> !"PAYE".equals(item.statut())).findFirst().orElse(null) : null;
    MarcheRepository.Encaissement encaissement = new MarcheRepository.Encaissement(montant, reference, datePaiement, numeroRecu, modePaiement, agentId);
    PaiementMarche created = due != null ? marche.encaisserDu(due.id(), encaissement)
        : marche.insererPaiement(Db.uuid(), placeId, periode, statut, year, encaissement);
    auditTrail.record(actor, "Paiement marché", "Marché", "Paiement enregistré pour la place " + place.numeroPlace() + " (" + Js.num(montant) + " FCFA)");
    return MarcheVues.paiement(PaiementMarche.depuisLigne(created, place));
  }

  @Transactional
  public void cancelPayment(Actor actor, String id, String motif) {
    PaiementMarche payment = marche.verrouillerPaiement(id);
    if (payment == null) throw AppException.notFound("Paiement introuvable.");
    if ("ANNULE".equals(payment.statut())) throw AppException.conflict("Ce paiement est déjà annulé.");
    Common.assertRecordYearOpen(payment.year() == null ? 0 : payment.year());
    caisse.assertOuverte(payment.agentId(), payment.datePaiement());
    marche.annulerPaiement(id);
    auditTrail.record(actor, "Annulation paiement marché", "Marché", "Paiement " + payment.periode() + " annulé (" + Js.num(payment.montant()) + " FCFA) : " + motif, "warning");
  }

  public MarcheVues.Statistiques stats(int year) {
    List<MarcheRepository.OccupationPlace> places = marche.placesPourStatistiques(year);
    List<MarcheRepository.PaiementResume> paiements = marche.paiementsPourStatistiques(year);
    long totales = places.size();
    long occupees = places.stream().filter(p -> "OCCUPEE".equals(p.statut())).count();
    double payes = 0;
    double retard = 0;
    long enAttente = 0;
    double payesMois = 0;
    YearMonth courant = YearMonth.now(ZoneOffset.UTC);
    for (MarcheRepository.PaiementResume p : paiements) {
      if ("PAYE".equals(p.statut())) {
        payes += p.montant();
        Instant date = p.datePaiement();
        if (date != null && YearMonth.from(date.atZone(ZoneOffset.UTC)).equals(courant)) payesMois += p.montant();
      }
      else if (!"ANNULE".equals(p.statut())) {
        retard += p.montant();
        enAttente++;
      }
    }
    return new MarcheVues.Statistiques(totales, occupees, Math.max(totales - occupees, 0), payesMois, payes,
        totales > 0 ? Math.round((double) occupees / totales * 100) : 0,
        places.stream().filter(p -> p.occupantId() != null && !p.occupantId().isEmpty()).count(), retard, enAttente);
  }
}

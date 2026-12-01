package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/** Règles métier des motos et de leurs paiements ; SQL dans {@link MotoRepository}. */
@Service
public class MotoService {
  public static final double DROIT_ADHESION = 5000;
  public static final double TARIF_MENSUEL = 2000;
  public static final double PENALITE_RETARD = 10000;
  public static final double AMENDE_POLICE = 25000;
  private static final List<String> PEOPLE = List.of("proprietaireNom", "proprietairePrenom", "proprietaireNin", "proprietaireTelephone",
      "conducteurNom", "conducteurPrenom", "conducteurNin", "conducteurTelephone");
  private static final DateTimeFormatter MONTH_FR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);

  private final MotoRepository motos;
  private final ContribuableLookup contribuables;
  private final AuditTrail auditTrail;
  private final NumeroSequence numeros;

  private final CaisseService caisse;

  public MotoService(MotoRepository motos, ContribuableLookup contribuables, AuditTrail auditTrail, NumeroSequence numeros, CaisseService caisse) {
    this.caisse = caisse;
    this.motos = motos;
    this.contribuables = contribuables;
    this.auditTrail = auditTrail;
    this.numeros = numeros;
  }

  /** La cotisation d'un mois est due en fin de mois ; le retard commence après le 10 du mois suivant. */
  static Instant limiteApres(Instant date) {
    LocalDate month = date.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).plusMonths(1);
    return month.withDayOfMonth(10).atTime(23, 59, 59, 999_000_000).toInstant(ZoneOffset.UTC);
  }

  private static String libelleMois(LocalDate date) {
    return MONTH_FR.format(date);
  }

  /** Le mois couvert par une échéance est celui qui précède sa date limite. */
  private static String moisCouvert(Instant limite) {
    return libelleMois(limite.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).minusMonths(1));
  }

  /** Une moto est en retard dès que son échéance est passée, ou qu'elle a été marquée en retard. */
  public static boolean estEnRetard(Map<String, Object> row, Instant now) {
    Instant prochain = Db.date(row, "prochainPaiement");
    return Boolean.TRUE.equals(row.get("enRetard")) || (prochain != null && prochain.isBefore(now));
  }

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  /** peopleDisplay : le conducteur vaut le propriétaire quand il est absent. */
  private static Map<String, Object> people(Map<String, Object> proprietaire, Map<String, Object> conducteur) {
    Map<String, Object> people = new LinkedHashMap<>();
    people.put("proprietaireNom", proprietaire.get("nom"));
    people.put("proprietairePrenom", proprietaire.get("prenom"));
    people.put("proprietaireNin", proprietaire.get("nin"));
    people.put("proprietaireTelephone", proprietaire.get("telephone"));
    for (String field : List.of("nom", "prenom", "nin", "telephone")) {
      Object own = conducteur == null ? null : conducteur.get(field);
      people.put("conducteur" + Character.toUpperCase(field.charAt(0)) + field.substring(1),
          own != null && !own.toString().isEmpty() ? own : proprietaire.get(field));
    }
    return people;
  }

  private Map<String, Object>[] findPeople(String proprietaireId, String conducteurId) {
    Map<String, Object> proprietaire = contribuables.findById(proprietaireId);
    Map<String, Object> conducteur = truthy(conducteurId) ? contribuables.findById(conducteurId) : null;
    if (proprietaire == null) throw AppException.notFound("Propriétaire introuvable.");
    if (truthy(conducteurId) && conducteur == null) throw AppException.notFound("Conducteur introuvable.");
    @SuppressWarnings("unchecked") Map<String, Object>[] result = new Map[] {proprietaire, conducteur};
    return result;
  }

  private Map<String, Object> findById(String id) {
    return motos.parId(id);
  }

  public List<Map<String, Object>> list(int year, String search, Integer limit) {
    List<Map<String, Object>> filtered = new ArrayList<>();
    for (Map<String, Object> row : motos.annee(year)) {
      if (search.isEmpty()) {
        filtered.add(row);
        continue;
      }
      String haystack = String.join(" ", nz(row.get("matricule")), nz(row.get("marque")), nz(row.get("modele")), nz(row.get("permis")),
          nz(row.get("proprietaireNom")), nz(row.get("proprietairePrenom")), nz(row.get("conducteurNom")), nz(row.get("conducteurPrenom"))).toLowerCase(Locale.ROOT);
      if (haystack.contains(search)) filtered.add(row);
    }
    int count = limit != null && limit > 0 ? Math.min(limit, filtered.size()) : filtered.size();
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : filtered.subList(0, count)) result.add(motoView(row));
    return result;
  }

  /** Statut d'une moto retirée qui a déjà des paiements : elle disparaît des listes, ses reçus restent. */
  public static final String SUPPRIMEE = MotoRepository.STATUT_SUPPRIMEE;

  /** Liste paginée : recherche et retards sont évalués en base, sur toute l'année. */
  public Map<String, Object> page(int year, String search, String etat, Common.Paging paging) {
    List<Map<String, Object>> data = new ArrayList<>();
    for (Map<String, Object> row : motos.page(year, search, etat, paging.limit(), paging.offset())) data.add(motoView(row));
    long total = motos.compter(year, search, etat);
    return Api.map("data", data, "meta", paging.meta(total));
  }

  private static String nz(Object value) {
    return value == null ? "" : value.toString();
  }

  public record MotoInput(String matricule, String marque, String modele, Integer annee, String couleur, boolean couleurProvided, String proprietaireId,
      String conducteurId, boolean conducteurProvided, String permis, boolean permisProvided, String statut, String photo, boolean photoProvided,
      Boolean enRetard, Double montantPenalite, String prochainPaiement, String dernierPaiement, Integer year) {}

  @Transactional
  public Map<String, Object> create(Actor actor, MotoInput input) {
    String matricule = nz(input.matricule()).strip().toUpperCase(Locale.ROOT);
    String marque = nz(input.marque()).strip();
    String modele = nz(input.modele()).strip();
    int annee = input.annee() == null || input.annee() == 0 ? Year.now().getValue() : input.annee();
    String proprietaireId = nz(input.proprietaireId()).strip();
    String conducteurId = truthy(input.conducteurId()) ? input.conducteurId().strip() : proprietaireId;
    String permis = truthy(input.permis()) ? input.permis().strip() : null;
    if (matricule.isEmpty() || marque.isEmpty() || modele.isEmpty() || proprietaireId.isEmpty()) {
      throw AppException.validation("La moto doit avoir un matricule, une marque, un modèle et un propriétaire.");
    }
    if (motos.idParMatricule(matricule) != null) throw AppException.conflict("Ce matricule existe déjà.");
    if (permis != null && motos.idParPermis(permis) != null) throw AppException.conflict("Ce permis existe déjà.");
    Map<String, Object>[] found = findPeople(proprietaireId, conducteurId);
    int motoYear = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    Common.assertOpenYear(motoYear);
    caisse.assertOuverte(actor.userId(), Instant.now());
    Map<String, Object> row = motos.inserer(Db.uuid(), new MotoRepository.Fiche(matricule, marque, modele, annee,
        truthy(input.couleur()) ? input.couleur().strip() : null, proprietaireId, conducteurId.isEmpty() ? null : conducteurId, permis,
        truthy(input.statut()) ? input.statut().strip().toUpperCase(Locale.ROOT) : "ACTIVE", truthy(input.photo()) ? input.photo() : null,
        false, PENALITE_RETARD, limiteApres(Instant.now()), null, motoYear));
    row.putAll(people(found[0], found[1]));
    auditTrail.record(actor, "Enregistrement moto", "Motos", "Moto " + row.get("matricule") + " enregistrée");
    // Le droit d'adhésion est encaissé à l'enregistrement, avec son propre reçu.
    Instant paiementDate = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    Map<String, Object> adhesion = recordPayment(row, "ADHESION", DROIT_ADHESION, null, paiementDate,
        libelleMois(paiementDate.atZone(ZoneOffset.UTC).toLocalDate()), numeros.next(NumeroSequence.Series.RECU_MOTO, motoYear),
        auditTrail.displayName(actor.userId()), motoYear, Db.date(row, "prochainPaiement"), actor.userId(), null);
    auditTrail.record(actor, "Paiement moto", "Motos", "Droit d'adhésion encaissé pour la moto " + row.get("matricule") + " (" + Js.num(DROIT_ADHESION) + " FCFA)");
    Map<String, Object> view = motoView(row);
    view.put("adhesion", paymentView(adhesion));
    return view;
  }

  @Transactional
  public Map<String, Object> update(Actor actor, String motoId, MotoInput input) {
    return update(actor, motoId, input, null);
  }

  /** Déclaration de changement : le nouveau titulaire remplace l'ancien, et le motif est gardé dans l'historique. */
  @Transactional
  public Map<String, Object> changement(Actor actor, String motoId, boolean proprietaire, String personneId, String permis, String motif) {
    MotoInput input = proprietaire
        ? new MotoInput(null, null, null, null, null, false, personneId, null, false, null, false, null, null, false, null, null, null, null, null)
        : new MotoInput(null, null, null, null, null, false, null, personneId, true, permis, permis != null, null, null, false, null, null, null, null, null);
    return update(actor, motoId, input, motif);
  }

  private static String nomComplet(Map<String, Object> personne) {
    if (personne == null) return null;
    String nom = (nz(personne.get("prenom")) + " " + nz(personne.get("nom"))).strip();
    return nom.isEmpty() ? null : nom;
  }

  private void tracerChangement(Actor actor, String motoId, String role, String ancienId, String nouveauId, String motif) {
    if (java.util.Objects.equals(emptyToNull(ancienId), emptyToNull(nouveauId))) return;
    motos.tracerChangement(new MotoRepository.Changement(motoId, role,
        emptyToNull(ancienId), truthy(ancienId) ? nomComplet(contribuables.findById(ancienId)) : null,
        emptyToNull(nouveauId), truthy(nouveauId) ? nomComplet(contribuables.findById(nouveauId)) : null,
        motif == null || motif.isBlank() ? null : motif.strip(), actor.userId(), auditTrail.displayName(actor.userId())));
  }

  public List<Map<String, Object>> historique(String motoId) {
    if (!motos.existe(motoId)) throw AppException.notFound("Moto introuvable.");
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : motos.historique(motoId)) {
      result.add(Api.map("id", row.get("id"), "role", row.get("role"), "ancien", row.get("ancienNom"), "nouveau", row.get("nouveauNom"),
          "motif", row.get("motif"), "par", row.get("parNom"), "date", JacksonConfig.iso(Db.date(row, "createdAt"))));
    }
    return result;
  }

  private Map<String, Object> update(Actor actor, String motoId, MotoInput input, String motif) {
    Map<String, Object> existing = findById(motoId);
    if (existing == null) throw AppException.notFound("Moto introuvable.");
    // Échéance et pénalité font la dette : seul un responsable peut les corriger.
    boolean touche = input.enRetard() != null || input.montantPenalite() != null || input.prochainPaiement() != null || input.dernierPaiement() != null;
    if (touche && "AGENT".equalsIgnoreCase(actor.role())) throw AppException.forbidden("Permissions insuffisantes pour cette action");
    String nextMatricule = truthy(input.matricule()) ? input.matricule().strip().toUpperCase(Locale.ROOT) : Db.str(existing, "matricule");
    if (!nextMatricule.equals(Db.str(existing, "matricule"))) {
      String duplicate = motos.idParMatricule(nextMatricule);
      if (duplicate != null && !duplicate.equals(Db.str(existing, "id"))) throw AppException.conflict("Ce matricule existe déjà.");
    }
    String nextPermis = !input.permisProvided() ? Db.str(existing, "permis") : emptyToNull(nz(input.permis()).strip());
    if (nextPermis != null && !nextPermis.equals(Db.str(existing, "permis"))) {
      String duplicate = motos.idParPermis(nextPermis);
      if (duplicate != null && !duplicate.equals(Db.str(existing, "id"))) throw AppException.conflict("Ce permis existe déjà.");
    }
    String nextProprietaireId = input.proprietaireId() == null ? Db.str(existing, "proprietaireId") : input.proprietaireId().strip();
    String nextConducteurId = !input.conducteurProvided() ? Db.str(existing, "conducteurId") : emptyToNull(nz(input.conducteurId()).strip());
    Map<String, Object>[] found = findPeople(nextProprietaireId, nextConducteurId);
    Object prochain = input.prochainPaiement() == null ? existing.get("prochainPaiement") : date(input.prochainPaiement());
    Object dernier = input.dernierPaiement() == null ? existing.get("dernierPaiement") : date(input.dernierPaiement());
    Map<String, Object> row = motos.modifier(motoId, new MotoRepository.Fiche(nextMatricule,
        truthy(input.marque()) ? input.marque().strip() : existing.get("marque"),
        truthy(input.modele()) ? input.modele().strip() : existing.get("modele"),
        input.annee() == null ? existing.get("annee") : input.annee(),
        !input.couleurProvided() ? existing.get("couleur") : emptyToNull(nz(input.couleur()).strip()),
        nextProprietaireId, nextConducteurId, nextPermis,
        truthy(input.statut()) ? input.statut().strip().toUpperCase(Locale.ROOT) : existing.get("statut"),
        !input.photoProvided() ? existing.get("photo") : emptyToNull(nz(input.photo())),
        input.enRetard() == null ? existing.get("enRetard") : input.enRetard(),
        input.montantPenalite() == null ? existing.get("montantPenalite") : input.montantPenalite(),
        prochain, dernier, input.year() == null ? existing.get("year") : input.year()));
    row.putAll(people(found[0], found[1]));
    tracerChangement(actor, motoId, "PROPRIETAIRE", Db.str(existing, "proprietaireId"), nextProprietaireId, motif);
    tracerChangement(actor, motoId, "CONDUCTEUR", Db.str(existing, "conducteurId"), nextConducteurId, motif);
    auditTrail.record(actor, "Mise à jour moto", "Motos", "Moto " + row.get("matricule") + " mise à jour");
    return motoView(row);
  }

  private static Instant date(String value) {
    Instant instant = Js.parseDate(value);
    if (instant == null) throw new IllegalArgumentException("Invalid Date");
    return instant;
  }

  private static String emptyToNull(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  public Map<String, Object> stats(int year) {
    List<Map<String, Object>> fiches = motos.fichesPourStatistiques(year);
    List<Map<String, Object>> paiements = motos.paiementsPayes(year);
    long total = fiches.size();
    Instant now = Instant.now();
    long enRetard = 0;
    double montantDu = 0;
    double penalites = 0;
    for (Map<String, Object> moto : fiches) {
      if (!estEnRetard(moto, now)) continue;
      enRetard++;
      int mois = moisDus(Db.date(moto, "prochainPaiement"), Boolean.TRUE.equals(moto.get("enRetard")), now);
      montantDu += montantDu(mois);
      penalites += mois * PENALITE_RETARD;
    }
    double recettes = 0;
    double recettesMois = 0;
    long paiementsMois = 0;
    YearMonth courant = YearMonth.from(now.atZone(ZoneOffset.UTC));
    for (Map<String, Object> p : paiements) {
      double montant = Db.num(p, "montant");
      recettes += montant;
      Instant date = Db.date(p, "datePaiement");
      if (date != null && YearMonth.from(date.atZone(ZoneOffset.UTC)).equals(courant)) {
        recettesMois += montant;
        paiementsMois++;
      }
    }
    return Api.map("total", total, "totalMotos", total, "enRetard", enRetard, "paiementsMois", paiementsMois, "recettesMois", recettesMois,
        "recettesAnnee", recettes, "tauxPaiement", total > 0 ? Math.round((double) (total - enRetard) / total * 100) : 0,
        "penalitesEnCours", penalites, "montantEnRetard", montantDu);
  }

  /** Nombre de cotisations échues et non payées : au moins une dès que la moto est en retard. */
  public static int moisDus(Instant echeance, boolean enRetard, Instant now) {
    int mois = 0;
    if (echeance != null) {
      Instant limite = echeance;
      while (limite.isBefore(now) && mois < 120) {
        mois++;
        limite = limiteApres(limite);
      }
    }
    return Math.max(mois, enRetard ? 1 : 0);
  }

  public static double montantDu(int mois) {
    return mois * (TARIF_MENSUEL + PENALITE_RETARD);
  }

  @Transactional
  public void cancelPayment(Actor actor, String id, String motif) {
    Map<String, Object> payment = motos.verrouillerPaiement(id);
    if (payment == null) throw AppException.notFound("Paiement introuvable.");
    if ("ANNULE".equals(payment.get("statut"))) throw AppException.conflict("Ce paiement est déjà annulé.");
    Common.assertRecordYearOpen((int) Db.num(payment, "year"));
    caisse.assertOuverte(Db.str(payment, "agentId"), Db.date(payment, "datePaiement"));
    String motoId = Db.str(payment, "motoId");
    Map<String, Object> moto = motos.verrouiller(motoId);
    if ("COTISATION".equals(payment.get("type"))) {
      List<Map<String, Object>> cotisations = motos.deuxDernieresCotisations(motoId);
      if (!id.equals(Db.str(cotisations.get(0), "id"))) throw AppException.conflict("Annulez d'abord la cotisation la plus récente de cette moto.");
      Instant echeance = Db.date(moto, "prochainPaiement");
      LocalDate precedente = echeance.atZone(ZoneOffset.UTC).toLocalDate().withDayOfMonth(1).minusMonths(1);
      motos.reculerEcheance(motoId, precedente.withDayOfMonth(10).atTime(23, 59, 59, 999_000_000).toInstant(ZoneOffset.UTC),
          cotisations.size() > 1 ? cotisations.get(1).get("datePaiement") : null);
    }
    motos.annulerPaiement(id);
    auditTrail.record(actor, "Annulation paiement moto", "Motos", "Paiement " + (payment.get("numeroRecu") == null ? id : payment.get("numeroRecu")) + " de la moto "
        + moto.get("matricule") + " annulé (" + Js.num(Db.num(payment, "montant")) + " FCFA) : " + motif, "warning");
  }

  public Map<String, Object> configuration() {
    return Api.map("droitAdhesion", DROIT_ADHESION, "tarifMensuel", TARIF_MENSUEL, "penaliteRetard", PENALITE_RETARD, "amendePolice", AMENDE_POLICE);
  }

  public long countPayments(int year) {
    return motos.compterPaiements(year);
  }

  public List<Map<String, Object>> listPayments(int year, Common.Paging paging) {
    List<Map<String, Object>> rows = paging == null ? motos.paiements(year, null, null) : motos.paiements(year, paging.limit(), paging.offset());
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : rows) result.add(paymentView(row));
    return result;
  }

  public record PaymentInput(String motoId, String type, String reference, String mois, Integer year, String modePaiement) {}

  @Transactional
  public Map<String, Object> createPayment(Actor actor, PaymentInput input) {
    String actorName = auditTrail.displayName(actor.userId());
    String motoId = nz(input.motoId()).strip();
    if (motoId.isEmpty()) throw AppException.validation("La moto est requise pour enregistrer un paiement.");
    caisse.assertOuverte(actor.userId(), Instant.now());
    // Deux encaissements simultanés sur la même moto s'exécutent l'un après l'autre.
    motos.verrouiller(motoId);
    Map<String, Object> moto = findById(motoId);
    if (moto == null || SUPPRIMEE.equals(moto.get("statut"))) throw AppException.notFound("Moto introuvable.");
    String type = truthy(input.type()) ? input.type() : "COTISATION";
    boolean cotisation = type.equals("COTISATION");
    Instant paiementDate = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    // Montant fixé par le règlement : jamais fourni par le navigateur.
    double montant = !cotisation ? AMENDE_POLICE
        : TARIF_MENSUEL + (estEnRetard(moto, paiementDate) ? PENALITE_RETARD : 0);
    Instant echeance = Db.date(moto, "prochainPaiement");
    int year = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    // Le numéro du reçu officiel est attribué ici, jamais par le navigateur.
    String numeroRecu = numeros.next(NumeroSequence.Series.RECU_MOTO, year);
    String mois = truthy(input.mois()) ? input.mois().strip()
        : cotisation && echeance != null ? moisCouvert(echeance) : libelleMois(paiementDate.atZone(ZoneOffset.UTC).toLocalDate());
    Map<String, Object> row = recordPayment(moto, type, montant, truthy(input.reference()) ? input.reference().strip() : null, paiementDate, mois,
        numeroRecu, actorName, year, cotisation ? limiteApres(echeance != null ? echeance : paiementDate) : echeance, actor.userId(), input.modePaiement());
    auditTrail.record(actor, "Paiement moto", "Motos", (cotisation ? "Paiement enregistré" : "Amende police enregistrée") + " pour la moto " + moto.get("matricule") + " (" + Js.num(montant) + " FCFA)");
    return paymentView(row);
  }

  /** Seule la cotisation fait avancer l'échéance : adhésion et amende sont des paiements à part. */
  private Map<String, Object> recordPayment(Map<String, Object> moto, String type, double montant, String reference, Instant paiementDate, String mois,
      String numeroRecu, String agent, int year, Instant nextDue, String agentId, String modePaiement) {
    boolean cotisation = type.equals("COTISATION");
    String motoId = Db.str(moto, "id");
    Map<String, Object> row = motos.insererPaiement(new MotoRepository.Paiement(motoId, type, montant, reference, paiementDate, mois, numeroRecu,
        agent, year, agentId, modePaiement == null ? "ESPECE" : modePaiement));
    for (String key : List.of("matricule", "marque", "modele", "annee", "couleur", "proprietaireId", "conducteurId", "permis", "photo", "montantPenalite")) {
      row.put(key, moto.get(key));
    }
    row.put("motoStatut", moto.get("statut"));
    row.put("enRetard", cotisation ? Boolean.FALSE : moto.get("enRetard"));
    row.put("prochainPaiement", nextDue);
    row.put("dernierPaiement", cotisation ? paiementDate : moto.get("dernierPaiement"));
    for (String key : PEOPLE) row.put(key, moto.get(key));
    if (cotisation) {
      motos.avancerEcheance(motoId, paiementDate, nextDue);
    }
    return row;
  }

  private static Object orOwner(Map<String, Object> row, String driverKey, String ownerKey) {
    Object value = row.get(driverKey);
    return value != null && !value.toString().isEmpty() ? value : row.get(ownerKey);
  }

  private static Object orNull(Object value) {
    return value == null || value.toString().isEmpty() ? null : value;
  }

  private static Map<String, Object> motoView(Map<String, Object> row) {
    Instant prochain = Db.date(row, "prochainPaiement");
    Instant dernier = Db.date(row, "dernierPaiement");
    boolean enRetard = estEnRetard(row, Instant.now());
    long joursRetard = enRetard && prochain != null ? Math.max(0, Math.floorDiv(System.currentTimeMillis() - prochain.toEpochMilli(), 86_400_000L)) : 0;
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("matricule", row.get("matricule"));
    view.put("marque", row.get("marque"));
    view.put("modele", row.get("modele"));
    view.put("annee", row.get("annee"));
    view.put("couleur", orNull(row.get("couleur")));
    view.put("proprietaireId", row.get("proprietaireId"));
    view.put("conducteurId", row.get("conducteurId"));
    view.put("permis", orNull(row.get("permis")));
    view.put("statut", row.get("statut"));
    view.put("photo", orNull(row.get("photo")));
    view.put("proprietaire", Api.map("id", row.get("proprietaireId"), "nom", row.get("proprietaireNom"), "prenom", row.get("proprietairePrenom"),
        "nin", row.get("proprietaireNin"), "telephone", row.get("proprietaireTelephone"), "cni", row.get("proprietaireNin")));
    view.put("conducteur", row.get("conducteurId") == null || row.get("conducteurId").toString().isEmpty() ? null
        : Api.map("id", row.get("conducteurId"), "nom", orOwner(row, "conducteurNom", "proprietaireNom"),
            "prenom", orOwner(row, "conducteurPrenom", "proprietairePrenom"), "nin", orOwner(row, "conducteurNin", "proprietaireNin"),
            "telephone", orOwner(row, "conducteurTelephone", "proprietaireTelephone"), "cni", orOwner(row, "conducteurNin", "proprietaireNin")));
    view.put("enRetard", enRetard);
    // Montant fixé par le règlement, quelle que soit la valeur enregistrée sur la moto.
    view.put("montantPenalite", PENALITE_RETARD);
    view.put("prochainPaiement", prochain == null ? null : JacksonConfig.iso(prochain));
    view.put("dernierPaiement", dernier == null ? null : JacksonConfig.iso(dernier));
    view.put("joursRetard", joursRetard);
    // Cotisations échues non payées et somme due (tarif + pénalité par mois), comme dans les statistiques.
    int mois = enRetard ? moisDus(prochain, Boolean.TRUE.equals(row.get("enRetard")), Instant.now()) : 0;
    view.put("moisDus", mois);
    view.put("montantDu", montantDu(mois));
    return view;
  }

  private static Map<String, Object> paymentView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("motoId", row.get("motoId"));
    view.put("type", row.get("type"));
    view.put("montant", Db.num(row, "montant"));
    if (orNull(row.get("reference")) != null) view.put("reference", row.get("reference"));
    view.put("statut", row.get("statut"));
    Instant date = Db.date(row, "datePaiement");
    view.put("datePaiement", date == null ? null : JacksonConfig.iso(date));
    if (orNull(row.get("mois")) != null) view.put("mois", row.get("mois"));
    if (orNull(row.get("numeroRecu")) != null) view.put("numeroRecu", row.get("numeroRecu"));
    view.put("agent", orNull(row.get("agent")) != null ? row.get("agent") : "Agent municipal");
    view.put("modePaiement", row.get("modePaiement") == null ? "ESPECE" : row.get("modePaiement"));
    Map<String, Object> moto = new LinkedHashMap<>(row);
    moto.put("id", row.get("motoId"));
    moto.put("statut", row.get("motoStatut"));
    view.put("moto", motoView(moto));
    return view;
  }

  /**
   * Retire une moto. Sans paiement, la fiche est supprimée ; avec des paiements, elle est seulement retirée
   * (statut SUPPRIMEE) : les reçus déjà enregistrés et leur historique ne sont jamais effacés.
   */
  @Transactional
  public Map<String, Object> delete(Actor actor, String motoId) {
    Map<String, Object> moto = motos.verrouiller(motoId);
    if (moto == null || SUPPRIMEE.equals(moto.get("statut"))) throw AppException.notFound("Moto introuvable.");
    long paiements = motos.compterPaiementsDeLaMoto(motoId);
    String matricule = Db.str(moto, "matricule");
    if (paiements > 0) {
      motos.retirer(motoId);
      auditTrail.record(actor, "Retrait moto", "Motos", "Moto " + matricule + " retirée (" + paiements + " paiement(s) conservé(s))");
      return Api.map("message", "Moto retirée de la liste. Ses paiements déjà enregistrés sont conservés.", "retiree", true);
    }
    motos.supprimer(motoId);
    auditTrail.record(actor, "Suppression moto", "Motos", "Moto " + matricule + " supprimée");
    return Api.map("message", "Moto supprimée.", "retiree", false);
  }
}

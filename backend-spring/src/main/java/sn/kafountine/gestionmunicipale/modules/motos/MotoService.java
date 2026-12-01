package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseService;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;
import sn.kafountine.gestionmunicipale.shared.validation.Common;

/**
 * Fiches des motos : enregistrement, modification, changement de titulaire, retrait et statistiques.
 * Les paiements sont dans {@link MotoPaiementService}, les règles de calcul dans {@link MotoReglement},
 * le SQL dans {@link MotoRepository} et la forme des réponses dans {@link MotoVues}.
 */
@Service
public class MotoService {
  /** Statut d'une moto retirée qui a déjà des paiements : elle disparaît des listes, ses reçus restent. */
  public static final String SUPPRIMEE = MotoRepository.STATUT_SUPPRIMEE;

  public record MotoInput(String matricule, String marque, String modele, Integer annee, String couleur, boolean couleurProvided, String proprietaireId,
      String conducteurId, boolean conducteurProvided, String permis, boolean permisProvided, String statut, String photo, boolean photoProvided,
      Boolean enRetard, Double montantPenalite, String prochainPaiement, String dernierPaiement, Integer year) {}

  public record Page(List<MotoVues.Moto> data, Map<String, Object> meta) {}

  public record Statistiques(long total, long totalMotos, long enRetard, long paiementsMois, double recettesMois, double recettesAnnee,
      long tauxPaiement, double penalitesEnCours, double montantEnRetard) {}

  public record Retrait(String message, boolean retiree) {}

  private final MotoRepository motos;
  private final MotoPaiementService paiements;
  private final ContribuableLookup contribuables;
  private final AuditTrail auditTrail;
  private final NumeroSequence numeros;
  private final CaisseService caisse;

  public MotoService(MotoRepository motos, MotoPaiementService paiements, ContribuableLookup contribuables, AuditTrail auditTrail,
      NumeroSequence numeros, CaisseService caisse) {
    this.motos = motos;
    this.paiements = paiements;
    this.contribuables = contribuables;
    this.auditTrail = auditTrail;
    this.numeros = numeros;
    this.caisse = caisse;
  }

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  private static String nz(Object value) {
    return value == null ? "" : value.toString();
  }

  private static String emptyToNull(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  private static Instant date(String value) {
    Instant instant = Js.parseDate(value);
    if (instant == null) throw new IllegalArgumentException("Invalid Date");
    return instant;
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

  /** Propriétaire (obligatoire) et conducteur (facultatif), qui doivent exister. */
  private Map<String, Object> titulaires(String proprietaireId, String conducteurId) {
    Map<String, Object> proprietaire = contribuables.findById(proprietaireId);
    Map<String, Object> conducteur = truthy(conducteurId) ? contribuables.findById(conducteurId) : null;
    if (proprietaire == null) throw AppException.notFound("Propriétaire introuvable.");
    if (truthy(conducteurId) && conducteur == null) throw AppException.notFound("Conducteur introuvable.");
    return people(proprietaire, conducteur);
  }

  // --- Lecture -----------------------------------------------------------------------------------

  public List<MotoVues.Moto> list(int year, String search, Integer limit) {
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
    Instant now = Instant.now();
    List<MotoVues.Moto> result = new ArrayList<>();
    for (Map<String, Object> row : filtered.subList(0, count)) result.add(MotoVues.moto(row, now));
    return result;
  }

  /** Liste paginée : recherche et retards sont évalués en base, sur toute l'année. */
  public Page page(int year, String search, String etat, Common.Paging paging) {
    Instant now = Instant.now();
    List<MotoVues.Moto> data = new ArrayList<>();
    for (Map<String, Object> row : motos.page(year, search, etat, paging.limit(), paging.offset())) data.add(MotoVues.moto(row, now));
    return new Page(data, paging.meta(motos.compter(year, search, etat)));
  }

  public List<MotoVues.Changement> historique(String motoId) {
    if (!motos.existe(motoId)) throw AppException.notFound("Moto introuvable.");
    List<MotoVues.Changement> result = new ArrayList<>();
    for (Map<String, Object> row : motos.historique(motoId)) result.add(MotoVues.changement(row));
    return result;
  }

  public Statistiques stats(int year) {
    List<Map<String, Object>> fiches = motos.fichesPourStatistiques(year);
    long total = fiches.size();
    Instant now = Instant.now();
    long enRetard = 0;
    double montantDu = 0;
    double penalites = 0;
    for (Map<String, Object> moto : fiches) {
      boolean marquee = Boolean.TRUE.equals(moto.get("enRetard"));
      Instant echeance = Db.date(moto, "prochainPaiement");
      if (!MotoReglement.estEnRetard(marquee, echeance, now)) continue;
      enRetard++;
      int mois = MotoReglement.moisDus(echeance, marquee, now);
      montantDu += MotoReglement.montantDu(mois);
      penalites += mois * MotoReglement.PENALITE_RETARD;
    }
    double recettes = 0;
    double recettesMois = 0;
    long paiementsMois = 0;
    YearMonth courant = YearMonth.from(now.atZone(ZoneOffset.UTC));
    for (Map<String, Object> p : motos.paiementsPayes(year)) {
      double montant = Db.num(p, "montant");
      recettes += montant;
      Instant date = Db.date(p, "datePaiement");
      if (date != null && YearMonth.from(date.atZone(ZoneOffset.UTC)).equals(courant)) {
        recettesMois += montant;
        paiementsMois++;
      }
    }
    return new Statistiques(total, total, enRetard, paiementsMois, recettesMois, recettes,
        total > 0 ? Math.round((double) (total - enRetard) / total * 100) : 0, penalites, montantDu);
  }

  // --- Écritures ---------------------------------------------------------------------------------

  @Transactional
  public MotoVues.Moto create(Actor actor, MotoInput input) {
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
    Map<String, Object> personnes = titulaires(proprietaireId, conducteurId);
    int motoYear = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    Common.assertOpenYear(motoYear);
    caisse.assertOuverte(actor.userId(), Instant.now());
    Map<String, Object> row = motos.inserer(Db.uuid(), new MotoRepository.Fiche(matricule, marque, modele, annee,
        truthy(input.couleur()) ? input.couleur().strip() : null, proprietaireId, conducteurId.isEmpty() ? null : conducteurId, permis,
        truthy(input.statut()) ? input.statut().strip().toUpperCase(Locale.ROOT) : "ACTIVE", truthy(input.photo()) ? input.photo() : null,
        false, MotoReglement.PENALITE_RETARD, MotoReglement.limiteApres(Instant.now()), null, motoYear));
    row.putAll(personnes);
    auditTrail.record(actor, "Enregistrement moto", "Motos", "Moto " + row.get("matricule") + " enregistrée");
    // Le droit d'adhésion est encaissé à l'enregistrement, avec son propre reçu.
    Instant paiementDate = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    Map<String, Object> adhesion = paiements.encaisser(row, "ADHESION", MotoReglement.DROIT_ADHESION, null, paiementDate,
        MotoReglement.libelleMois(paiementDate.atZone(ZoneOffset.UTC).toLocalDate()), numeros.next(NumeroSequence.Series.RECU_MOTO, motoYear),
        auditTrail.displayName(actor.userId()), motoYear, Db.date(row, "prochainPaiement"), actor.userId(), null);
    auditTrail.record(actor, "Paiement moto", "Motos", "Droit d'adhésion encaissé pour la moto " + row.get("matricule") + " ("
        + Js.num(MotoReglement.DROIT_ADHESION) + " FCFA)");
    Instant now = Instant.now();
    return MotoVues.moto(row, now).avecAdhesion(MotoVues.paiement(adhesion, now));
  }

  @Transactional
  public MotoVues.Moto update(Actor actor, String motoId, MotoInput input) {
    return update(actor, motoId, input, null);
  }

  /** Déclaration de changement : le nouveau titulaire remplace l'ancien, et le motif est gardé dans l'historique. */
  @Transactional
  public MotoVues.Moto changement(Actor actor, String motoId, boolean proprietaire, String personneId, String permis, String motif) {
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
    if (Objects.equals(emptyToNull(ancienId), emptyToNull(nouveauId))) return;
    motos.tracerChangement(new MotoRepository.Changement(motoId, role,
        emptyToNull(ancienId), truthy(ancienId) ? nomComplet(contribuables.findById(ancienId)) : null,
        emptyToNull(nouveauId), truthy(nouveauId) ? nomComplet(contribuables.findById(nouveauId)) : null,
        motif == null || motif.isBlank() ? null : motif.strip(), actor.userId(), auditTrail.displayName(actor.userId())));
  }

  private MotoVues.Moto update(Actor actor, String motoId, MotoInput input, String motif) {
    Map<String, Object> existing = motos.parId(motoId);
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
    Map<String, Object> personnes = titulaires(nextProprietaireId, nextConducteurId);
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
    row.putAll(personnes);
    tracerChangement(actor, motoId, "PROPRIETAIRE", Db.str(existing, "proprietaireId"), nextProprietaireId, motif);
    tracerChangement(actor, motoId, "CONDUCTEUR", Db.str(existing, "conducteurId"), nextConducteurId, motif);
    auditTrail.record(actor, "Mise à jour moto", "Motos", "Moto " + row.get("matricule") + " mise à jour");
    return MotoVues.moto(row, Instant.now());
  }

  /**
   * Retire une moto. Sans paiement, la fiche est supprimée ; avec des paiements, elle est seulement retirée
   * (statut SUPPRIMEE) : les reçus déjà enregistrés et leur historique ne sont jamais effacés.
   */
  @Transactional
  public Retrait delete(Actor actor, String motoId) {
    Map<String, Object> moto = motos.verrouiller(motoId);
    if (moto == null || SUPPRIMEE.equals(moto.get("statut"))) throw AppException.notFound("Moto introuvable.");
    long nombrePaiements = motos.compterPaiementsDeLaMoto(motoId);
    String matricule = Db.str(moto, "matricule");
    if (nombrePaiements > 0) {
      motos.retirer(motoId);
      auditTrail.record(actor, "Retrait moto", "Motos", "Moto " + matricule + " retirée (" + nombrePaiements + " paiement(s) conservé(s))");
      return new Retrait("Moto retirée de la liste. Ses paiements déjà enregistrés sont conservés.", true);
    }
    motos.supprimer(motoId);
    auditTrail.record(actor, "Suppression moto", "Motos", "Moto " + matricule + " supprimée");
    return new Retrait("Moto supprimée.", false);
  }
}

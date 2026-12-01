package sn.kafountine.gestionmunicipale.modules.motos;

import java.time.Instant;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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

  /** Propriétaire (obligatoire) et conducteur (facultatif), qui doivent exister. */
  private MotoFiche.Titulaires titulaires(String proprietaireId, String conducteurId) {
    ContribuableLookup.Resume proprietaire = contribuables.findById(proprietaireId);
    ContribuableLookup.Resume conducteur = truthy(conducteurId) ? contribuables.findById(conducteurId) : null;
    if (proprietaire == null) throw AppException.notFound("Propriétaire introuvable.");
    if (truthy(conducteurId) && conducteur == null) throw AppException.notFound("Conducteur introuvable.");
    return MotoFiche.Titulaires.de(proprietaire, conducteur);
  }

  // --- Lecture -----------------------------------------------------------------------------------

  public List<MotoVues.Moto> list(int year, String search, Integer limit) {
    List<MotoFiche> filtered = new ArrayList<>();
    for (MotoFiche f : motos.annee(year)) {
      if (search.isEmpty()) {
        filtered.add(f);
        continue;
      }
      MotoFiche.Titulaires t = f.titulaires();
      String haystack = String.join(" ", nz(f.matricule()), nz(f.marque()), nz(f.modele()), nz(f.permis()),
          nz(t.proprietaireNom()), nz(t.proprietairePrenom()), nz(t.conducteurNom()), nz(t.conducteurPrenom())).toLowerCase(Locale.ROOT);
      if (haystack.contains(search)) filtered.add(f);
    }
    int count = limit != null && limit > 0 ? Math.min(limit, filtered.size()) : filtered.size();
    Instant now = Instant.now();
    List<MotoVues.Moto> result = new ArrayList<>();
    for (MotoFiche f : filtered.subList(0, count)) result.add(MotoVues.moto(f, now));
    return result;
  }

  /** Liste paginée : recherche et retards sont évalués en base, sur toute l'année. */
  public Page page(int year, String search, String etat, Common.Paging paging) {
    Instant now = Instant.now();
    List<MotoVues.Moto> data = new ArrayList<>();
    for (MotoFiche f : motos.page(year, search, etat, paging.limit(), paging.offset())) data.add(MotoVues.moto(f, now));
    return new Page(data, paging.meta(motos.compter(year, search, etat)));
  }

  public List<MotoVues.Changement> historique(String motoId) {
    if (!motos.existe(motoId)) throw AppException.notFound("Moto introuvable.");
    List<MotoVues.Changement> result = new ArrayList<>();
    for (MotoRepository.ChangementTrace c : motos.historique(motoId)) result.add(MotoVues.changement(c));
    return result;
  }

  public Statistiques stats(int year) {
    List<MotoRepository.Echeance> fiches = motos.fichesPourStatistiques(year);
    long total = fiches.size();
    Instant now = Instant.now();
    long enRetard = 0;
    double montantDu = 0;
    double penalites = 0;
    for (MotoRepository.Echeance moto : fiches) {
      boolean marquee = moto.enRetard();
      Instant echeance = moto.prochainPaiement();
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
    for (MotoRepository.Encaisse p : motos.paiementsPayes(year)) {
      double montant = p.montant();
      recettes += montant;
      Instant date = p.datePaiement();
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
    MotoFiche.Titulaires personnes = titulaires(proprietaireId, conducteurId);
    int motoYear = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    Common.assertOpenYear(motoYear);
    caisse.assertOuverte(actor.userId(), Instant.now());
    MotoFiche fiche = motos.inserer(Db.uuid(), new MotoRepository.Fiche(matricule, marque, modele, annee,
        truthy(input.couleur()) ? input.couleur().strip() : null, proprietaireId, conducteurId.isEmpty() ? null : conducteurId, permis,
        truthy(input.statut()) ? input.statut().strip().toUpperCase(Locale.ROOT) : "ACTIVE", truthy(input.photo()) ? input.photo() : null,
        false, MotoReglement.PENALITE_RETARD, MotoReglement.limiteApres(Instant.now()), null, motoYear)).avecTitulaires(personnes);
    auditTrail.record(actor, "Enregistrement moto", "Motos", "Moto " + fiche.matricule() + " enregistrée");
    // Le droit d'adhésion est encaissé à l'enregistrement, avec son propre reçu.
    Instant paiementDate = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    PaiementMoto adhesion = paiements.encaisser(fiche, "ADHESION", MotoReglement.DROIT_ADHESION, null, paiementDate,
        MotoReglement.libelleMois(paiementDate.atZone(ZoneOffset.UTC).toLocalDate()), numeros.next(NumeroSequence.Series.RECU_MOTO, motoYear),
        auditTrail.displayName(actor.userId()), motoYear, fiche.prochainPaiement(), actor.userId(), null);
    auditTrail.record(actor, "Paiement moto", "Motos", "Droit d'adhésion encaissé pour la moto " + fiche.matricule() + " ("
        + Js.num(MotoReglement.DROIT_ADHESION) + " FCFA)");
    Instant now = Instant.now();
    return MotoVues.moto(fiche, now).avecAdhesion(MotoVues.paiement(adhesion, now));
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

  private static String nomComplet(ContribuableLookup.Resume personne) {
    return personne == null ? null : personne.nomComplet();
  }

  private void tracerChangement(Actor actor, String motoId, String role, String ancienId, String nouveauId, String motif) {
    if (Objects.equals(emptyToNull(ancienId), emptyToNull(nouveauId))) return;
    motos.tracerChangement(new MotoRepository.Changement(motoId, role,
        emptyToNull(ancienId), truthy(ancienId) ? nomComplet(contribuables.findById(ancienId)) : null,
        emptyToNull(nouveauId), truthy(nouveauId) ? nomComplet(contribuables.findById(nouveauId)) : null,
        motif == null || motif.isBlank() ? null : motif.strip(), actor.userId(), auditTrail.displayName(actor.userId())));
  }

  private MotoVues.Moto update(Actor actor, String motoId, MotoInput input, String motif) {
    MotoFiche existing = motos.parId(motoId);
    if (existing == null) throw AppException.notFound("Moto introuvable.");
    // Échéance et pénalité font la dette : seul un responsable peut les corriger.
    boolean touche = input.enRetard() != null || input.montantPenalite() != null || input.prochainPaiement() != null || input.dernierPaiement() != null;
    if (touche && "AGENT".equalsIgnoreCase(actor.role())) throw AppException.forbidden("Permissions insuffisantes pour cette action");
    String nextMatricule = truthy(input.matricule()) ? input.matricule().strip().toUpperCase(Locale.ROOT) : existing.matricule();
    if (!nextMatricule.equals(existing.matricule())) {
      String duplicate = motos.idParMatricule(nextMatricule);
      if (duplicate != null && !duplicate.equals(existing.id())) throw AppException.conflict("Ce matricule existe déjà.");
    }
    String nextPermis = !input.permisProvided() ? existing.permis() : emptyToNull(nz(input.permis()).strip());
    if (nextPermis != null && !nextPermis.equals(existing.permis())) {
      String duplicate = motos.idParPermis(nextPermis);
      if (duplicate != null && !duplicate.equals(existing.id())) throw AppException.conflict("Ce permis existe déjà.");
    }
    String nextProprietaireId = input.proprietaireId() == null ? existing.proprietaireId() : input.proprietaireId().strip();
    String nextConducteurId = !input.conducteurProvided() ? existing.conducteurId() : emptyToNull(nz(input.conducteurId()).strip());
    MotoFiche.Titulaires personnes = titulaires(nextProprietaireId, nextConducteurId);
    Instant prochain = input.prochainPaiement() == null ? existing.prochainPaiement() : date(input.prochainPaiement());
    Instant dernier = input.dernierPaiement() == null ? existing.dernierPaiement() : date(input.dernierPaiement());
    MotoFiche fiche = motos.modifier(motoId, new MotoRepository.Fiche(nextMatricule,
        truthy(input.marque()) ? input.marque().strip() : existing.marque(),
        truthy(input.modele()) ? input.modele().strip() : existing.modele(),
        input.annee() == null ? existing.annee() : input.annee(),
        !input.couleurProvided() ? existing.couleur() : emptyToNull(nz(input.couleur()).strip()),
        nextProprietaireId, nextConducteurId, nextPermis,
        truthy(input.statut()) ? input.statut().strip().toUpperCase(Locale.ROOT) : existing.statut(),
        !input.photoProvided() ? existing.photo() : emptyToNull(nz(input.photo())),
        input.enRetard() == null ? existing.enRetard() : input.enRetard(),
        input.montantPenalite() == null ? existing.montantPenalite() : input.montantPenalite(),
        prochain, dernier, input.year() == null ? existing.year() : input.year())).avecTitulaires(personnes);
    tracerChangement(actor, motoId, "PROPRIETAIRE", existing.proprietaireId(), nextProprietaireId, motif);
    tracerChangement(actor, motoId, "CONDUCTEUR", existing.conducteurId(), nextConducteurId, motif);
    auditTrail.record(actor, "Mise à jour moto", "Motos", "Moto " + fiche.matricule() + " mise à jour");
    return MotoVues.moto(fiche, Instant.now());
  }

  /**
   * Retire une moto. Sans paiement, la fiche est supprimée ; avec des paiements, elle est seulement retirée
   * (statut SUPPRIMEE) : les reçus déjà enregistrés et leur historique ne sont jamais effacés.
   */
  @Transactional
  public Retrait delete(Actor actor, String motoId) {
    MotoFiche moto = motos.verrouiller(motoId);
    if (moto == null || SUPPRIMEE.equals(moto.statut())) throw AppException.notFound("Moto introuvable.");
    long nombrePaiements = motos.compterPaiementsDeLaMoto(motoId);
    String matricule = moto.matricule();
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

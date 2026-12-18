package sn.kafountine.gestionmunicipale.modules.formations;

import static sn.kafountine.gestionmunicipale.shared.text.Texte.ouVide;
import static sn.kafountine.gestionmunicipale.shared.text.Texte.rempli;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Formats;
import sn.kafountine.gestionmunicipale.shared.validation.Common;

/** Règles métier des formations et des jeunes ; SQL dans {@link FormationRepository}. */
@Service
public class FormationService {
  private final FormationRepository formations;
  private final AuditTrail auditTrail;

  public FormationService(FormationRepository formations, AuditTrail auditTrail) {
    this.formations = formations;
    this.auditTrail = auditTrail;
  }

  /** Texte saisi sans espaces autour, "" s'il est absent. */
  private static String nz(String value) {
    return ouVide(value).strip();
  }

  static String normalizeStatus(String status) {
    String normalized = status.strip().toUpperCase(Locale.ROOT);
    return List.of("PLANIFIEE", "EN_COURS", "TERMINEE", "ANNULEE").contains(normalized) ? normalized : "PLANIFIEE";
  }

  public List<FormationVues.Formation> listFormations(int year) {
    List<FormationVues.Formation> result = new ArrayList<>();
    for (FormationRepository.Formation f : formations.formations(year)) {
      result.add(FormationVues.formation(f));
    }
    return result;
  }

  private FormationRepository.Formation findProgram(String id) {
    return formations.formation(id);
  }

  private static void assertPeriode(Instant debut, Instant fin) {
    if (fin.isBefore(debut)) throw AppException.validation("La date de fin ne peut pas précéder la date de début.");
  }

  public record FormationInput(String nom, String domaine, String duree, String responsable, Double budget, String dateDebut, String dateFin, String statut, Integer year) {}

  @Transactional
  public FormationVues.Formation createFormation(Actor actor, FormationInput input) {
    String nom = nz(input.nom());
    String domaine = nz(input.domaine());
    String duree = nz(input.duree());
    String responsable = nz(input.responsable());
    double budget = input.budget() == null ? 0 : input.budget();
    Instant dateDebut = Formats.parseDate(input.dateDebut());
    Instant dateFin = Formats.parseDate(input.dateFin());
    String statut = normalizeStatus(rempli(input.statut()) ? input.statut() : "PLANIFIEE");
    if (nom.isEmpty() || domaine.isEmpty() || duree.isEmpty() || responsable.isEmpty() || dateDebut == null || dateFin == null) {
      throw AppException.validation("Les informations de formation sont incomplètes.");
    }
    assertPeriode(dateDebut, dateFin);
    int year = input.year() != null && input.year() != 0 ? input.year() : dateDebut.atZone(ZoneId.systemDefault()).getYear();
    FormationRepository.Formation created = formations.insererFormation(Db.uuid(),
        new FormationRepository.Programme(nom, domaine, duree, responsable, budget, dateDebut, dateFin, statut, year));
    auditTrail.record(actor, "Création formation", "Formations", "Formation " + created.nom() + " créée");
    return FormationVues.formation(created);
  }

  @Transactional
  public FormationVues.Formation updateFormation(Actor actor, String id, FormationInput input) {
    FormationRepository.Formation existing = findProgram(id);
    if (existing == null) throw AppException.notFound("Formation introuvable.");
    Instant dateDebut = rempli(input.dateDebut()) ? Formats.dateExigee(input.dateDebut()) : existing.dateDebut();
    Instant dateFin = rempli(input.dateFin()) ? Formats.dateExigee(input.dateFin()) : existing.dateFin();
    if (rempli(input.dateDebut()) || rempli(input.dateFin())) assertPeriode(dateDebut, dateFin);
    FormationRepository.Formation updated = formations.modifierFormation(id, new FormationRepository.Programme(
        rempli(input.nom()) ? input.nom().strip() : existing.nom(),
        rempli(input.domaine()) ? input.domaine().strip() : existing.domaine(),
        rempli(input.duree()) ? input.duree().strip() : existing.duree(),
        rempli(input.responsable()) ? input.responsable().strip() : existing.responsable(),
        input.budget() == null ? existing.budget() : input.budget(),
        dateDebut,
        dateFin,
        rempli(input.statut()) ? normalizeStatus(input.statut()) : existing.statut(),
        input.year() != null && input.year() != 0 ? input.year() : existing.year()));
    auditTrail.record(actor, "Mise à jour formation", "Formations", "Formation " + updated.nom() + " mise à jour");
    return FormationVues.formation(updated);
  }

  @Transactional
  public void deleteFormation(Actor actor, String id) {
    FormationRepository.Formation existing = findProgram(id);
    if (existing == null) throw AppException.notFound("Formation introuvable.");
    formations.supprimerFormation(id);
    auditTrail.record(actor, "Suppression formation", "Formations", "Formation " + existing.nom() + " supprimée", "warning");
  }

  /** Nombre d'éléments par valeur de `key`, dans l'ordre d'apparition, avec leur part en pourcentage. */
  private static Map<String, Long> repartition(List<String> valeurs) {
    Map<String, Long> counts = new LinkedHashMap<>();
    for (String valeur : valeurs) counts.merge(valeur, 1L, Long::sum);
    return counts;
  }

  private static long part(long nombre, int total) {
    return total == 0 ? 0 : Math.round((double) nombre / total * 100);
  }

  public FormationVues.Statistiques stats(int year) {
    List<FormationRepository.ProgrammeResume> programmes = formations.formationsPourStatistiques(year);
    List<String> jeunes = formations.sexeDesJeunes(year);
    List<String> enrollments = formations.statutsFinaux(year);
    long certifies = enrollments.stream().filter("Certifié"::equals).count();
    double budget = 0;
    for (FormationRepository.ProgrammeResume f : programmes) budget += f.budget();
    List<FormationVues.ParDomaine> domaines = new ArrayList<>();
    repartition(programmes.stream().map(FormationRepository.ProgrammeResume::domaine).toList()).forEach((domaine, n) -> domaines.add(new FormationVues.ParDomaine(domaine, n, part(n, programmes.size()))));
    List<FormationVues.ParSexe> sexes = new ArrayList<>();
    repartition(jeunes).forEach((sexe, n) -> sexes.add(new FormationVues.ParSexe(sexe, n, part(n, jeunes.size()))));
    return new FormationVues.Statistiques(programmes.size(),
        programmes.stream().filter(f -> "EN_COURS".equals(f.statut())).count(),
        programmes.stream().filter(f -> "TERMINEE".equals(f.statut())).count(),
        jeunes.size(), jeunes.size(), certifies, certifies, part(certifies, enrollments.size()), budget, domaines, sexes,
        List.of(new FormationVues.Annee(year, programmes.size())));
  }

  public List<FormationVues.Jeune> listJeunes(int year, String search, Integer limit) {
    Map<String, FormationVues.Jeune> grouped = new LinkedHashMap<>();
    for (FormationRepository.Jeune jeune : formations.jeunesEtInscriptions(year)) {
      FormationVues.Jeune vue = FormationVues.jeune(jeune);
      String id = jeune.id();
      if (!grouped.containsKey(id)) {
        grouped.put(id, vue);
      } else if (jeune.inscription() != null) {
        grouped.get(id).formations().addAll(vue.formations());
      }
    }
    List<FormationVues.Jeune> values = new ArrayList<>();
    for (FormationVues.Jeune item : grouped.values()) {
      if (search.isEmpty() || (item.nom() + " " + item.prenom() + " " + item.cni() + " " + item.telephone()).toLowerCase(Locale.ROOT).contains(search)) values.add(item);
    }
    return limit != null && limit != 0 ? values.subList(0, Math.min(limit, values.size())) : values;
  }

  public record YouthInput(String nom, String prenom, String cni, String telephone, String adresse, String niveauEtude, String sexe, String dateNaiss, String photo, Integer year) {}

  @Transactional
  public FormationVues.Jeune createJeune(Actor actor, YouthInput input) {
    String cni = nz(input.cni());
    String telephone = nz(input.telephone());
    if (!rempli(input.nom()) || !rempli(input.prenom()) || cni.isEmpty() || telephone.isEmpty()) throw AppException.validation("Les informations du jeune sont incomplètes.");
    if (formations.jeuneExiste(cni, telephone)) {
      throw AppException.conflict("Un jeune avec ce CNI ou ce téléphone existe déjà.");
    }
    FormationRepository.Jeune created = formations.insererJeune(Db.uuid(), new FormationRepository.Profil(input.nom().strip(), input.prenom().strip(),
        cni, telephone, nz(input.adresse()), nz(input.niveauEtude()), nz(input.sexe()), Common.dateNaissance(input.dateNaiss()), rempli(input.photo()) ? input.photo() : null,
        input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue()));
    auditTrail.record(actor, "Création profil jeune", "Formations", "Jeune " + created.prenom() + " " + created.nom() + " créé");
    return FormationVues.jeune(created);
  }

  @Transactional
  public void deleteJeune(Actor actor, String id) {
    FormationRepository.Jeune existing = formations.jeune(id);
    if (existing == null) throw AppException.notFound("Jeune introuvable.");
    formations.supprimerJeune(id);
    auditTrail.record(actor, "Suppression profil jeune", "Formations", "Jeune " + existing.prenom() + " " + existing.nom() + " supprimé", "warning");
  }

  @Transactional
  public void inscrire(Actor actor, String jeuneId, String formationId) {
    if (formations.estInscrit(jeuneId, formationId)) {
      throw AppException.conflict("Ce jeune est déjà inscrit à cette formation.");
    }
    try {
      formations.inscrire(jeuneId, formationId);
    } catch (DuplicateKeyException dejaInscrit) {
      // Deux inscriptions simultanées : la base n'en garde qu'une.
      throw AppException.conflict("Ce jeune est déjà inscrit à cette formation.");
    } catch (DataIntegrityViolationException inconnu) {
      // Clé étrangère : le jeune ou la formation n'existe pas (ou plus).
      throw AppException.notFound("Jeune ou formation introuvable.");
    }
    auditTrail.record(actor, "Inscription jeune", "Formations", "Jeune " + jeuneId + " inscrit à la formation " + formationId);
  }

  /** Assiduité minimale pour être certifié à la clôture de la session (en %). */
  public static final int SEUIL_CERTIFICATION = 75;

  /** Taux d'assiduité arrondi : présences ÷ séances pointées ; 0 tant qu'aucune séance n'est pointée. */
  public static long tauxAssiduite(long presences, long absences) {
    long seances = presences + absences;
    return seances == 0 ? 0 : Math.round(presences * 100.0 / seances);
  }

  /** Statut final à la clôture : certifié au-delà du seuil d'assiduité, non certifié sinon. */
  public static String statutFinal(long presences, long absences) {
    return presences + absences > 0 && tauxAssiduite(presences, absences) >= SEUIL_CERTIFICATION ? "Certifié" : "Non certifié";
  }

  private FormationRepository.Inscription inscription(String jeuneId, String formationId) {
    FormationRepository.Inscription row = formations.verrouillerInscription(jeuneId, formationId);
    if (row == null) throw AppException.notFound("Ce jeune n'est pas inscrit à cette formation.");
    return row;
  }

  /** Retire un jeune d'une formation (sa fiche est conservée) ; impossible une fois la session clôturée. */
  @Transactional
  public void desinscrire(Actor actor, String jeuneId, String formationId) {
    FormationRepository.Inscription row = inscription(jeuneId, formationId);
    if ("TERMINEE".equals(row.formationStatut())) throw AppException.conflict("La session est clôturée : son résultat est conservé.");
    formations.supprimerInscription(row.id());
    auditTrail.record(actor, "Désinscription jeune", "Formations", "Jeune " + jeuneId + " retiré de la formation " + formationId);
  }

  /** Pointe une séance : présent ou absent ; l'assiduité est recalculée. Seulement pendant la session. */
  @Transactional
  public FormationVues.Assiduite pointer(Actor actor, String jeuneId, String formationId, boolean present) {
    FormationRepository.Inscription row = inscription(jeuneId, formationId);
    if (!"EN_COURS".equals(row.formationStatut())) throw AppException.conflict("Les présences se pointent pendant la session (formation « en cours »).");
    long presences = row.presences() + (present ? 1 : 0);
    long absences = row.absences() + (present ? 0 : 1);
    long taux = tauxAssiduite(presences, absences);
    formations.enregistrerAssiduite(row.id(), presences, absences, taux);
    auditTrail.record(actor, "Présence formation", "Formations", "Jeune " + jeuneId + (present ? " présent" : " absent") + " (formation " + formationId + ")");
    return new FormationVues.Assiduite(presences, absences, taux);
  }

  /** Clôture la session : formation terminée et statut final de chaque inscrit selon son assiduité. */
  @Transactional
  public FormationVues.Cloture cloturer(Actor actor, String formationId) {
    FormationRepository.Formation formation = formations.verrouillerFormation(formationId);
    if (formation == null) throw AppException.notFound("Formation introuvable.");
    if ("TERMINEE".equals(formation.statut())) throw AppException.conflict("Cette session est déjà clôturée.");
    long certifies = 0;
    List<FormationRepository.Inscription> inscrits = formations.inscriptionsDeLaFormation(formationId);
    for (FormationRepository.Inscription e : inscrits) {
      String statut = statutFinal(e.presences(), e.absences());
      if ("Certifié".equals(statut)) certifies++;
      formations.enregistrerStatutFinal(e.id(), statut);
    }
    formations.terminerFormation(formationId);
    auditTrail.record(actor, "Clôture formation", "Formations", "Formation " + formation.nom() + " clôturée : " + certifies + " certifié(s) sur " + inscrits.size());
    return new FormationVues.Cloture(inscrits.size(), certifies, SEUIL_CERTIFICATION);
  }

  /** Données de l'attestation d'un jeune certifié (numéro stable dérivé de son inscription). */
  public FormationVues.Attestation attestation(String jeuneId, String formationId) {
    FormationRepository.Attestation a = formations.attestation(jeuneId, formationId);
    if (a == null) throw AppException.notFound("Ce jeune n'est pas inscrit à cette formation.");
    if (!"Certifié".equals(a.statutFinal())) throw AppException.conflict("L'attestation est délivrée aux jeunes certifiés, après la clôture de la session.");
    String numero = "ATT-" + a.year() + "-" + a.inscriptionId().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    return new FormationVues.Attestation(numero, a.nom(), a.prenom(), a.cni(), a.sexe(), JacksonConfig.iso(a.dateNaiss()), a.formation(), a.domaine(),
        a.duree(), a.responsable(), JacksonConfig.iso(a.dateDebut()), JacksonConfig.iso(a.dateFin()), a.tauxAssiduite());
  }
}

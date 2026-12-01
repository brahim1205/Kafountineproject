package sn.kafountine.gestionmunicipale.modules.budget;

import java.time.Year;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/** Lignes et demandes budgétaires (BudgetService et PrismaBudgetRepository côté Node). */
@Service
public class BudgetService {
  /** Séparation des tâches : seul le super administrateur approuve ou rejette (l'administrateur est en consultation). */
  private static final Set<String> DECISION_ROLES = Set.of("SUPER_ADMIN");
  private static final Set<String> DECISION_STATUSES = Set.of("APPROUVE", "REJETE");

  private final BudgetRepository budget;
  private final AuditTrail auditTrail;

  public BudgetService(BudgetRepository budget, AuditTrail auditTrail) {
    this.budget = budget;
    this.auditTrail = auditTrail;
  }

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  public List<BudgetVues.Ligne> listLines(int year) {
    return budget.lignes(year);
  }

  private BudgetVues.Ligne findLine(String id) {
    return budget.ligne(id);
  }

  private BudgetVues.Ligne findLineByCode(String code, int year) {
    return budget.ligneParCode(code, year);
  }

  public record LineInput(String code, String libelle, String description, boolean descriptionProvided, Double prevu, Double depense, Integer year) {}

  @Transactional
  public BudgetVues.Ligne createLine(Actor actor, LineInput input) {
    String code = input.code() == null ? "" : input.code().strip().toUpperCase(Locale.ROOT);
    String libelle = input.libelle() == null ? "" : input.libelle().strip();
    String description = truthy(input.description()) ? input.description().strip() : null;
    double prevu = input.prevu() == null ? 0 : input.prevu();
    double depense = input.depense() == null ? 0 : input.depense();
    int year = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    if (code.isEmpty() || libelle.isEmpty()) throw AppException.validation("Le code et le libellé sont requis.");
    if (prevu < 0 || depense < 0) throw AppException.validation("Les montants budgétaires doivent être positifs.");
    if (findLineByCode(code, year) != null) throw AppException.conflict("Une ligne budgétaire avec ce code existe déjà pour cette année.");
    BudgetVues.Ligne line = budget.insererLigne(Db.uuid(), new BudgetRepository.Ligne(code, libelle, description, prevu, depense, year));
    auditTrail.record(actor, "Création ligne budgétaire", "Budget", "Création de la ligne " + line.code() + " - " + line.libelle() + " (" + line.year() + ")");
    return line;
  }

  @Transactional
  public BudgetVues.Ligne updateLine(Actor actor, String id, LineInput input) {
    BudgetVues.Ligne existing = findLine(id);
    if (existing == null) throw AppException.notFound("Ligne budgétaire introuvable.");
    String nextCode = truthy(input.code()) ? input.code().strip().toUpperCase(Locale.ROOT) : existing.code();
    int existingYear = existing.year() == null ? 0 : existing.year();
    int nextYear = input.year() != null && input.year() != 0 ? input.year() : existingYear;
    if (!nextCode.equals(existing.code()) || nextYear != existingYear) {
      BudgetVues.Ligne duplicate = findLineByCode(nextCode, nextYear);
      if (duplicate != null && !duplicate.id().equals(existing.id())) {
        throw AppException.conflict("Une ligne budgétaire avec ce code existe déjà pour cette année.");
      }
    }
    double prevu = input.prevu() == null ? existing.prevu() : input.prevu();
    double depense = input.depense() == null ? existing.depense() : input.depense();
    if (prevu < 0 || depense < 0) throw AppException.validation("Les montants budgétaires doivent être positifs.");
    Object description;
    if (!input.descriptionProvided()) {
      description = existing.description();
    } else {
      String trimmed = input.description() == null ? "" : input.description().strip();
      description = trimmed.isEmpty() ? null : trimmed;
    }
    BudgetVues.Ligne line = budget.modifierLigne(id, new BudgetRepository.Ligne(nextCode,
        truthy(input.libelle()) ? input.libelle().strip() : existing.libelle(), description, prevu, depense, nextYear));
    auditTrail.record(actor, "Mise à jour ligne budgétaire", "Budget", "Mise à jour de la ligne " + line.code() + " - " + line.libelle() + " (" + line.year() + ")");
    return line;
  }

  @Transactional
  public void deleteLine(Actor actor, String id) {
    BudgetVues.Ligne existing = findLine(id);
    if (existing == null) throw AppException.notFound("Ligne budgétaire introuvable.");
    budget.supprimerLigne(id);
    auditTrail.record(actor, "Suppression ligne budgétaire", "Budget",
        "Suppression de la ligne " + existing.code() + " - " + existing.libelle() + " (" + existing.year() + ")");
  }

  public BudgetVues.Statistiques stats(int year) {
    List<BudgetVues.Ligne> lines = budget.lignes(year);
    List<BudgetVues.Demande> requests = budget.demandes(year);
    double prevu = 0;
    double depense = 0;
    for (BudgetVues.Ligne line : lines) {
      prevu += line.prevu();
      depense += line.depense();
    }
    long attente = requests.stream().filter(r -> "EN_ATTENTE".equals(r.statut())).count();
    long approuvees = requests.stream().filter(r -> "APPROUVE".equals(r.statut())).count();
    long rejetees = requests.stream().filter(r -> "REJETE".equals(r.statut())).count();
    return new BudgetVues.Statistiques(prevu, depense, prevu - depense, prevu > 0 ? Math.round(depense / prevu * 100) : 0, lines.size(),
        attente, approuvees, rejetees);
  }

  public List<BudgetVues.Demande> listRequests(int year) {
    return budget.demandes(year);
  }

  public record RequestInput(String service, String description, Double montant, String statut, String motif, boolean motifProvided, Integer year) {}

  @Transactional
  public BudgetVues.Demande createRequest(Actor actor, RequestInput input) {
    String service = input.service() == null ? "" : input.service().strip();
    String description = input.description() == null ? "" : input.description().strip();
    double montant = input.montant() == null ? 0 : input.montant();
    int year = input.year() != null && input.year() != 0 ? input.year() : Year.now().getValue();
    if (service.isEmpty() || description.isEmpty()) throw AppException.validation("Le service et la description sont requis.");
    if (montant <= 0) throw AppException.validation("Le montant demandé doit être supérieur à zéro.");
    BudgetVues.Demande request = budget.insererDemande(Db.uuid(), service, description, montant, year, actor.userId());
    auditTrail.record(actor, "Création demande budgétaire", "Budget", "Demande " + request.id() + " créée pour " + service + " (" + Js.num(montant) + " FCFA)");
    return request;
  }

  @Transactional
  public BudgetVues.Demande updateRequest(Actor actor, String id, RequestInput input) {
    BudgetVues.Demande existing = budget.demande(id);
    if (existing == null) throw AppException.notFound("Demande budgétaire introuvable.");
    double existingMontant = existing.montant();
    double montant = input.montant() == null ? existingMontant : input.montant();
    if (montant <= 0) throw AppException.validation("Le montant demandé doit être supérieur à zéro.");
    String existingStatut = existing.statut();
    String nextStatut = truthy(input.statut()) ? input.statut().strip().toUpperCase(Locale.ROOT) : existingStatut;
    if (!nextStatut.equals(existingStatut)) {
      if (!nextStatut.equals("EN_ATTENTE") && !DECISION_STATUSES.contains(nextStatut)) throw AppException.validation("Statut de demande inconnu.");
      if (!DECISION_ROLES.contains(actor.role() == null ? "" : actor.role().toUpperCase(Locale.ROOT))) {
        throw AppException.forbidden("Seul le super administrateur peut approuver ou rejeter une demande de dépense.");
      }
    }
    if (DECISION_STATUSES.contains(existingStatut) && input.montant() != null && montant != existingMontant) {
      throw AppException.validation("Le montant d'une demande déjà décidée ne peut plus être modifié.");
    }
    // L'auteur de la décision n'est enregistré qu'au moment où la demande est approuvée ou rejetée.
    String approvedById = !nextStatut.equals(existingStatut) && DECISION_STATUSES.contains(nextStatut)
        ? (actor.userId() != null && !actor.userId().isEmpty() ? actor.userId() : existing.approvedById())
        : existing.approvedById();
    Object motif;
    if (!input.motifProvided()) {
      motif = existing.motif();
    } else {
      String trimmed = input.motif() == null ? "" : input.motif().strip();
      motif = trimmed.isEmpty() ? null : trimmed;
    }
    BudgetVues.Demande request = budget.modifierDemande(id, new BudgetRepository.Demande(
        truthy(input.service()) ? input.service().strip() : existing.service(),
        truthy(input.description()) ? input.description().strip() : existing.description(), montant, nextStatut, motif, approvedById));
    auditTrail.record(actor, "Mise à jour demande budgétaire", "Budget", "Demande " + request.id() + " mise à jour (" + request.statut() + ")");
    return request;
  }
}

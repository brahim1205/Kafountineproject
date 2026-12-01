package sn.kafountine.gestionmunicipale.modules.parametres;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.kafountine.gestionmunicipale.shared.audit.Actor;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.config.JacksonConfig;
import sn.kafountine.gestionmunicipale.shared.errors.AppException;
import sn.kafountine.gestionmunicipale.shared.persistence.Db;
import sn.kafountine.gestionmunicipale.shared.text.Js;

/** Paramètres : tarifs, pénalités, permissions et sauvegardes ; SQL dans {@link ParametresRepository} et {@link BackupStore}. */
@Service
public class ParametresService {
  private static final List<String> PERMISSION_MODULES = List.of("Dashboard", "Contribuables", "Recettes", "Taxes", "Utilisateurs", "Audit", "Budget",
      "État civil", "Urbanisme", "Marché", "Motos", "Formations", "Quai de pêche", "Paramètres");
  private static final Map<String, List<String>> ROLE_MODULES = new LinkedHashMap<>();

  static {
    ROLE_MODULES.put("AGENT", List.of("Dashboard", "Contribuables", "Recettes", "Taxes", "État civil", "Urbanisme", "Marché", "Motos", "Formations", "Quai de pêche"));
    ROLE_MODULES.put("SUPERVISEUR", List.of("Dashboard", "Contribuables", "Recettes", "Taxes", "État civil", "Urbanisme"));
    ROLE_MODULES.put("ADMIN", null);
    ROLE_MODULES.put("SUPER_ADMIN", null);
  }

  private final ParametresRepository parametres;
  private final BackupStore backups;
  private final AuditTrail auditTrail;

  public ParametresService(ParametresRepository parametres, BackupStore backups, AuditTrail auditTrail) {
    this.parametres = parametres;
    this.backups = backups;
    this.auditTrail = auditTrail;
  }

  private static boolean truthy(String value) {
    return value != null && !value.isEmpty();
  }

  // --- Tarifs ------------------------------------------------------------------------------------

  public List<ParametresVues.Tarif> listTariffs() {
    List<ParametresVues.Tarif> result = new ArrayList<>();
    for (ParametresRepository.TarifOfficiel row : parametres.tarifs()) result.add(ParametresVues.tarif(row));
    return result;
  }

  private ParametresRepository.TarifOfficiel findTariff(String id) {
    return parametres.tarif(id);
  }

  private String findOrCreateCategory(String label) {
    String normalized = label.strip();
    String existante = parametres.idCategorieParNom(normalized);
    if (existante != null) return existante;
    String slug = Js.slugify(normalized);
    String id = slug.isEmpty() ? Db.uuid() : slug;
    if (parametres.categorieExiste(id)) return id;
    parametres.insererCategorie(id, normalized);
    return id;
  }

  public record TariffInput(String categorie, String nom, Double montant, String unite, String description, boolean descriptionProvided, Boolean actif) {}

  @Transactional
  public ParametresVues.Tarif createTariff(Actor actor, TariffInput input) {
    String categorie = input.categorie() == null ? "" : input.categorie().strip();
    String nom = input.nom() == null ? "" : input.nom().strip();
    double montant = input.montant() == null ? 0 : input.montant();
    String unite = input.unite() == null ? "" : input.unite().strip();
    boolean actif = input.actif() == null || input.actif();
    if (categorie.isEmpty() || nom.isEmpty() || unite.isEmpty()) throw AppException.validation("La catégorie, le nom et l’unité sont requis.");
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    String categoryId = findOrCreateCategory(categorie);
    String itemId = Db.uuid();
    parametres.insererTarif(itemId, new ParametresRepository.Tarif(categoryId, nom, montant, unite, actif));
    ParametresRepository.TarifOfficiel row = findTariff(itemId);
    auditTrail.record(actor, "Création tarif", "Parametres", "Tarif " + row.nom() + " cree dans " + row.categorie());
    return ParametresVues.tarif(row);
  }

  @Transactional
  public ParametresVues.Tarif updateTariff(Actor actor, String id, TariffInput input) {
    ParametresRepository.TarifOfficiel existing = findTariff(id);
    if (existing == null) throw AppException.notFound("Tarif introuvable.");
    double montant = input.montant() == null ? existing.montant() : input.montant();
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    String categoryId = findOrCreateCategory(truthy(input.categorie()) ? input.categorie().strip() : existing.categorie());
    Object description;
    if (!input.descriptionProvided()) {
      description = existing.description();
    } else {
      String trimmed = input.description() == null ? "" : input.description().strip();
      description = trimmed.isEmpty() ? null : trimmed;
    }
    parametres.changerDescriptionCategorie(categoryId, description);
    parametres.modifierTarif(id, new ParametresRepository.Tarif(categoryId, truthy(input.nom()) ? input.nom().strip() : existing.nom(), montant,
        truthy(input.unite()) ? input.unite().strip() : existing.unite(), input.actif() == null ? existing.actif() : input.actif()));
    ParametresRepository.TarifOfficiel row = findTariff(id);
    auditTrail.record(actor, "Mise a jour tarif", "Parametres", "Tarif " + row.nom() + " mis a jour");
    return ParametresVues.tarif(row);
  }

  @Transactional
  public void deleteTariff(Actor actor, String id) {
    ParametresRepository.TarifOfficiel existing = findTariff(id);
    if (existing == null) throw AppException.notFound("Tarif introuvable.");
    parametres.supprimerTarif(id);
    auditTrail.record(actor, "Suppression tarif", "Parametres", "Tarif " + existing.nom() + " supprime", "warning");
  }

  // --- Pénalités ---------------------------------------------------------------------------------

  public List<ParametresVues.Penalite> listPenalties() {
    List<ParametresVues.Penalite> result = new ArrayList<>();
    for (ParametresRepository.PenaliteBareme row : parametres.penalites()) result.add(ParametresVues.penalite(row));
    return result;
  }

  private ParametresRepository.PenaliteBareme findPenalty(String id) {
    return parametres.penalite(id);
  }

  public record PenaltyInput(String type, String description, boolean descriptionProvided, Double montant, String delai, Boolean actif) {}

  @Transactional
  public ParametresVues.Penalite createPenalty(Actor actor, PenaltyInput input) {
    String type = input.type() == null ? "" : input.type().strip();
    double montant = input.montant() == null ? 0 : input.montant();
    String delai = input.delai() == null ? "" : input.delai().strip();
    if (type.isEmpty() || delai.isEmpty()) throw AppException.validation("Le type et le délai sont requis.");
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    ParametresRepository.PenaliteBareme row = parametres.insererPenalite(Db.uuid(), new ParametresRepository.Penalite(type,
        truthy(input.description()) ? input.description().strip() : null, montant, delai, input.actif() == null || input.actif()));
    auditTrail.record(actor, "Création pénalité", "Paramètres", "Pénalité " + row.type() + " créée");
    return ParametresVues.penalite(row);
  }

  @Transactional
  public ParametresVues.Penalite updatePenalty(Actor actor, String id, PenaltyInput input) {
    ParametresRepository.PenaliteBareme existing = findPenalty(id);
    if (existing == null) throw AppException.notFound("Pénalité introuvable.");
    double montant = input.montant() == null ? existing.montant() : input.montant();
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    Object description;
    if (!input.descriptionProvided()) {
      description = existing.description();
    } else {
      String trimmed = input.description() == null ? "" : input.description().strip();
      description = trimmed.isEmpty() ? null : trimmed;
    }
    ParametresRepository.PenaliteBareme row = parametres.modifierPenalite(id, new ParametresRepository.Penalite(
        truthy(input.type()) ? input.type().strip() : existing.type(), description, montant,
        truthy(input.delai()) ? input.delai().strip() : existing.delai(), input.actif() == null ? existing.actif() : input.actif()));
    auditTrail.record(actor, "Mise à jour pénalité", "Paramètres", "Pénalité " + row.type() + " mise à jour");
    return ParametresVues.penalite(row);
  }

  @Transactional
  public void deletePenalty(Actor actor, String id) {
    ParametresRepository.PenaliteBareme existing = findPenalty(id);
    if (existing == null) throw AppException.notFound("Pénalité introuvable.");
    parametres.supprimerPenalite(id);
    auditTrail.record(actor, "Suppression pénalité", "Paramètres", "Pénalité " + existing.type() + " supprimée", "warning");
  }

  // --- Sauvegardes -------------------------------------------------------------------------------

  /** Valeurs par défaut des anciennes tables de paramètres, créées avant la première sauvegarde. */
  private void ensureDefaults() {
    if (parametres.anciensTarifsVides()) {
      String[][] tariffs = {
          {"État Civil", "Extrait de naissance", "1000", "FCFA", "Délivrance standard d’un extrait"},
          {"Urbanisme", "Permis de construire", "600000", "FCFA", "Instruction complète du permis"},
          {"Marché", "Occupation place mensuelle", "5000", "FCFA/mois", "Place standard marché central"},
          {"Transport", "Licence moto-taxi", "1000", "FCFA/mois", "Paiement mensuel moto-taxi"}};
      parametres.insererAnciensTarifs(tariffs);
    }
    if (parametres.penalitesVides()) {
      String[][] penalties = {
          {"Retard paiement marché", "Majoration appliquée après échéance mensuelle", "1500", "5 jours après échéance"},
          {"Retard dossier urbanisme", "Frais complémentaires en cas de dossier incomplet prolongé", "5000", "10 jours après notification"},
          {"Retard moto-taxi", "Pénalité standard de régularisation", "10000", "Immédiatement après échéance"}};
      parametres.insererPenalitesParDefaut(penalties);
    }
    if (parametres.permissionsVides()) {
      for (String module : PERMISSION_MODULES) {
        for (var entry : ROLE_MODULES.entrySet()) {
          boolean enabled = entry.getValue() == null || entry.getValue().contains(module);
          parametres.insererPermission(module, entry.getKey(), enabled);
        }
      }
    }
  }

  public List<ParametresVues.Sauvegarde> listBackups() {
    List<ParametresVues.Sauvegarde> result = new ArrayList<>();
    for (BackupStore.Sauvegarde row : backups.list()) result.add(ParametresVues.sauvegarde(row));
    return result;
  }

  public ParametresVues.Sauvegarde createBackup(Actor actor) {
    ensureDefaults();
    String iso = JacksonConfig.iso(Instant.now());
    String filename = "backup-" + iso.replaceAll("[:.]", "-").replaceFirst("T", "_").replaceFirst("Z", "") + ".json";
    BackupStore.Sauvegarde row = backups.create(filename);
    auditTrail.record(actor, "Création sauvegarde", "Backups", "Sauvegarde " + filename + " créée");
    return ParametresVues.sauvegarde(row);
  }

  public void restoreBackup(Actor actor, String filename) {
    if (filename == null || filename.isEmpty()) throw AppException.validation("Le nom du fichier de sauvegarde est requis.");
    BackupStore.Sauvegarde backup = backups.findByFilename(filename);
    if (backup == null) throw AppException.notFound("Sauvegarde introuvable.");
    backups.restore(backup);
    auditTrail.record(actor, "Restauration sauvegarde", "Backups", "Restauration effectuée depuis " + filename, "warning");
  }

  public BackupStore.Sauvegarde getBackup(String filename) {
    BackupStore.Sauvegarde backup = backups.findByFilename(filename);
    if (backup == null) throw AppException.notFound("Sauvegarde introuvable.");
    return backup;
  }

  // --- Vues --------------------------------------------------------------------------------------
}

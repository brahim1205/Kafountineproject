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
import sn.kafountine.gestionmunicipale.shared.http.Api;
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

  public List<Map<String, Object>> listTariffs() {
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : parametres.tarifs()) result.add(tariffView(row));
    return result;
  }

  private Map<String, Object> findTariff(String id) {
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
  public Map<String, Object> createTariff(Actor actor, TariffInput input) {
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
    Map<String, Object> row = findTariff(itemId);
    auditTrail.record(actor, "Création tarif", "Parametres", "Tarif " + row.get("nom") + " cree dans " + row.get("categorie"));
    return tariffView(row);
  }

  @Transactional
  public Map<String, Object> updateTariff(Actor actor, String id, TariffInput input) {
    Map<String, Object> existing = findTariff(id);
    if (existing == null) throw AppException.notFound("Tarif introuvable.");
    double montant = input.montant() == null ? Db.num(existing, "montant") : input.montant();
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    String categoryId = findOrCreateCategory(truthy(input.categorie()) ? input.categorie().strip() : Db.str(existing, "categorie"));
    Object description;
    if (!input.descriptionProvided()) {
      description = existing.get("description");
    } else {
      String trimmed = input.description() == null ? "" : input.description().strip();
      description = trimmed.isEmpty() ? null : trimmed;
    }
    parametres.changerDescriptionCategorie(categoryId, description);
    parametres.modifierTarif(id, new ParametresRepository.Tarif(categoryId, truthy(input.nom()) ? input.nom().strip() : existing.get("nom"), montant,
        truthy(input.unite()) ? input.unite().strip() : existing.get("unite"), input.actif() == null ? existing.get("actif") : input.actif()));
    Map<String, Object> row = findTariff(id);
    auditTrail.record(actor, "Mise a jour tarif", "Parametres", "Tarif " + row.get("nom") + " mis a jour");
    return tariffView(row);
  }

  @Transactional
  public void deleteTariff(Actor actor, String id) {
    Map<String, Object> existing = findTariff(id);
    if (existing == null) throw AppException.notFound("Tarif introuvable.");
    parametres.supprimerTarif(id);
    auditTrail.record(actor, "Suppression tarif", "Parametres", "Tarif " + existing.get("nom") + " supprime", "warning");
  }

  // --- Pénalités ---------------------------------------------------------------------------------

  public List<Map<String, Object>> listPenalties() {
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : parametres.penalites()) result.add(penaltyView(row));
    return result;
  }

  private Map<String, Object> findPenalty(String id) {
    return parametres.penalite(id);
  }

  public record PenaltyInput(String type, String description, boolean descriptionProvided, Double montant, String delai, Boolean actif) {}

  @Transactional
  public Map<String, Object> createPenalty(Actor actor, PenaltyInput input) {
    String type = input.type() == null ? "" : input.type().strip();
    double montant = input.montant() == null ? 0 : input.montant();
    String delai = input.delai() == null ? "" : input.delai().strip();
    if (type.isEmpty() || delai.isEmpty()) throw AppException.validation("Le type et le délai sont requis.");
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    Map<String, Object> row = parametres.insererPenalite(Db.uuid(), new ParametresRepository.Penalite(type,
        truthy(input.description()) ? input.description().strip() : null, montant, delai, input.actif() == null || input.actif()));
    auditTrail.record(actor, "Création pénalité", "Paramètres", "Pénalité " + row.get("type") + " créée");
    return penaltyView(row);
  }

  @Transactional
  public Map<String, Object> updatePenalty(Actor actor, String id, PenaltyInput input) {
    Map<String, Object> existing = findPenalty(id);
    if (existing == null) throw AppException.notFound("Pénalité introuvable.");
    double montant = input.montant() == null ? Db.num(existing, "montant") : input.montant();
    if (montant < 0) throw AppException.validation("Le montant doit être positif.");
    Object description;
    if (!input.descriptionProvided()) {
      description = existing.get("description");
    } else {
      String trimmed = input.description() == null ? "" : input.description().strip();
      description = trimmed.isEmpty() ? null : trimmed;
    }
    Map<String, Object> row = parametres.modifierPenalite(id, new ParametresRepository.Penalite(
        truthy(input.type()) ? input.type().strip() : existing.get("type"), description, montant,
        truthy(input.delai()) ? input.delai().strip() : existing.get("delai"), input.actif() == null ? existing.get("actif") : input.actif()));
    auditTrail.record(actor, "Mise à jour pénalité", "Paramètres", "Pénalité " + row.get("type") + " mise à jour");
    return penaltyView(row);
  }

  @Transactional
  public void deletePenalty(Actor actor, String id) {
    Map<String, Object> existing = findPenalty(id);
    if (existing == null) throw AppException.notFound("Pénalité introuvable.");
    parametres.supprimerPenalite(id);
    auditTrail.record(actor, "Suppression pénalité", "Paramètres", "Pénalité " + existing.get("type") + " supprimée", "warning");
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

  public List<Map<String, Object>> listBackups() {
    List<Map<String, Object>> result = new ArrayList<>();
    for (Map<String, Object> row : backups.list()) result.add(backupView(row));
    return result;
  }

  public Map<String, Object> createBackup(Actor actor) {
    ensureDefaults();
    String iso = JacksonConfig.iso(Instant.now());
    String filename = "backup-" + iso.replaceAll("[:.]", "-").replaceFirst("T", "_").replaceFirst("Z", "") + ".json";
    Map<String, Object> row = backups.create(filename);
    auditTrail.record(actor, "Création sauvegarde", "Backups", "Sauvegarde " + filename + " créée");
    return backupView(row);
  }

  public void restoreBackup(Actor actor, String filename) {
    if (filename == null || filename.isEmpty()) throw AppException.validation("Le nom du fichier de sauvegarde est requis.");
    Map<String, Object> backup = backups.findByFilename(filename);
    if (backup == null) throw AppException.notFound("Sauvegarde introuvable.");
    backups.restore(backup);
    auditTrail.record(actor, "Restauration sauvegarde", "Backups", "Restauration effectuée depuis " + filename, "warning");
  }

  public Map<String, Object> getBackup(String filename) {
    Map<String, Object> backup = backups.findByFilename(filename);
    if (backup == null) throw AppException.notFound("Sauvegarde introuvable.");
    return backup;
  }

  // --- Vues --------------------------------------------------------------------------------------

  private static Map<String, Object> tariffView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("categorie", row.get("categorie"));
    view.put("nom", row.get("nom"));
    view.put("montant", Db.num(row, "montant"));
    view.put("unite", row.get("unite"));
    if (truthy(Db.str(row, "description"))) view.put("description", row.get("description"));
    view.put("actif", row.get("actif"));
    return view;
  }

  private static Map<String, Object> penaltyView(Map<String, Object> row) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", row.get("id"));
    view.put("type", row.get("type"));
    if (truthy(Db.str(row, "description"))) view.put("description", row.get("description"));
    view.put("montant", Db.num(row, "montant"));
    view.put("delai", row.get("delai"));
    view.put("actif", row.get("actif"));
    return view;
  }

  private static Map<String, Object> backupView(Map<String, Object> row) {
    Instant restored = Db.date(row, "restoredAt");
    return Api.map("filename", row.get("filename"), "size", row.get("size"), "createdAt", JacksonConfig.iso(Db.date(row, "createdAt")),
        "restoredAt", restored == null ? null : JacksonConfig.iso(restored));
  }
}

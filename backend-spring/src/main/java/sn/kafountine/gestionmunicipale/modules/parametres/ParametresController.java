package sn.kafountine.gestionmunicipale.modules.parametres;

import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.RateLimit;
import sn.kafountine.gestionmunicipale.shared.web.RateLimiter;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Creation;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/settings. */
@RestController
public class ParametresController {
  static final String BACKUP_FILENAME = "^backup-\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}-\\d{3}\\.json$";
  private final ParametresService service;

  public ParametresController(ParametresService service) {
    this.service = service;
  }

  // --- Tarifs ------------------------------------------------------------------------------------

  @GetMapping("/api/v1/settings/tarifs")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> listTariffs() {
    return Api.ok(service.listTariffs());
  }

  @PostMapping("/api/v1/settings/tarifs")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> createTariff(@Body @Validated({Default.class, Creation.class}) ParametresEntrees.Tarif body) {
    return Api.created(service.createTariff(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/api/v1/settings/tarifs/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> updateTariff(@PathVariable String id, @Body @Valid ParametresEntrees.Tarif body) {
    String tariffId = Common.id(id);
    return Api.ok(service.updateTariff(RequestContext.actor(), tariffId, body.versEntree()));
  }

  @DeleteMapping("/api/v1/settings/tarifs/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> deleteTariff(@PathVariable String id) {
    service.deleteTariff(RequestContext.actor(), Common.id(id));
    return Api.message("Tarif supprimé");
  }

  // --- Pénalités ---------------------------------------------------------------------------------

  @GetMapping("/api/v1/settings/penalites")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> listPenalties() {
    return Api.ok(service.listPenalties());
  }

  @PostMapping("/api/v1/settings/penalites")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> createPenalty(@Body @Validated({Default.class, Creation.class}) ParametresEntrees.Penalite body) {
    return Api.created(service.createPenalty(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/api/v1/settings/penalites/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> updatePenalty(@PathVariable String id, @Body @Valid ParametresEntrees.Penalite body) {
    String penaltyId = Common.id(id);
    return Api.ok(service.updatePenalty(RequestContext.actor(), penaltyId, body.versEntree()));
  }

  @DeleteMapping("/api/v1/settings/penalites/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> deletePenalty(@PathVariable String id) {
    service.deletePenalty(RequestContext.actor(), Common.id(id));
    return Api.message("Pénalité supprimée");
  }

  // --- Sauvegardes -------------------------------------------------------------------------------

  @GetMapping("/api/v1/settings/backups")
  @Roles({"SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> listBackups() {
    return Api.ok(service.listBackups());
  }

  @PostMapping("/api/v1/settings/backups")
  @Roles({"SUPER_ADMIN"})
  @RateLimit(prefix = "sauvegarde", windowMs = 15 * 60 * 1000, max = 5, key = RateLimiter.KeyKind.USER_OR_IP)
  public ResponseEntity<Map<String, Object>> createBackup(@Body ParametresEntrees.Sauvegarde body) {
    // Le corps est vide : le déclarer refuse une clé inattendue (400) au lieu de l’ignorer.
    return Api.created(service.createBackup(RequestContext.actor()));
  }

  @PostMapping("/api/v1/settings/backups/restore")
  @Roles({"SUPER_ADMIN"})
  @RateLimit(prefix = "restauration", windowMs = 15 * 60 * 1000, max = 3, key = RateLimiter.KeyKind.USER_OR_IP)
  public ResponseEntity<Map<String, Object>> restoreBackup(@Body @Valid ParametresEntrees.Restauration body) {
    service.restoreBackup(RequestContext.actor(), body.filename());
    return Api.message("Restauration terminée");
  }

  @GetMapping("/api/v1/settings/backups/{filename}/download")
  @Roles({"SUPER_ADMIN"})
  public ResponseEntity<byte[]> downloadBackup(@PathVariable String filename) {
    Input params = Input.params(Map.of("filename", filename));
    String name = params.str("filename").noTrim().pattern(BACKUP_FILENAME, "Nom de fichier de sauvegarde invalide").required();
    params.check();
    BackupStore.Sauvegarde backup = service.getBackup(name.strip());
    return ResponseEntity.ok()
        .header("Content-Type", "application/json; charset=utf-8")
        .header("Content-Disposition", "attachment; filename=\"" + backup.filename() + "\"")
        .body(backup.snapshot().getBytes(StandardCharsets.UTF_8));
  }
}

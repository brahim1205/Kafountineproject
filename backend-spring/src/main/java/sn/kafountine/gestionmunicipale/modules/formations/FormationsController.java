package sn.kafountine.gestionmunicipale.modules.formations;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/formations et /api/v1/jeunes. */
@RestController
public class FormationsController {
  private final FormationService service;

  public FormationsController(FormationService service) {
    this.service = service;
  }

  @GetMapping("/api/v1/formations")
  @Authenticated
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    return Api.ok(service.listFormations(Common.yearLimitQuery(request.getParameterMap())));
  }

  @GetMapping("/api/v1/formations/statistiques")
  @Authenticated
  public ResponseEntity<Map<String, Object>> stats(HttpServletRequest request) {
    return Api.ok(service.stats(Common.yearQuery(request.getParameterMap())));
  }

  @PostMapping("/api/v1/formations")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> create(@Body @Valid FormationCreation body) {
    return Api.created(service.createFormation(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/api/v1/formations/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Body @Valid FormationModification body) {
    String formationId = Common.id(id);
    return Api.ok(service.updateFormation(RequestContext.actor(), formationId, body.versEntree()));
  }

  @DeleteMapping("/api/v1/formations/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
    service.deleteFormation(RequestContext.actor(), Common.id(id));
    return Api.message("Suppression effectuée");
  }

  @GetMapping("/api/v1/jeunes")
  @Authenticated
  public ResponseEntity<Map<String, Object>> jeunes(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    Integer year = Common.year(query);
    String search = query.str("search").max(120).optional();
    Integer limit = query.num("limit").integer().min(1).max(500).optionalInt();
    query.check();
    return Api.ok(service.listJeunes(Common.yearOrCurrent(year == null || year == 0 ? null : year), search == null ? "" : search.strip().toLowerCase(Locale.ROOT), limit));
  }

  @PostMapping("/api/v1/jeunes")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> createJeune(@Body @Valid JeuneCreation body) {
    return Api.created(service.createJeune(RequestContext.actor(), body.versEntree()));
  }

  @DeleteMapping("/api/v1/jeunes/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> deleteJeune(@PathVariable String id) {
    service.deleteJeune(RequestContext.actor(), Common.id(id));
    return Api.message("Suppression effectuée");
  }

  @PostMapping("/api/v1/jeunes/{id}/formations/{formationId}")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> inscrire(@PathVariable String id, @PathVariable String formationId) {
    Input params = Input.params(Map.of("id", id, "formationId", formationId));
    String jeune = params.str("id").noTrim().uuid("Identifiant invalide").required();
    String formation = params.str("formationId").noTrim().uuid("Identifiant invalide").required();
    params.check();
    service.inscrire(RequestContext.actor(), jeune, formation);
    return Api.created(Api.map("success", true));
  }

  private static String[] ids(String id, String formationId) {
    Input params = Input.params(Map.of("id", id, "formationId", formationId));
    String jeune = params.str("id").noTrim().uuid("Identifiant invalide").required();
    String formation = params.str("formationId").noTrim().uuid("Identifiant invalide").required();
    params.check();
    return new String[] {jeune, formation};
  }

  /** Retire le jeune de la formation, sans supprimer sa fiche. */
  @DeleteMapping("/api/v1/jeunes/{id}/formations/{formationId}")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> desinscrire(@PathVariable String id, @PathVariable String formationId) {
    String[] ref = ids(id, formationId);
    service.desinscrire(RequestContext.actor(), ref[0], ref[1]);
    return Api.ok(Api.map("success", true));
  }

  /** Pointe une séance : { "present": true | false }. */
  @PostMapping("/api/v1/jeunes/{id}/formations/{formationId}/presences")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> pointer(@PathVariable String id, @PathVariable String formationId, @Body @Valid Pointage body) {
    String[] ref = ids(id, formationId);
    return Api.ok(service.pointer(RequestContext.actor(), ref[0], ref[1], body.present()));
  }

  @PostMapping("/api/v1/formations/{id}/cloture")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> cloturer(@PathVariable String id) {
    return Api.ok(service.cloturer(RequestContext.actor(), Common.id(id)));
  }

  @GetMapping("/api/v1/jeunes/{id}/formations/{formationId}/attestation")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> attestation(@PathVariable String id, @PathVariable String formationId) {
    String[] ref = ids(id, formationId);
    return Api.ok(service.attestation(ref[0], ref[1]));
  }
}

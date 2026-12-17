package sn.kafountine.gestionmunicipale.modules.budget;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.web.CorpsBrut;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/budget. */
@RestController
@RequestMapping("/api/v1/budget")
public class BudgetController {
  private final BudgetService service;

  public BudgetController(BudgetService service) {
    this.service = service;
  }

  @GetMapping("/lignes")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES"})
  public ResponseEntity<Map<String, Object>> listLines(HttpServletRequest request) {
    return Api.ok(service.listLines(Common.yearQuery(request.getParameterMap())));
  }

  @PostMapping("/lignes")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES"})
  public ResponseEntity<Map<String, Object>> createLine(@Body @Valid LigneCreation body) {
    return Api.created(service.createLine(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/lignes/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES"})
  public ResponseEntity<Map<String, Object>> updateLine(@PathVariable String id, @Body @Valid LigneModification body, HttpServletRequest request) {
    String lineId = Common.id(id);
    return Api.ok(service.updateLine(RequestContext.actor(), lineId, body.versEntree(CorpsBrut.nul(request, "description"))));
  }

  @DeleteMapping("/lignes/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN"})
  public ResponseEntity<Map<String, Object>> deleteLine(@PathVariable String id) {
    service.deleteLine(RequestContext.actor(), Common.id(id));
    return Api.message("Ligne budgétaire supprimée");
  }

  @GetMapping("/stats")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES"})
  public ResponseEntity<Map<String, Object>> stats(HttpServletRequest request) {
    return Api.ok(service.stats(Common.yearQuery(request.getParameterMap())));
  }

  @GetMapping("/demandes")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES"})
  public ResponseEntity<Map<String, Object>> listRequests(HttpServletRequest request) {
    return Api.ok(service.listRequests(Common.yearQuery(request.getParameterMap())));
  }

  @PostMapping("/demandes")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES", "AGENT"})
  public ResponseEntity<Map<String, Object>> createRequest(@Body @Valid DemandeBudgetCreation body) {
    return Api.created(service.createRequest(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/demandes/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES"})
  public ResponseEntity<Map<String, Object>> updateRequest(@PathVariable String id, @Body @Valid DemandeBudgetModification body) {
    String requestId = Common.id(id);
    return Api.ok(service.updateRequest(RequestContext.actor(), requestId, body.versEntree()));
  }
}

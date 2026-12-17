package sn.kafountine.gestionmunicipale.modules.marche;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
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
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.CorpsBrut;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/marche. */
@RestController
@RequestMapping("/api/v1/marche")
public class MarcheController {
  private final MarcheService service;

  public MarcheController(MarcheService service) {
    this.service = service;
  }

  @GetMapping("/places")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> listPlaces(HttpServletRequest request) {
    return Api.ok(service.listPlaces(Common.yearQuery(request.getParameterMap())));
  }

  @PostMapping("/places")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> createPlace(@Body @Valid PlaceCreation body) {
    return Api.created(service.createPlace(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/places/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> updatePlace(@PathVariable String id, @Body @Valid PlaceModification body, HttpServletRequest request) {
    String placeId = Common.id(id);
    return Api.ok(service.updatePlace(RequestContext.actor(), placeId, body.versEntree(CorpsBrut.nul(request, "occupantId"))));
  }

  @GetMapping("/paiements")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> listPayments(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    Integer year = Common.year(query);
    Integer page = query.num("page").integer().min(1).optionalInt();
    Integer limit = query.num("limit").integer().min(1).max(500).optionalInt();
    String search = query.str("search").max(120).optional();
    String statut = query.str("statut").oneOf("PAYE", "EN_ATTENTE", "RETARD").optional();
    query.check();
    int resolved = Common.yearOrCurrent(year == null || year == 0 ? null : year);
    Common.Paging paging = Common.paging(page, limit);
    if (paging == null) return Api.ok(service.listPayments(resolved));
    MarcheService.PagePaiements result = service.pagePayments(resolved, search == null ? "" : search.strip(), statut, paging);
    return Api.okWithMeta(result.data(), result.meta());
  }

  @PostMapping("/paiements")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> createPayment(@Body @Valid PaiementPlace body) {
    Common.assertOpenYear(body.year());
    return Api.created(service.createPayment(RequestContext.actor(), body.versEntree()));
  }

  @PostMapping("/paiements/{id}/annuler")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> cancelPayment(@PathVariable String id, @Body @Valid AnnulationPaiement body) {
    service.cancelPayment(RequestContext.actor(), Common.id(id), body.motif());
    return Api.ok(Api.map("success", true));
  }

  @GetMapping("/statistiques/details")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> statsDetails(HttpServletRequest request) {
    return Api.ok(service.statsDetails(Common.yearQuery(request.getParameterMap())));
  }

  @GetMapping("/statistiques")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> stats(HttpServletRequest request) {
    return Api.ok(service.stats(Common.yearQuery(request.getParameterMap())));
  }
}

package sn.kafountine.gestionmunicipale.modules.motos;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import java.util.Locale;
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
import org.springframework.validation.annotation.Validated;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Creation;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/motos. */
@RestController
@RequestMapping("/api/v1/motos")
public class MotosController {
  private final MotoService service;
  private final MotoPaiementService paiements;

  public MotosController(MotoService service, MotoPaiementService paiements) {
    this.service = service;
    this.paiements = paiements;
  }

  @GetMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    Integer year = Common.year(query);
    String search = query.str("search").max(120).optional();
    Integer limit = query.num("limit").integer().min(1).max(500).optionalInt();
    Integer page = query.num("page").integer().min(1).optionalInt();
    String etat = query.str("etat").oneOf("retard", "ajour").optional();
    query.check();
    Common.Paging paging = Common.paging(page, limit);
    if (paging != null) {
      MotoService.Page result = service.page(Common.yearOrCurrent(year == null || year == 0 ? null : year), search == null ? "" : search.strip(), etat, paging);
      return Api.okWithMeta(result.data(), result.meta());
    }
    return Api.ok(service.list(Common.yearOrCurrent(year == null || year == 0 ? null : year),
        search == null ? "" : search.strip().toLowerCase(Locale.ROOT), limit));
  }

  /** L’adhésion (fiche et droit d’adhésion) relève du régisseur ; l’agent enregistre seulement les cotisations mensuelles et les retards. */
  @PostMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> create(@Body @Validated({Default.class, Creation.class}) MotoEntrees.Moto body) {
    return Api.created(service.create(RequestContext.actor(), body.versEntree()));
  }

  @PutMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Body @Valid MotoEntrees.Moto body) {
    String motoId = Common.id(id);
    return Api.ok(service.update(RequestContext.actor(), motoId, body.versEntree()));
  }

  /** Le régisseur retire une moto enregistrée par erreur ou qui ne circule plus. */
  @DeleteMapping("/{id}")
  @Roles({"SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
    return Api.ok(service.delete(RequestContext.actor(), Common.id(id)));
  }

  @PostMapping("/{id}/changement-conducteur")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> changeDriver(@PathVariable String id, @Body @Valid MotoEntrees.ChangementConducteur body) {
    String motoId = Common.id(id);
    return Api.ok(service.update(RequestContext.actor(), motoId, body.versEntree()));
  }

  @PostMapping("/{id}/changements")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> declarerChangement(@PathVariable String id, @Body @Valid MotoEntrees.Changement body) {
    String motoId = Common.id(id);
    return Api.ok(service.changement(RequestContext.actor(), motoId, "proprietaire".equals(body.type()), body.personneId(), body.permis(),
        body.motif()));
  }

  @GetMapping("/{id}/historique")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> historique(@PathVariable String id) {
    return Api.ok(service.historique(Common.id(id)));
  }

  @GetMapping("/statistiques")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> stats(HttpServletRequest request) {
    return Api.ok(service.stats(Common.yearQuery(request.getParameterMap())));
  }

  @GetMapping("/configuration")
  @Authenticated
  public ResponseEntity<Map<String, Object>> configuration(HttpServletRequest request) {
    Common.yearQuery(request.getParameterMap());
    return Api.ok(paiements.configuration());
  }

  @GetMapping("/paiements")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> listPayments(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    Integer year = Common.year(query);
    Integer limit = query.num("limit").integer().min(1).max(500).optionalInt();
    Integer page = query.num("page").integer().min(1).optionalInt();
    query.check();
    int resolved = Common.yearOrCurrent(year == null || year == 0 ? null : year);
    Common.Paging paging = Common.paging(page, limit);
    if (paging == null) return Api.ok(paiements.listPayments(resolved, null));
    return Api.okWithMeta(paiements.listPayments(resolved, paging), paging.meta(paiements.countPayments(resolved)));
  }

  @PostMapping("/paiements")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> createPayment(@Body @Valid MotoEntrees.Paiement body) {
    Common.assertOpenYear(body.year());
    return Api.created(paiements.createPayment(RequestContext.actor(), body.versEntree()));
  }

  @PostMapping("/paiements/{id}/annuler")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> cancelPayment(@PathVariable String id, @Body @Valid MotoEntrees.Annulation body) {
    paiements.cancelPayment(RequestContext.actor(), Common.id(id), body.motif());
    return Api.ok(Api.map("success", true));
  }
}

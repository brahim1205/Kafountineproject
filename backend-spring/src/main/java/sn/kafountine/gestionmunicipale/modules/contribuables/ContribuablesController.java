package sn.kafountine.gestionmunicipale.modules.contribuables;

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
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/contribuables. */
@RestController
@RequestMapping("/api/v1/contribuables")
public class ContribuablesController {
  private final ContribuableService service;

  public ContribuablesController(ContribuableService service) {
    this.service = service;
  }

  @GetMapping("/check-telephone")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "ETAT_CIVIL", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> checkTelephone(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    String telephone = query.str("telephone").trimmed(1, 20, "Téléphone requis").telephone().required();
    query.check();
    return Api.ok(service.checkTelephone(telephone));
  }

  // Le quai de pêche cherche le payeur d'une taxe de passage ou d'un droit du quai.
  @GetMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "ETAT_CIVIL", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    String search = query.str("search").max(100).optional();
    String statut = query.str("statut").oneOf("actif", "inactif").optional();
    int page = query.num("page").integer().min(1).optionalInt(1);
    int limit = query.num("limit").integer().min(1).max(100).optionalInt(20);
    Common.year(query);
    query.check();
    Boolean isActive = "actif".equals(statut) ? Boolean.TRUE : "inactif".equals(statut) ? Boolean.FALSE : null;
    String trimmed = search == null || search.isBlank() ? null : search.trim();
    ContribuableVues.Page result = service.list(trimmed, isActive, page, limit);
    return Api.okWithMeta(result.data(), result.meta());
  }

  // … et enregistre un mareyeur ou un transporteur encore inconnu (sans pouvoir modifier ni supprimer une fiche).
  @PostMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "ETAT_CIVIL", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> create(@Body @Valid ContribuableCreation body) {
    return Api.created(service.create(body.versEntree()));
  }

  @PutMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "ETAT_CIVIL", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Body @Valid ContribuableModification body) {
    return Api.ok(service.update(id, body.versEntree()));
  }

  @DeleteMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
    service.delete(RequestContext.actor(), id);
    return Api.message("Contribuable supprimé avec succès");
  }
}

package sn.kafountine.gestionmunicipale.modules.quaipeche;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.modules.quaipeche.QuaiPecheService.Collection;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Creation;
import sn.kafountine.gestionmunicipale.shared.validation.Groupes.Modification;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/quai-peche. */
@RestController
@RequestMapping("/api/v1/quai-peche")
public class QuaiPecheController {
  private static final String COLLECTIONS = "{collection:pecheurs|embarcations|commissions|camions|expeditions}";
  private final QuaiPecheService service;
  private final TaxePassageService taxes;

  public QuaiPecheController(QuaiPecheService service, TaxePassageService taxes) {
    this.service = service;
    this.taxes = taxes;
  }

  private static Collection collection(String name) {
    return QuaiPecheService.collectionPermise(RequestContext.actor(), Collection.valueOf(name));
  }

  /** Taxe de passage d'un camion frigorifique : un ticket au tarif de l'arrêté, relié à l'expédition. */
  @PostMapping("/expeditions/{id}/paiement")
  @Roles({"SUPER_ADMIN", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> paiement(@PathVariable String id, @Body @Valid PaiementExpedition body) {
    return Api.created(taxes.enregistrer(RequestContext.actor(), Common.id(id), body.contribuableId(),
        body.modePaiement() == null ? "ESPECE" : body.modePaiement()));
  }

  @GetMapping("/statistiques")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "SERVICE_FINANCES", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> stats(HttpServletRequest request) {
    return Api.ok(service.stats(Common.yearQuery(request.getParameterMap())));
  }

  @GetMapping("/" + COLLECTIONS)
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "SERVICE_FINANCES", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> list(@PathVariable String collection, HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    Integer year = Common.year(query);
    Integer limit = query.num("limit").integer().min(1).max(500).optionalInt();
    Integer page = query.num("page").integer().min(1).optionalInt();
    String search = query.str("search").max(120).optional();
    String statut = query.str("statut").max(40).optional();
    query.check();
    int resolved = Common.yearOrCurrent(year == null || year == 0 ? null : year);
    Common.Paging paging = Common.paging(page, limit);
    if (paging == null) return Api.ok(service.list(collection(collection), resolved));
    QuaiPecheService.Page result = service.page(collection(collection), resolved, search == null ? "" : search.strip(), statut, paging);
    return Api.okWithMeta(result.data(), result.meta());
  }

  @GetMapping("/" + COLLECTIONS + "/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "SERVICE_FINANCES", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> get(@PathVariable String collection, @PathVariable String id) {
    return Api.ok(service.get(collection(collection), Common.id(id)));
  }

  // --- Création et modification : une route par collection, avec son DTO et ses rôles. ------------------
  // Création : contraintes du groupe Default et du groupe Creation (champs obligatoires).
  // Modification : groupe Default et groupe Modification (champs qui ne se modifient plus).
  // Le régisseur n'a que les camions et les expéditions (voir QuaiPecheService.collectionPermise).

  @PostMapping("/pecheurs")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> creerPecheur(@Body @Validated({Default.class, Creation.class}) QuaiPecheEntrees.Pecheur body) {
    return Api.created(service.creerPecheur(RequestContext.actor(), body));
  }

  @PutMapping("/pecheurs/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> modifierPecheur(@PathVariable String id,
      @Body @Validated({Default.class, Modification.class}) QuaiPecheEntrees.Pecheur body) {
    return Api.ok(service.modifierPecheur(RequestContext.actor(), Common.id(id), body));
  }

  @PostMapping("/embarcations")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> creerEmbarcation(
      @Body @Validated({Default.class, Creation.class}) QuaiPecheEntrees.Embarcation body) {
    return Api.created(service.creerEmbarcation(RequestContext.actor(), body));
  }

  @PutMapping("/embarcations/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> modifierEmbarcation(@PathVariable String id,
      @Body @Validated({Default.class, Modification.class}) QuaiPecheEntrees.Embarcation body) {
    return Api.ok(service.modifierEmbarcation(RequestContext.actor(), Common.id(id), body));
  }

  @PostMapping("/commissions")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> creerCommission(
      @Body @Validated({Default.class, Creation.class}) QuaiPecheEntrees.Commission body) {
    return Api.created(service.creerCommission(RequestContext.actor(), body));
  }

  @PutMapping("/commissions/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> modifierCommission(@PathVariable String id,
      @Body @Validated({Default.class, Modification.class}) QuaiPecheEntrees.Commission body) {
    return Api.ok(service.modifierCommission(RequestContext.actor(), Common.id(id), body));
  }

  @PostMapping("/camions")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> creerCamion(@Body @Validated({Default.class, Creation.class}) QuaiPecheEntrees.Camion body) {
    return Api.created(service.creerCamion(RequestContext.actor(), body));
  }

  @PutMapping("/camions/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> modifierCamion(@PathVariable String id,
      @Body @Validated({Default.class, Modification.class}) QuaiPecheEntrees.Camion body) {
    return Api.ok(service.modifierCamion(RequestContext.actor(), Common.id(id), body));
  }

  @PostMapping("/expeditions")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> creerExpedition(
      @Body @Validated({Default.class, Creation.class}) QuaiPecheEntrees.Expedition body) {
    return Api.created(service.creerExpedition(RequestContext.actor(), body));
  }

  @PutMapping("/expeditions/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "QUAI_PECHE", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> modifierExpedition(@PathVariable String id,
      @Body @Validated({Default.class, Modification.class}) QuaiPecheEntrees.Expedition body) {
    return Api.ok(service.modifierExpedition(RequestContext.actor(), Common.id(id), body));
  }

  @DeleteMapping("/" + COLLECTIONS + "/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String collection, @PathVariable String id) {
    service.delete(RequestContext.actor(), collection(collection), Common.id(id));
    return Api.message("Suppression effectuée");
  }
}

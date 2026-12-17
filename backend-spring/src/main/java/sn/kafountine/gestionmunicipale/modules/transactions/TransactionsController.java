package sn.kafountine.gestionmunicipale.modules.transactions;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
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
import sn.kafountine.gestionmunicipale.shared.security.Authenticated;
import sn.kafountine.gestionmunicipale.shared.security.RateLimit;
import sn.kafountine.gestionmunicipale.shared.web.RateLimiter;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Common;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/transactions. */
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionsController {
  private static final String DAY = "^\\d{4}-\\d{2}-\\d{2}$";
  private final TransactionService service;

  public TransactionsController(TransactionService service) {
    this.service = service;
  }

  @GetMapping("/categories")
  @Authenticated
  public ResponseEntity<Map<String, Object>> categories() {
    return Api.ok(service.categories());
  }

  @GetMapping("/categories/{id}/services")
  @Authenticated
  public ResponseEntity<Map<String, Object>> categoryServices(@PathVariable String id) {
    Input params = Input.params(Map.of("id", id));
    String categoryId = params.str("id").trimmed(1, 100, "ID catégorie requis").required();
    params.check();
    return Api.ok(service.categoryServices(categoryId));
  }

  @GetMapping("/categories-utilisees")
  @Authenticated
  public ResponseEntity<Map<String, Object>> usedCategories(HttpServletRequest request) {
    return Api.ok(service.usedCategories(Common.yearQuery(request.getParameterMap())));
  }

  /** transactionCriteria : critères communs à la liste et à l'export. */
  private static TransactionCriteria criteria(Input query) {
    String search = query.str("search").max(100).optional();
    String startDate = query.str("startDate").pattern(DAY, "Date attendue au format AAAA-MM-JJ").optionalPlain();
    String endDate = query.str("endDate").pattern(DAY, "Date attendue au format AAAA-MM-JJ").optionalPlain();
    String categorie = query.str("categorie").max(100).optional();
    String statut = query.str("statut").max(20).optional();
    String agentId = query.str("agentId").uuid("ID agent invalide").optionalPlain();
    Integer year = Common.year(query);
    // criteriaFrom : une valeur vide vaut absente.
    return new TransactionCriteria(blank(search), blank(categorie), blank(statut), blank(agentId), blank(startDate), blank(endDate),
        year == null || year == 0 ? null : year, null);
  }

  private static String blank(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  @GetMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "ETAT_CIVIL", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
    Input query = Input.query(request.getParameterMap());
    int page = query.num("page").integer().min(1).optionalInt(1);
    int limit = query.num("limit").integer().min(1).max(300).optionalInt(20);
    TransactionCriteria criteria = criteria(query).scopedTo(RequestContext.user().role());
    query.check();
    TransactionVues.PageTickets result = service.list(criteria, Math.max(1, page), Math.min(300, Math.max(1, limit)));
    return Api.okWithMeta(result.data(), result.meta());
  }

  @PostMapping
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "REGISSEUR", "QUAI_PECHE"})
  public ResponseEntity<Map<String, Object>> create(@Body @Valid TicketCreation body) {
    return Api.created(service.creerAuGuichet(RequestContext.actor(), body.versEntree(RequestContext.user().userId())));
  }


  @GetMapping("/statistiques")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> statistics(HttpServletRequest request) {
    return Api.ok(service.statistics(Common.yearQuery(request.getParameterMap())));
  }

  @GetMapping("/export")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES", "REGISSEUR"})
  @RateLimit(prefix = "export-transactions", windowMs = 60 * 1000, max = 10, key = RateLimiter.KeyKind.USER_OR_IP)
  public void export(HttpServletRequest request, HttpServletResponse response) throws IOException {
    Input query = Input.query(request.getParameterMap());
    TransactionCriteria parsed = criteria(query);
    query.check();
    int year = Common.yearOrCurrent(parsed.year());
    TransactionCriteria criteria = new TransactionCriteria(parsed.search(), parsed.categorie(), parsed.statut(), parsed.agentId(),
        parsed.startDate(), parsed.endDate(), year, null).scopedTo(RequestContext.user().role());
    response.setStatus(200);
    response.setHeader("Content-Type", "text/csv; charset=utf-8");
    response.setHeader("Content-Disposition", "attachment; filename=\"tickets_" + year + ".csv\"");
    Writer out = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8);
    service.export(criteria, out);
    out.flush();
  }

  @PutMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> update(@PathVariable String id, @Body @Valid TicketModification body) {
    return Api.ok(service.update(RequestContext.actor(), uuid(id), body.versEntree()));
  }


  @DeleteMapping("/{id}")
  @Roles({"ADMIN", "SUPER_ADMIN", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
    service.delete(RequestContext.actor(), uuid(id));
    return Api.ok(Api.map("success", true));
  }

  /** transactionIdParamSchema. */
  private static String uuid(String id) {
    Input params = Input.params(Map.of("id", id));
    String value = params.str("id").noTrim().uuid("ID invalide").required();
    params.check();
    return value;
  }
}

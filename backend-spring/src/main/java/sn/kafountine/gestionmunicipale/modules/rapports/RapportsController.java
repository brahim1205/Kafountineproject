package sn.kafountine.gestionmunicipale.modules.rapports;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Year;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import sn.kafountine.gestionmunicipale.shared.web.Body;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.kafountine.gestionmunicipale.shared.http.Api;
import sn.kafountine.gestionmunicipale.shared.security.RateLimit;
import sn.kafountine.gestionmunicipale.shared.web.RateLimiter;
import sn.kafountine.gestionmunicipale.shared.security.Roles;
import sn.kafountine.gestionmunicipale.shared.validation.Input;
import sn.kafountine.gestionmunicipale.shared.web.RequestContext;

/** Routes /api/v1/exports. */
@RestController
@RequestMapping("/api/v1/exports")
public class RapportsController {
  private final RapportService service;

  public RapportsController(RapportService service) {
    this.service = service;
  }

  private static ResponseEntity<byte[]> pdf(RapportService.Pdf pdf) {
    return ResponseEntity.ok()
        .header("Content-Type", "application/pdf")
        .header("Content-Disposition", "attachment; filename=\"" + pdf.filename() + "\"")
        .body(pdf.content());
  }

  @PostMapping("/receipt.pdf")
  @Roles({"ADMIN", "SUPER_ADMIN", "AGENT", "SERVICE_FINANCES", "QUAI_PECHE", "REGISSEUR"})
  @RateLimit(prefix = "pdf-recu", windowMs = 60 * 1000, max = 60, key = RateLimiter.KeyKind.USER_OR_IP)
  public ResponseEntity<byte[]> receipt(@Body JsonNode body) {
    Input input = Input.body(body);
    RapportService.Recu recu = new RapportService.Recu(input.str("ticketNumber").trimmed(1, 120, "Numéro requis").required(),
        input.str("date").trimmed(1, 80, "Date requise").required(), input.str("time").trimmed(1, 20, "Heure requise").required(),
        input.str("contributor").trimmed(1, 160, "Contribuable requis").required(), input.str("type").trimmed(1, 160, "Type requis").required(),
        input.num("amount").positive("Valeur positive requise").required(), input.str("agent").max(120).optional(),
        input.str("telephone").max(20).optional(), input.str("nin").max(40).optional(), input.str("adresse").max(255).optional(),
        input.str("reference").max(120).optional(), input.str("categorie").max(160).optional(), input.str("service").max(160).optional(),
        input.str("quantite").max(40).optional(), input.str("unite").max(80).optional(), input.str("tarifUnitaire").max(80).optional(),
        input.str("modePaiement").max(80).optional(), input.str("statut").max(80).optional(), input.str("localisation").max(255).optional(),
        input.str("nature").max(160).optional(), input.str("description").max(500).optional());
    input.check();
    return pdf(service.receipt(RequestContext.actor(), recu));
  }

  @PostMapping("/report.pdf")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES", "REGISSEUR"})
  @RateLimit(prefix = "pdf-rapport", windowMs = 60 * 1000, max = 10, key = RateLimiter.KeyKind.USER_OR_IP)
  public ResponseEntity<byte[]> report(@Body JsonNode body) {
    Input input = Input.body(body);
    Double year = input.num("year").integer().min(2000).max(2100).required();
    Double total = input.num("total").min(0, "Valeur positive ou nulle requise").required();
    Double taux = input.num("tauxRecouvrement").min(0, "Valeur positive ou nulle requise").required();
    Double transactions = input.num("totalTransactions").integer().min(0).required();
    Double contribuables = input.num("totalContribuables").integer().min(0).required();
    List<RapportService.Module> modules = input.array("modules", 50, item -> new RapportService.Module(
        item.str("name").trimmed(1, 120, "Module invalide").required(), montant(item.num("amount").min(0, "Valeur positive ou nulle requise").required()),
        item.num("evolution").optional()));
    List<RapportService.Contribuable> top = input.array("topContribuables", 100, item -> new RapportService.Contribuable(
        item.str("name").trimmed(1, 160, "Contribuable invalide").required(), montant(item.num("amount").min(0, "Valeur positive ou nulle requise").required())));
    input.check();
    return pdf(service.report(RequestContext.actor(), new RapportService.ReportInput(year.intValue(), total, taux, transactions, contribuables, modules, top)));
  }

  /** Montant validé ; absent (champ en erreur, la requête sera refusée par input.check()) il vaut 0. */
  private static double montant(Double value) {
    return value == null ? 0 : value;
  }

  /** Année demandée, sinon l'année en cours. */
  @GetMapping("/report-data")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES", "REGISSEUR"})
  public ResponseEntity<Map<String, Object>> reportData(HttpServletRequest request) {
    String[] values = request.getParameterMap().get("year");
    double parsed = values == null || values.length == 0 ? Double.NaN : Input.versNombre(JsonNodeFactory.instance.textNode(values[values.length - 1]));
    int year = Double.isNaN(parsed) || parsed == 0 ? Year.now().getValue() : (int) parsed;
    return Api.ok(service.reportData(year));
  }
}

package sn.kafountine.gestionmunicipale.modules.rapports;

import jakarta.validation.Valid;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Year;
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
  public ResponseEntity<byte[]> receipt(@Body @Valid RecuDemande body) {
    return pdf(service.receipt(RequestContext.actor(), body.versEntree()));
  }

  @PostMapping("/report.pdf")
  @Roles({"ADMIN", "SUPER_ADMIN", "SERVICE_FINANCES", "REGISSEUR"})
  @RateLimit(prefix = "pdf-rapport", windowMs = 60 * 1000, max = 10, key = RateLimiter.KeyKind.USER_OR_IP)
  public ResponseEntity<byte[]> report(@Body @Valid RapportDemande body) {
    return pdf(service.report(RequestContext.actor(), body.versEntree()));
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
